package app.zug.chess.feature.play

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.chess.BoardState
import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.GameEnd
import app.zug.chess.core.chess.HangingPiece
import app.zug.chess.core.chess.HangingPieceDetector
import app.zug.chess.core.chess.MaterialBalance
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.MoveResult
import app.zug.chess.core.chess.Side
import app.zug.chess.core.chess.Square
import app.zug.chess.core.data.games.GameRepository
import app.zug.chess.core.data.ratings.RatingRepository
import app.zug.chess.core.data.settings.Settings
import app.zug.chess.core.data.settings.SettingsRepository
import app.zug.chess.core.data.settings.TrainingWheelsStreak
import app.zug.chess.core.engine.BotLevel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Navigation routes for the game screen arguments. */
object PlayArgs {
    const val LEVEL = "level"
    const val COLOR = "color"
    const val TIME_CONTROL = "tc"
    const val RATED = "rated"

    /** Optional start position (URL-decoded FEN) for "retry from here" games. */
    const val FEN = "fen"
}

enum class ColorChoice { White, Black, Random }

enum class EndReason { Checkmate, Stalemate, Repetition, FiftyMoves, InsufficientMaterial, Resignation, Timeout }

/** How a game ended. [winner] is null for draws. */
@Immutable
data class GameOver(val winner: Side?, val reason: EndReason) {
    val pgnResult: String
        get() = when (winner) {
            Side.White -> "1-0"
            Side.Black -> "0-1"
            null -> "1/2-1/2"
        }
}

/**
 * A move the user has input but not committed yet. Shown on the board as played. With [confirmFirst] the
 * Confirm/Cancel bar is shown; afterwards, or without it, [hanging] drives the training-wheels sheet.
 */
@Immutable
data class PendingMove(val san: String, val confirmFirst: Boolean, val hanging: HangingPiece?)

@Immutable
data class PlayUiState(
    val board: BoardState,
    val sanMoves: List<String>,
    val playerSide: Side,
    val botLevel: BotLevel,
    val timeControl: TimeControl,
    val rated: Boolean,
    val whiteMs: Long,
    val blackMs: Long,
    val activeClock: Side?,
    val thinking: Boolean,
    val engineUnavailable: Boolean,
    val material: MaterialBalance,
    val pending: PendingMove?,
    val hint: Move?,
    val canTakeback: Boolean,
    val canHint: Boolean,
    val confirmResign: Boolean,
    val over: GameOver?,
    /** Result sheet visible. Dismissing it leaves the finished game on the board. */
    val showResult: Boolean,
    /** Id of the saved game once it is stored; null while saving. */
    val savedGameId: Long?,
    val userName: String,
) {
    val botSide: Side get() = playerSide.opposite
    val boardInputEnabled: Boolean
        get() = over == null && !thinking && pending == null && board.sideToMove == playerSide
}

/**
 * One game against the bot. Rules live in [ChessGame]; this adds the bot, clocks, training wheels, move
 * confirmation and saving. State needed to resume after process death goes into [saved].
 */
