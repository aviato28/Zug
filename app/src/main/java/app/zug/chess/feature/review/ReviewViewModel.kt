package app.zug.chess.feature.review

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.analysis.AnalysisMath
import app.zug.chess.core.analysis.AnalysisProgress
import app.zug.chess.core.analysis.GameAnalyzer
import app.zug.chess.core.analysis.GameReplay
import app.zug.chess.core.analysis.MoveClass
import app.zug.chess.core.analysis.PositionEvaluator
import app.zug.chess.core.chess.BoardState
import app.zug.chess.core.chess.Side
import app.zug.chess.core.data.db.Game
import app.zug.chess.core.data.db.MoveAnalysis
import app.zug.chess.core.data.db.MoveAnalysisDao
import app.zug.chess.core.data.games.GameRepository
import app.zug.chess.core.engine.BotLevel
import app.zug.chess.core.engine.uciPvToSan
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One played move with its analysis (null when the game has not been analysed). */
@Immutable
data class ReviewMove(
    val ply: Int,
    val san: String,
    val uci: String,
    val fenBefore: String,
    val side: Side,
    val isUser: Boolean,
    val classification: MoveClass?,
    /** White's point of view, after the move. */
    val evalCp: Int?,
    val bestUci: String?,
    val bestSan: String?,
) {
    val moveNumber: Int get() = (ply + 1) / 2
    val isMistakeOrWorse: Boolean
        get() = classification == MoveClass.Mistake || classification == MoveClass.Blunder
}

@Immutable
data class KeyMoment(val move: ReviewMove, val dropPercent: Double)

sealed interface AnalysisStatus {
    data object Idle : AnalysisStatus
    data class Running(val done: Int, val total: Int) : AnalysisStatus
    data object Done : AnalysisStatus
    data object EngineUnavailable : AnalysisStatus
    data class Failed(val message: String) : AnalysisStatus
}

