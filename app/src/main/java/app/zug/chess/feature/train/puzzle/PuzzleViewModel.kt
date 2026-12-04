package app.zug.chess.feature.train.puzzle

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.chess.BoardState
import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.Side
import app.zug.chess.core.chess.Square
import app.zug.chess.core.data.db.ReviewItem
import app.zug.chess.core.data.games.GameRepository
import app.zug.chess.core.data.puzzles.Puzzle
import app.zug.chess.core.data.puzzles.PuzzleMoveResult
import app.zug.chess.core.data.puzzles.PuzzleOutcome
import app.zug.chess.core.data.puzzles.PuzzleRepository
import app.zug.chess.core.data.puzzles.PuzzleSession
import app.zug.chess.core.data.puzzles.SprintProgress
import app.zug.chess.core.data.puzzles.ThemeNames
import app.zug.chess.core.data.puzzles.ThinkFirst
import app.zug.chess.core.data.puzzles.ThreatQuestion
import app.zug.chess.core.data.puzzles.ThreatQuiz
import app.zug.chess.core.data.ratings.RatingKind
import app.zug.chess.core.data.ratings.RatingRepository
import app.zug.chess.core.data.review.ReviewRepository
import app.zug.chess.core.data.review.ReviewType
import app.zug.chess.core.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Navigation arguments of the puzzle screen. */
object PuzzleArgs {
    const val MODE = "mode"
    const val THEME = "theme"

    /** Session drills: stop after this many puzzles and report done (0 = no limit). */
    const val LIMIT = "limit"

    /** Session drills: comma-separated theme keys to rotate through (overrides [THEME]). */
    const val THEMES = "themes"
}

enum class PuzzleMode(val key: String) {
    /** Rated puzzles near the user's rating. */
    Rated("rated"),

    /** Rated puzzles restricted to one theme. */
    Theme("theme"),

    /** The spaced-repetition queue. */
    Review("review"),

    /** 3-minute timed run. */
    Sprint("sprint");

    companion object {
        fun fromKey(key: String?): PuzzleMode = entries.firstOrNull { it.key == key } ?: Rated
    }
}

enum class PuzzlePhase {
    Loading,

    /** No puzzle pack installed. */
    Unavailable,

    /** The session limit was reached; the screen calls its onDone. */
    LimitReached,

    /** Nothing to show: no puzzles for the theme, or nothing due. */
    Empty,

    /** Board shown, the opponent's setup move is about to be played. */
    Setup,

    /** Think-first sheet is up. */
    Quiz,
    Solving,

    /** The user's correct move is flashing, then the reply plays. */
    Replying,
    Finished,
    ReviewDone,
    SprintOver,
}

/** Short messages under the board. */
sealed interface PuzzleNotice {
    data object Correct : PuzzleNotice
    data object TryAgain : PuzzleNotice
    data object GoodEye : PuzzleNotice
}

@Immutable
data class QuizUi(val question: ThreatQuestion, val selected: Int? = null)

@Immutable
data class PuzzleResultUi(val outcome: PuzzleOutcome, val ratingBefore: Int?, val ratingAfter: Int?) {
    val delta: Int? get() = if (ratingBefore != null && ratingAfter != null) ratingAfter - ratingBefore else null
}

@Immutable
data class SprintUi(
    val remainingMs: Long,
    val solved: Int,
    val fails: Int,
    val highestSolved: Int,
    val best: Int,
    val newBest: Boolean,
)

@Immutable
data class PuzzleUiState(
    val mode: PuzzleMode,
    val phase: PuzzlePhase = PuzzlePhase.Loading,
    val board: BoardState = BoardState.Empty,
    val orientation: Side = Side.White,
    /** Side the user plays (shown as "White to move"). */
    val userSide: Side = Side.White,
    val userRating: Int = RatingRepository.START_RATING.roundToInt(),
    /** Friendly theme names; empty until the puzzle is done (except in theme mode, where the user chose it). */
    val themes: List<String> = emptyList(),
    val notice: PuzzleNotice? = null,
    /** Increments on every wrong move; the screen shakes the board and buzzes on each change. */
    val shakeCount: Int = 0,
    val hintSquare: Square? = null,
    val hintArrow: Move? = null,
    val quiz: QuizUi? = null,
    val result: PuzzleResultUi? = null,
    /** Bot level of the game a personal puzzle came from. */
    val fromGameBotLevel: Int? = null,
    val isPersonal: Boolean = false,
    /** 1-based position in the review queue and its size. */
    val reviewPosition: Int = 0,
    val reviewTotal: Int = 0,
    val sprint: SprintUi? = null,
    /** Session limit (0 = none) and the 1-based number of the current puzzle in it. */
    val limit: Int = 0,
    val position: Int = 0,
) {
    val boardInteractive: Boolean get() = phase == PuzzlePhase.Solving
    val canAct: Boolean get() = phase == PuzzlePhase.Solving
}