@HiltViewModel
class PlayViewModel internal constructor(
    private val settings: SettingsRepository,
    private val games: GameRepository,
    private val engine: PlayEngine,
    private val saved: SavedStateHandle,
    private val now: () -> Long,
    private val random: Random,
    private val ratings: RatingRepository? = null,
    private val botTimeoutMs: Long = BOT_TIMEOUT_MS,
    private val hintTimeoutMs: Long = HINT_TIMEOUT_MS,
) : ViewModel() {

    @Inject
    constructor(
        settings: SettingsRepository,
        games: GameRepository,
        engine: PlayEngine,
        saved: SavedStateHandle,
        ratings: RatingRepository,
    ) : this(settings, games, engine, saved, { System.nanoTime() / 1_000_000 }, Random.Default, ratings)

    private val level = BotLevel.fromLevel(saved.get<Int>(PlayArgs.LEVEL) ?: 3)
    private val timeControl = saved.get<String>(PlayArgs.TIME_CONTROL)
        ?.let { name -> TimeControl.entries.firstOrNull { it.name == name } } ?: TimeControl.None
    private val rated = saved.get<Boolean>(PlayArgs.RATED) ?: false

    private val currentSettings: StateFlow<Settings> =
        settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val haptics: StateFlow<Boolean> = settings.haptics.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** Valid FEN the game starts from, or null for the standard start. */
    private val startFen: String? = saved.get<String>(PlayArgs.FEN)
        ?.takeIf { it.isNotBlank() && ChessGame.fromFen(it) != null }

    private fun newGame(): ChessGame = startFen?.let(ChessGame::fromFen) ?: ChessGame()

    private var playerSide: Side = Side.White
    private var game = newGame()
    private var lastMoveHung = false
    private var hungPiece = saved.get<Boolean>(KEY_HUNG) ?: false
    private var clock = newClock()
    private var thinking = false
    private var engineUnavailable = !engine.isAvailable
    private var pending: PendingMove? = null
    private var hint: Move? = null
    private var confirmResign = false
    private var over: GameOver? = null
    private var showResult = false
    private var savedGameId: Long? = null
    private var botJob: Job? = null

    /** Bumped whenever the running bot job is abandoned, so a late `finally` cannot touch a newer search's state. */
    private var botGeneration = 0
    private var hintJob: Job? = null
    private var tickerJob: Job? = null

    private val _state = MutableStateFlow(buildState())
    val state: StateFlow<PlayUiState> = _state.asStateFlow()

    init {
        val colorChoice = saved.get<String>(PlayArgs.COLOR)
            ?.let { name -> ColorChoice.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } }
            ?: ColorChoice.White
        val storedSide = saved.get<String>(KEY_SIDE)
        if (storedSide != null) {
            restore(Side.valueOf(storedSide))
        } else {
            val side = when (colorChoice) {
                ColorChoice.White -> Side.White
                ColorChoice.Black -> Side.Black
                ColorChoice.Random -> if (random.nextBoolean()) Side.White else Side.Black
            }
            startGame(side)
        }
    }

    fun legalMoves(from: Square): List<Move> = game.legalMoves(from)

    // --- user input ------------------------------------------------------------------------------

    fun onMove(move: Move) {
        if (over != null || thinking || pending != null || game.sideToMove != playerSide) return
        val played = game.move(move.from, move.to, move.promotion) as? MoveResult.Played ?: return
        hint = null
        hintJob?.cancel() // a slow hint search must never hold the engine while the bot needs it
        val s = currentSettings.value
        val wheels = s.trainingWheels && !rated && level.level <= TRAINING_WHEELS_MAX_LEVEL
        val worst = if (played.result == null) HangingPieceDetector.worstHanging(game.state, playerSide) else null
        lastMoveHung = worst != null
        val hanging = if (wheels) worst else null
        if (s.moveConfirmation || hanging != null) {
            pending = PendingMove(played.record.san, confirmFirst = s.moveConfirmation, hanging = hanging)
            publish()
        } else {
            commitPlayerMove()
        }
    }

    /** Confirm button, or "Play it" on the training-wheels sheet. */
    fun confirmPending() {
        val p = pending ?: return
        if (p.confirmFirst && p.hanging != null) {
            pending = p.copy(confirmFirst = false)
            publish()
        } else {
            commitPlayerMove()
        }
    }

    /** Cancel button, or "Rethink": takes the tentative move off the board. */
    fun cancelPending() {
        if (pending == null) return
        game.undo()
        pending = null
        publish()
    }

    fun takeback() {
        if (!canTakeback()) return
        game.undo()
        game.undo()
        hint = null
        persistMoves()
        publish()
    }

    fun requestHint() {
        if (!canHint()) return
        hintJob?.cancel()
        val fen = game.fen
        hintJob = viewModelScope.launch {
            val best = guarded(hintTimeoutMs) { engine.hint(fen) }
            if (best != null && best in game.legalMoves() && game.fen == fen && over == null) {
                hint = best
                publish()
            }
        }
    }

    fun askResign() {
        if (over != null) return
        confirmResign = true
        publish()
    }

    fun dismissResign() {
        confirmResign = false
        publish()
    }

    fun resign() {
        confirmResign = false
        if (over != null) return
        discardTentativeMove()
        finish(GameOver(winner = playerSide.opposite, reason = EndReason.Resignation))
    }

    fun dismissResult() {
        showResult = false
        publish()
    }

    /** Same settings, colours swapped. */
    fun rematch() {
        cancelBot()
        hintJob?.cancel()
        startGame(playerSide.opposite)
    }

    // --- clocks ------------------------------------------------------------------------------------

    /** Refreshes the displayed clocks and ends the game when a side has run out of time. */
    internal fun tick() {
        if (over != null) return
        val flagged = clock.flagged(now())
        if (flagged != null) {
            discardTentativeMove()
            cancelBot()
            finish(GameOver(winner = flagged.opposite, reason = EndReason.Timeout))
        } else {
            publish()
        }
    }

    private fun newClock() = GameClock(timeControl.baseMs, timeControl.incrementMs)

    private fun startTicker() {
        tickerJob?.cancel()
        if (!timeControl.isTimed) return
        tickerJob = viewModelScope.launch {
            while (over == null) {
                delay(TICK_MS)
                tick()
            }
        }
    }

    // --- game flow ---------------------------------------------------------------------------------

    private fun startGame(side: Side) {
        // A game set up from a FEN is always played from the side to move.
        cancelBot()
        hintJob?.cancel()
        game = newGame()
        playerSide = if (startFen != null) game.sideToMove else side
        hungPiece = false
        lastMoveHung = false
        saved[KEY_HUNG] = false
        clock = newClock()
        thinking = false
        pending = null
        hint = null
        confirmResign = false
        over = null
        showResult = false
        savedGameId = null
        saved[KEY_SIDE] = playerSide.name
        saved.remove<Long>(KEY_GAME_ID)
        saved.remove<String>(KEY_END)
        persistMoves()
        if (timeControl.isTimed) clock.start(game.sideToMove, now())
        startTicker()
        publish()
        if (game.sideToMove != playerSide) requestBotMove()
    }

    private fun restore(side: Side) {
        playerSide = side
        game = newGame()
        saved.get<String>(KEY_MOVES).orEmpty().split(' ').filter { it.isNotEmpty() }.forEach { game.move(it) }
        clock = newClock()
        clock.restore(saved.get<Long>(KEY_WHITE_MS) ?: timeControl.baseMs, saved.get<Long>(KEY_BLACK_MS) ?: timeControl.baseMs)
        val end = saved.get<String>(KEY_END)
        if (end != null) {
            val (reason, winner) = end.split('|')
            over = GameOver(winner.takeIf { it != "-" }?.let(Side::valueOf), EndReason.valueOf(reason))
            savedGameId = saved.get<Long>(KEY_GAME_ID)
            showResult = true
            publish()
            return
        }
        val result = game.result
        if (result != null) {
            finish(result.toGameOver())
            return
        }
        if (timeControl.isTimed) clock.start(game.sideToMove, now())
        startTicker()
        publish()
        if (game.sideToMove != playerSide) requestBotMove()
    }

    private fun commitPlayerMove() {
        pending = null
        if (lastMoveHung) {
            hungPiece = true
            saved[KEY_HUNG] = true
        }
        lastMoveHung = false
        hint = null
        clock.onMoveMade(playerSide, now())
        persistMoves()
        afterMove()
    }

    private fun afterMove() {
        val result = game.result
        if (result != null) {
            finish(result.toGameOver())
            return
        }
        publish()
        if (game.sideToMove != playerSide) requestBotMove()
    }

    private fun cancelBot() {
        botJob?.cancel()
        botGeneration++
    }

    private fun requestBotMove() {
        cancelBot()
        thinking = true
        publish()
        val fen = game.fen
        val last = game.lastMove
        val generation = botGeneration
        botJob = viewModelScope.launch {
            try {
                val chosen = if (engine.isAvailable) guarded(botTimeoutMs) { engine.botMove(fen, level, last) } else null
                if (over != null || generation != botGeneration) return@launch
                // Never trust the engine: only a legal move in the current position is played.
                val played = chosen?.takeIf { it in game.legalMoves() }
                    ?.let { game.move(it.from, it.to, it.promotion) as? MoveResult.Played }
                    ?: playRandomFallback()
                if (played != null) {
                    clock.onMoveMade(playerSide.opposite, now())
                    persistMoves()
                }
                thinking = false
                if (played == null) publish() else afterMove()
            } finally {
                // Whatever happened (exception, cancellation, early return) the bot is no longer thinking,
                // unless a newer search has taken over.
                if (generation == botGeneration && thinking) {
                    thinking = false
                    publish()
                }
            }
        }
    }

    /**
     * Runs an engine call with a hard [timeoutMs]. On timeout or any failure other than cancellation the engine
     * process is restarted and null is returned, so callers fall back instead of waiting forever.
     */
    private suspend fun <T : Any> guarded(timeoutMs: Long, block: suspend () -> T?): T? =
        try {
            withTimeout(timeoutMs) { block() }
        } catch (_: TimeoutCancellationException) {
            engine.resetQuietly()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            engine.resetQuietly()
            null
        }

    private suspend fun PlayEngine.resetQuietly() {
        try {
            reset()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // the next call will find out whether the engine is usable
        }
    }

    /** The engine is gone or gave nothing usable: any legal move keeps the game going. */
    private fun playRandomFallback(): MoveResult.Played? {
        engineUnavailable = true
        val move = game.legalMoves().randomOrNull(random) ?: return null
        return game.move(move.from, move.to, move.promotion) as? MoveResult.Played
    }

    private fun discardTentativeMove() {
        if (pending != null) {
            game.undo()
            pending = null
        }
    }

    private fun canTakeback(): Boolean {
        if (rated || over != null || thinking || pending != null || game.sideToMove != playerSide) return false
        val minPlies = if (playerSide == Side.White) 2 else 3
        return game.history.size >= minPlies
    }

    private fun canHint(): Boolean =
        !rated && over == null && !thinking && pending == null && game.sideToMove == playerSide && engine.isAvailable

    private fun finish(end: GameOver) {
        if (over != null) return
        cancelBot()
        hintJob?.cancel()
        tickerJob?.cancel()
        clock.stop(now())
        thinking = false
        confirmResign = false
        hint = null
        over = end
        showResult = true
        saved[KEY_END] = "${end.reason.name}|${end.winner?.name ?: "-"}"
        publish()
        viewModelScope.launch {
            val id = games.saveGame(
                pgn = buildPgn(end),
                result = end.pgnResult,
                botLevel = level.level,
                playerColor = if (playerSide == Side.White) "white" else "black",
                timeControl = timeControl.label,
                playedAt = System.currentTimeMillis(),
            )
            savedGameId = id
            saved[KEY_GAME_ID] = id
            publish()
        }
        if (rated && startFen == null) {
            val score = when (end.winner) {
                null -> 0.5
                playerSide -> 1.0
                else -> 0.0
            }
            viewModelScope.launch { ratings?.recordGame(level.rating, score) }
        }
        if (TrainingWheelsStreak.isEligible(level.level, rated, startFen != null)) {
            val hung = hungPiece
            viewModelScope.launch { settings.recordCompletedGame(hungPiece = hung) }
        }
    }

    private fun buildPgn(end: GameOver): String {
        val user = currentSettings.value.userName
        val bot = "Bot L${level.level}"
        val pgn = game.toPgn(
            mapOf(
                "Event" to "Zug",
                "Site" to "Zug",
                "White" to if (playerSide == Side.White) user else bot,
                "Black" to if (playerSide == Side.Black) user else bot,
                "TimeControl" to timeControl.pgn,
            ),
        )
        // ChessGame only knows board results; resignations and flags come from here.
        return if (game.result == null) {
            pgn.replace("[Result \"*\"]", "[Result \"${end.pgnResult}\"]")
                .replace(Regex("\\*\\s*$"), end.pgnResult + "\n")
        } else {
            pgn
        }
    }

    private fun persistMoves() {
        saved[KEY_MOVES] = game.history.joinToString(" ") { it.move.uci }
        val t = now()
        saved[KEY_WHITE_MS] = clock.remaining(Side.White, t)
        saved[KEY_BLACK_MS] = clock.remaining(Side.Black, t)
    }

    private fun publish() {
        _state.value = buildState()
    }

    private fun buildState(): PlayUiState {
        val t = now()
        return PlayUiState(
            board = game.state,
            sanMoves = game.sanHistory,
            playerSide = playerSide,
            botLevel = level,
            timeControl = timeControl,
            rated = rated,
            whiteMs = clock.remaining(Side.White, t),
            blackMs = clock.remaining(Side.Black, t),
            activeClock = clock.active,
            thinking = thinking,
            engineUnavailable = engineUnavailable,
            material = game.materialBalance(),
            pending = pending,
            hint = hint,
            canTakeback = canTakeback(),
            canHint = canHint(),
            confirmResign = confirmResign,
            over = over,
            showResult = showResult,
            savedGameId = savedGameId,
            userName = currentSettings.value.userName,
        )
    }

    private fun app.zug.chess.core.chess.GameResult.toGameOver() = GameOver(
        winner,
        when (reason) {
            GameEnd.Checkmate -> EndReason.Checkmate
            GameEnd.Stalemate -> EndReason.Stalemate
            GameEnd.Repetition -> EndReason.Repetition
            GameEnd.FiftyMoves -> EndReason.FiftyMoves
            GameEnd.InsufficientMaterial -> EndReason.InsufficientMaterial
        },
    )

    private companion object {
        const val TRAINING_WHEELS_MAX_LEVEL = 5
        const val TICK_MS = 200L
        const val BOT_TIMEOUT_MS = 8_000L
        const val HINT_TIMEOUT_MS = 5_000L
        const val KEY_SIDE = "player_side"
        const val KEY_MOVES = "moves"
        const val KEY_WHITE_MS = "white_ms"
        const val KEY_BLACK_MS = "black_ms"
        const val KEY_END = "end"
        const val KEY_GAME_ID = "game_id"
        const val KEY_HUNG = "hung_piece"
    }
}