@Immutable
data class ReviewUiState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val opponent: String = "",
    val resultText: String = "",
    val userSide: Side = Side.White,
    val moves: List<ReviewMove> = emptyList(),
    /** Position after ply n at index n (index 0 = start). */
    val positions: List<BoardState> = emptyList(),
    val currentPly: Int = 0,
    val analysis: AnalysisStatus = AnalysisStatus.Idle,
    val userAccuracy: Int? = null,
    val botAccuracy: Int? = null,
    val keyMoments: List<KeyMoment> = emptyList(),
    /** Bot level of the reviewed game (for "retry from here"). */
    val botLevel: Int = 3,
    /** Template explanations by ply; a ply with no entry has not been asked for. */
    val explanations: Map<Int, String> = emptyMap(),
    val explaining: Set<Int> = emptySet(),
) {
    val plyCount: Int get() = moves.size
    val currentBoard: BoardState get() = positions.getOrElse(currentPly) { BoardState.Empty }
    val currentMove: ReviewMove? get() = moves.getOrNull(currentPly - 1)
    val hasEvals: Boolean get() = moves.any { it.evalCp != null }
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val games: GameRepository,
    private val moveAnalysis: MoveAnalysisDao,
    private val analyzer: GameAnalyzer,
    private val evaluator: PositionEvaluator,
) : ViewModel() {
    private val _state = MutableStateFlow(ReviewUiState())
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()

    private var loadedGameId: Long? = null
    private var loadJob: Job? = null
    private var replay: GameReplay? = null
    private var game: Game? = null

    init {
        savedState.get<Long>(GAME_ID_KEY)?.let(::load)
    }

    /** Loads the game and runs the analysis if it has not been done. Safe to call again for the same id. */
    fun load(gameId: Long) {
        if (loadedGameId == gameId) return
        loadedGameId = gameId
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val g = games.getGame(gameId)
            val r = g?.let { GameReplay.fromPgn(it.pgn) }
            if (g == null || r == null) {
                _state.value = ReviewUiState(loading = false, notFound = true)
                return@launch
            }
            game = g
            replay = r
            val rows = if (g.analysed) moveAnalysis.forGame(gameId) else emptyList()
            publish(g, r, rows, AnalysisStatus.Idle, keepPly = false)
            if (!g.analysed) runAnalysis(g, r)
        }
    }

    private suspend fun runAnalysis(g: Game, r: GameReplay) {
        analyzer.analyse(g.id).collect { progress ->
            when (progress) {
                is AnalysisProgress.Running ->
                    _state.update { it.copy(analysis = AnalysisStatus.Running(progress.done, progress.total)) }
                is AnalysisProgress.Finished, AnalysisProgress.Skipped -> {
                    val rows = moveAnalysis.forGame(g.id)
                    if (rows.isNotEmpty()) publish(g, r, rows, AnalysisStatus.Done, keepPly = true)
                }
                AnalysisProgress.EngineUnavailable ->
                    _state.update { it.copy(analysis = AnalysisStatus.EngineUnavailable) }
                is AnalysisProgress.Failed ->
                    _state.update { it.copy(analysis = AnalysisStatus.Failed(progress.reason)) }
            }
        }
    }

    private fun publish(g: Game, r: GameReplay, rows: List<MoveAnalysis>, status: AnalysisStatus, keepPly: Boolean) {
        val userSide = if (g.color == "white") Side.White else Side.Black
        val byPly = rows.associateBy { it.ply }
        val moves = r.records.mapIndexed { i, rec ->
            val ply = i + 1
            val row = byPly[ply]
            val fenBefore = r.fens[i]
            val best = row?.bestMoveUci?.takeIf { it.isNotEmpty() }
            ReviewMove(
                ply = ply,
                san = rec.san,
                uci = rec.move.uci,
                fenBefore = fenBefore,
                side = rec.piece.side,
                isUser = rec.piece.side == userSide,
                classification = row?.let { MoveClass.fromStored(it.classification) },
                evalCp = row?.evalCp,
                bestUci = best,
                bestSan = best?.let { uciPvToSan(fenBefore, listOf(it)).firstOrNull() },
            )
        }
        val complete = moves.isNotEmpty() && moves.all { it.evalCp != null }
        val drops = if (complete) AnalysisMath.moverDrops(listOf(baselineCp(r, moves)) + moves.map { it.evalCp!! }, r.whiteMovesFirst) else emptyList()
        val (white, black) = AnalysisMath.accuracies(drops, r.whiteMovesFirst)
        val userAcc = if (userSide == Side.White) white else black
        val botAcc = if (userSide == Side.White) black else white
        val moments = if (complete) {
            moves.filter { it.isUser && it.isMistakeOrWorse }
                .map { KeyMoment(it, drops[it.ply - 1]) }
                .sortedByDescending { it.dropPercent }
                .take(KEY_MOMENTS)
        } else {
            emptyList()
        }
        _state.update { old ->
            old.copy(
                loading = false,
                notFound = false,
                opponent = "Bot ${BotLevel.fromLevel(g.botLevel).label}",
                resultText = g.result.replace("1/2-1/2", "½–½").replace("-", "–"),
                userSide = userSide,
                moves = moves,
                positions = r.states,
                currentPly = if (keepPly) old.currentPly else 0,
                analysis = if (rows.isNotEmpty() && status == AnalysisStatus.Idle) AnalysisStatus.Done else status,
                userAccuracy = userAcc?.let { Math.round(it).toInt() },
                botAccuracy = botAcc?.let { Math.round(it).toInt() },
                keyMoments = moments,
                botLevel = g.botLevel,
            )
        }
    }

    /** The start position's eval is not stored; assume the usual opening edge, or "no change" for FEN starts. */
    private fun baselineCp(r: GameReplay, moves: List<ReviewMove>): Int =
        if (r.standardStart) AnalysisMath.START_CP else moves.first().evalCp!!

    fun goTo(ply: Int) = _state.update { it.copy(currentPly = ply.coerceIn(0, it.plyCount)) }
    fun next() = goTo(_state.value.currentPly + 1)
    fun previous() = goTo(_state.value.currentPly - 1)
    fun first() = goTo(0)
    fun last() = goTo(_state.value.plyCount)

    /** Builds the offline explanation for the move at [ply]; runs one short engine search when it can. */
    fun explain(ply: Int) {
        val s = _state.value
        val move = s.moves.getOrNull(ply - 1) ?: return
        if (ply in s.explanations || ply in s.explaining) return
        _state.update { it.copy(explaining = it.explaining + ply) }
        viewModelScope.launch {
            val before = s.moves.getOrNull(ply - 2)?.evalCp ?: AnalysisMath.START_CP
            val afterWhite = move.evalCp
            val sign = if (move.side == Side.White) 1 else -1
            fun moverScore(whiteCp: Int?) =
                whiteCp?.let { AnalysisMath.scoreFromCp(it * sign) }
            val reply = if (evaluator.isAvailable) {
                val fenAfter = replay?.fens?.getOrNull(ply)
                val pv = fenAfter?.let { runCatching { evaluator.analyse(it, EXPLAIN_DEPTH, 1) }.getOrNull() }
                    ?.firstOrNull()?.pv.orEmpty()
                ReplyFactsCalculator.compute(move.fenBefore, move.uci, pv)
            } else {
                null
            }
            val text = TemplateExplainer.explain(
                ExplainInput(
                    playedSan = move.san,
                    bestSan = move.bestSan,
                    bestScore = moverScore(before),
                    playedScore = moverScore(afterWhite),
                    reply = reply,
                ),
            )
            _state.update { it.copy(explaining = it.explaining - ply, explanations = it.explanations + (ply to text)) }
        }
    }

    companion object {
        const val GAME_ID_KEY = "gameId"
        private const val KEY_MOMENTS = 3
        private const val EXPLAIN_DEPTH = 12
    }
}