/**
 * Drives the puzzle screen in all four modes. Chess rules and the solve logic live in [PuzzleSession]; this
 * adds the timing (setup move, ✓ flash, reply, solution playback), Think-first, recording and the sprint.
 *
 * The board shown is a separate [ChessGame] that mirrors the session, so moves can be animated one at a time
 * even though the session plays a correct move and its reply in a single step.
 */
@HiltViewModel
class PuzzleViewModel internal constructor(
    private val puzzles: PuzzleRepository,
    private val ratings: RatingRepository,
    private val reviews: ReviewRepository,
    private val games: GameRepository,
    private val settings: SettingsRepository,
    saved: SavedStateHandle,
    private val clock: () -> Long,
    private val random: Random,
) : ViewModel() {

    @Inject
    constructor(
        puzzles: PuzzleRepository,
        ratings: RatingRepository,
        reviews: ReviewRepository,
        games: GameRepository,
        settings: SettingsRepository,
        saved: SavedStateHandle,
    ) : this(puzzles, ratings, reviews, games, settings, saved, System::currentTimeMillis, Random.Default)

    private val mode = PuzzleMode.fromKey(saved.get<String>(PuzzleArgs.MODE))
    private val theme: String? = saved.get<String>(PuzzleArgs.THEME)?.takeIf { it.isNotBlank() }
    private val limit: Int = (saved.get<Int>(PuzzleArgs.LIMIT) ?: 0).coerceAtLeast(0)
    private val themeRotation: List<String> =
        saved.get<String>(PuzzleArgs.THEMES).orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** Puzzles finished (recorded) in this screen; drives the limit and the theme rotation. */
    private var finishedCount = 0

    private fun currentTheme(): String? = themeRotation.takeIf { it.isNotEmpty() }?.let { it[finishedCount % it.size] } ?: theme

    val haptics: StateFlow<Boolean> = settings.haptics.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private var session: PuzzleSession? = null
    private var display: ChessGame? = null
    private var puzzle: Puzzle? = null
    private var currentItem: ReviewItem? = null
    private var recorded = false
    private var hintLevel = 0

    private var queue: List<ReviewItem> = emptyList()
    private var queueIndex = 0

    private var sprint = SprintProgress()
    private var sprintBest = 0
    private var sprintNewBest = false
    private var sprintEnded = false
    private var sprintStartMs = 0L
    private val seen = HashSet<String>()

    private var loadJob: Job? = null
    private var playbackJob: Job? = null
    private var noticeJob: Job? = null
    private var tickerJob: Job? = null

    private var ui = PuzzleUiState(mode = mode)
    private val _state = MutableStateFlow(ui)
    val state: StateFlow<PuzzleUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            ratings.observe(RatingKind.PUZZLE).collect { r -> update { copy(userRating = r.rating.roundToInt()) } }
        }
        viewModelScope.launch {
            if (mode == PuzzleMode.Review) {
                queue = reviews.dueItems(limit = if (limit > 0) minOf(limit, REVIEW_BATCH) else REVIEW_BATCH)
                update { copy(reviewTotal = queue.size) }
            }
            loadNext()
        }
    }

    fun legalMoves(from: Square): List<Move> = display?.legalMoves(from).orEmpty()

    // --- loading ---------------------------------------------------------------------------------

    private fun loadNext() {
        playbackJob?.cancel()
        noticeJob?.cancel()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            repeat(MAX_CORRUPT_RETRIES) {
                val (p, item) = fetch() ?: return@launch
                if (start(p, item)) return@launch
                if (mode == PuzzleMode.Review) queueIndex++
            }
            update { copy(phase = PuzzlePhase.Empty) }
        }
    }

    /** The next puzzle, or null after publishing the matching empty phase. */
    private suspend fun fetch(): Pair<Puzzle, ReviewItem?>? {
        if (mode == PuzzleMode.Review) {
            while (queueIndex < queue.size) {
                val item = queue[queueIndex]
                val p = resolve(item)
                if (p != null) return p to item
                queueIndex++
            }
            update { copy(phase = if (queue.isEmpty()) PuzzlePhase.Empty else PuzzlePhase.ReviewDone) }
            return null
        }
        if (!puzzles.isAvailable) {
            update { copy(phase = PuzzlePhase.Unavailable) }
            return null
        }
        val p = when (mode) {
            PuzzleMode.Sprint -> puzzles.next(sprint.targetRating, null, seen)
            PuzzleMode.Theme -> puzzles.next(ratings.current(RatingKind.PUZZLE).rating.roundToInt(), currentTheme())
            else -> puzzles.next(ratings.current(RatingKind.PUZZLE).rating.roundToInt())
        }
        if (p == null) {
            update { copy(phase = PuzzlePhase.Empty) }
            return null
        }
        seen += p.id
        return p to null
    }

    private suspend fun resolve(item: ReviewItem): Puzzle? = when (item.type) {
        ReviewType.PUZZLE -> puzzles.byId(item.refId)
        ReviewType.PERSONAL_PUZZLE -> item.refId.toLongOrNull()?.let { reviews.personalPuzzle(it) }
            ?.let { Puzzle.personal("personal:${it.id}", it.fen, it.solutionUci) }
        else -> null
    }

    /** Shows [p]; returns false when its data is corrupt. */
    private suspend fun start(p: Puzzle, item: ReviewItem?): Boolean {
        val s = PuzzleSession.create(p, if (mode == PuzzleMode.Sprint) 1 else PuzzleSession.DEFAULT_MAX_MISTAKES) ?: return false
        val game = ChessGame.fromFen(p.fen) ?: return false
        session = s
        display = game
        puzzle = p
        currentItem = item
        recorded = false
        hintLevel = 0
        val botLevel = if (item?.type == ReviewType.PERSONAL_PUZZLE) {
            item.refId.toLongOrNull()?.let { reviews.personalPuzzle(it) }?.let { games.getGame(it.gameId)?.botLevel }
        } else {
            null
        }
        update {
            copy(
                phase = PuzzlePhase.Setup,
                board = game.state,
                orientation = p.userSide,
                userSide = p.userSide,
                themes = if (mode == PuzzleMode.Theme) listOfNotNull(currentTheme()).map(ThemeNames::nameOf) else emptyList(),
                notice = null,
                hintSquare = null,
                hintArrow = null,
                quiz = null,
                result = null,
                fromGameBotLevel = botLevel,
                isPersonal = item?.type == ReviewType.PERSONAL_PUZZLE,
                reviewPosition = if (mode == PuzzleMode.Review) queueIndex + 1 else 0,
                sprint = if (mode == PuzzleMode.Sprint) sprintUi() else null,
                limit = limit,
                position = finishedCount + 1,
            )
        }
        if (mode == PuzzleMode.Sprint) ensureTicker()
        val setup = p.setupMove
        if (setup != null) {
            delay(SETUP_DELAY_MS)
            game.move(setup.from, setup.to, setup.promotion)
            update { copy(board = game.state) }
        }
        val prompt = ThinkFirst.shouldPrompt(
            puzzleRating = ratings.current(RatingKind.PUZZLE).rating,
            enabled = settings.thinkFirst.first() && !p.isPersonal(),
            sprint = mode == PuzzleMode.Sprint,
            random = random,
        )
        // A failing quiz must never keep the puzzle from starting.
        val question = if (prompt) {
            try {
                ThreatQuiz.generate(s.fen, random)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        if (question != null) {
            update { copy(phase = PuzzlePhase.Quiz, quiz = QuizUi(question)) }
        } else {
            beginSolving()
        }
        return true
    }

    private fun Puzzle.isPersonal() = setupMove == null

    private fun beginSolving() {
        session?.start(clock())
        update { copy(phase = PuzzlePhase.Solving, quiz = null) }
    }

    // --- Think first -----------------------------------------------------------------------------

    fun answerQuiz(index: Int) {
        val q = ui.quiz ?: return
        if (q.selected != null) return
        val correct = index == q.question.correctIndex
        update { copy(quiz = q.copy(selected = index)) }
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch {
            if (correct) {
                update { copy(quiz = null, notice = PuzzleNotice.GoodEye) }
                beginSolving()
                delay(NOTICE_MS)
                update { if (notice == PuzzleNotice.GoodEye) copy(notice = null) else this }
            } else {
                delay(WRONG_ANSWER_MS)
                beginSolving()
            }
        }
    }

    /** The sheet was swiped away without answering. */
    fun skipQuiz() {
        if (ui.phase == PuzzlePhase.Quiz && ui.quiz?.selected == null) beginSolving()
    }

    // --- solving ---------------------------------------------------------------------------------

    fun onMove(move: Move) {
        val s = session ?: return
        val game = display ?: return
        if (ui.phase != PuzzlePhase.Solving) return
        when (val r = s.submit(move, clock())) {
            PuzzleMoveResult.Illegal, PuzzleMoveResult.Finished -> Unit
            is PuzzleMoveResult.Wrong -> {
                showNotice(PuzzleNotice.TryAgain, NOTICE_MS)
                update { copy(shakeCount = shakeCount + 1) }
                if (r.failed) onFailed(remaining = remainingSolution())
            }
            is PuzzleMoveResult.Correct -> {
                val m = r.played.move
                game.move(m.from, m.to, m.promotion)
                hintLevel = 0
                noticeJob?.cancel()
                update {
                    copy(board = game.state, phase = PuzzlePhase.Replying, notice = PuzzleNotice.Correct, hintSquare = null, hintArrow = null)
                }
                playbackJob = viewModelScope.launch {
                    delay(FLASH_MS)
                    r.reply?.let {
                        game.move(it.move.from, it.move.to, it.move.promotion)
                        update { copy(board = game.state) }
                    }
                    val outcome = r.outcome
                    if (r.solved && outcome != null) {
                        onSolved(outcome)
                    } else {
                        update { copy(phase = PuzzlePhase.Solving, notice = null) }
                    }
                }
            }
        }
    }

    fun hint() {
        val s = session ?: return
        if (ui.phase != PuzzlePhase.Solving || mode == PuzzleMode.Sprint) return
        val from = s.hint(clock()) ?: return
        hintLevel++
        val arrow = if (hintLevel >= 2) s.expectedMove else null
        update { copy(hintSquare = from, hintArrow = arrow) }
    }

    /** Gives up: the puzzle counts as failed and the solution is played out. */
    fun showSolution() {
        val s = session ?: return
        if (ui.phase != PuzzlePhase.Solving || mode == PuzzleMode.Sprint) return
        onFailed(remaining = s.giveUp(clock()))
    }

    /** Skip: counts as failed when any move was made, otherwise just moves on. */
    fun skip() {
        val s = session ?: return
        if (ui.phase != PuzzlePhase.Solving) return
        if (s.solutionIndex > 0 || s.mistakes > 0) {
            s.giveUp(clock())
            onFailed(remaining = emptyList(), advance = true)
        } else {
            advance()
        }
    }

    /** Next button after a finished puzzle. */
    fun next() {
        if (ui.phase == PuzzlePhase.Finished) advance()
    }

    private fun advance() {
        if (limit > 0 && finishedCount >= limit) {
            update { copy(phase = PuzzlePhase.LimitReached, notice = null) }
            return
        }
        if (mode == PuzzleMode.Review) queueIndex++
        loadNext()
    }

    private fun remainingSolution(): List<Move> {
        val s = session ?: return emptyList()
        return s.puzzle.solution.drop(s.solutionIndex)
    }

    private fun onSolved(outcome: PuzzleOutcome) {
        playbackJob = viewModelScope.launch {
            val result = recordSafely(outcome)
            if (mode == PuzzleMode.Sprint) {
                sprint = sprint.onSolved(puzzle?.rating ?: 0)
                loadNext()
            } else {
                update { copy(phase = PuzzlePhase.Finished, notice = null, result = result, themes = revealedThemes()) }
            }
        }
    }

    private fun onFailed(remaining: List<Move>, advance: Boolean = false) {
        update { copy(phase = PuzzlePhase.Replying) }
        playbackJob = viewModelScope.launch {
            val result = recordSafely(PuzzleOutcome.Failed)
            if (mode == PuzzleMode.Sprint) {
                sprint = sprint.onFailed()
                update { copy(sprint = sprintUi()) }
                if (sprint.isOver) {
                    endSprint()
                } else {
                    delay(SPRINT_FAIL_PAUSE_MS)
                    loadNext()
                }
                return@launch
            }
            if (advance) {
                advance()
                return@launch
            }
            update { copy(phase = PuzzlePhase.Finished, notice = null, result = result, themes = revealedThemes(), hintSquare = null, hintArrow = null) }
            val game = display ?: return@launch
            for (m in remaining) {
                delay(PLAYBACK_MS)
                game.move(m.from, m.to, m.promotion)
                update { copy(board = game.state) }
            }
        }
    }

    private fun revealedThemes(): List<String> =
        puzzle?.themes.orEmpty().filter { it !in ThemeNames.NEUTRAL }.take(MAX_THEME_CHIPS).map(ThemeNames::nameOf)

    /** [record] that cannot take the playback job (and with it the puzzle's final state) down on a storage error. */
    private suspend fun recordSafely(outcome: PuzzleOutcome): PuzzleResultUi =
        try {
            record(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            PuzzleResultUi(outcome, null, null)
        }

    /** Stores the attempt and updates rating / review queue. Runs once per puzzle. */
    private suspend fun record(outcome: PuzzleOutcome): PuzzleResultUi {
        val p = puzzle ?: return PuzzleResultUi(outcome, null, null)
        val timeMs = session?.result()?.timeMs ?: 0L
        if (recorded) return PuzzleResultUi(outcome, null, null)
        recorded = true
        finishedCount++
        val clean = outcome == PuzzleOutcome.SolvedClean
        puzzles.recordAttempt(p.id, clean, timeMs, clock())
        return when (mode) {
            PuzzleMode.Review -> {
                currentItem?.let { reviews.grade(it.id, outcome, timeMs) }
                PuzzleResultUi(outcome, null, null)
            }
            PuzzleMode.Sprint -> PuzzleResultUi(outcome, null, null)
            else -> {
                val before = ratings.current(RatingKind.PUZZLE).rating.roundToInt()
                val after = ratings.recordPuzzle(p.rating, p.rd, clean).rating.roundToInt()
                if (outcome == PuzzleOutcome.Failed) reviews.addPuzzleForReview(p.id)
                PuzzleResultUi(outcome, before, after)
            }
        }
    }

    // --- sprint ----------------------------------------------------------------------------------

    private fun sprintUi(): SprintUi {
        val remaining = if (sprintStartMs == 0L) SprintProgress.DURATION_MS
        else (SprintProgress.DURATION_MS - (clock() - sprintStartMs)).coerceAtLeast(0)
        return SprintUi(remaining, sprint.solved, sprint.fails, sprint.highestSolved, sprintBest, sprintNewBest)
    }

    private fun ensureTicker() {
        if (tickerJob?.isActive == true || sprintEnded) return
        if (sprintStartMs == 0L) sprintStartMs = clock()
        tickerJob = viewModelScope.launch {
            while (!sprintEnded) {
                update { copy(sprint = sprintUi()) }
                if (sprintUi().remainingMs <= 0) {
                    endSprint()
                    return@launch
                }
                delay(TICK_MS)
            }
        }
    }

    private suspend fun endSprint() {
        if (sprintEnded) return
        sprintEnded = true
        loadJob?.cancel()
        sprintNewBest = settings.recordSprintScore(sprint.solved)
        sprintBest = settings.sprintBest.first()
        update { copy(phase = PuzzlePhase.SprintOver, quiz = null, notice = null, sprint = sprintUi()) }
    }

    fun restartSprint() {
        if (mode != PuzzleMode.Sprint || !sprintEnded) return
        sprint = SprintProgress()
        sprintEnded = false
        sprintNewBest = false
        sprintStartMs = 0L
        seen.clear()
        tickerJob?.cancel()
        tickerJob = null
        loadNext()
    }

    // --- helpers ---------------------------------------------------------------------------------

    private fun showNotice(n: PuzzleNotice, ms: Long) {
        noticeJob?.cancel()
        update { copy(notice = n) }
        noticeJob = viewModelScope.launch {
            delay(ms)
            update { if (notice == n) copy(notice = null) else this }
        }
    }

    private fun update(block: PuzzleUiState.() -> PuzzleUiState) {
        ui = ui.block()
        _state.value = ui
    }

    companion object {
        const val SETUP_DELAY_MS = 600L
        const val FLASH_MS = 350L
        const val PLAYBACK_MS = 700L
        const val NOTICE_MS = 1_600L
        const val WRONG_ANSWER_MS = 2_200L
        const val SPRINT_FAIL_PAUSE_MS = 400L
        private const val TICK_MS = 200L
        private const val REVIEW_BATCH = 20
        private const val MAX_CORRUPT_RETRIES = 5
        private const val MAX_THEME_CHIPS = 3
    }
}
