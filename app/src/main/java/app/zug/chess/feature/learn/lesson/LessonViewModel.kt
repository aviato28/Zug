package app.zug.chess.feature.learn.lesson

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.chess.BoardState
import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.Side
import app.zug.chess.core.chess.Square
import app.zug.chess.core.data.settings.SettingsRepository
import app.zug.chess.core.learn.CurriculumRepository
import app.zug.chess.core.learn.DemoStep
import app.zug.chess.core.learn.Lesson
import app.zug.chess.core.learn.MoveStep
import app.zug.chess.core.learn.QuizStep
import app.zug.chess.core.learn.Step
import app.zug.chess.core.learn.TextStep
import app.zug.chess.ui.board.BoardArrow
import app.zug.chess.ui.board.BoardInteraction
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Navigation argument of the lesson screen. */
object LessonArgs {
    const val LESSON_ID = "lessonId"
}

enum class LessonPhase { Loading, NotFound, Playing, Complete }

@Immutable
data class LessonUiState(
    val phase: LessonPhase = LessonPhase.Loading,
    val lessonTitle: String = "",
    val unitName: String = "",
    val stepCount: Int = 0,
    val stepIndex: Int = 0,
    val step: Step? = null,
    /** Null for steps without a board (text steps, quiz without a position). */
    val board: BoardState? = null,
    val orientation: Side = Side.White,
    val interaction: BoardInteraction = BoardInteraction.None,
    val highlights: List<Square> = emptyList(),
    val arrows: List<BoardArrow> = emptyList(),
    val demoPlaying: Boolean = false,
    /** Side the user plays in a move step. */
    val userSide: Side = Side.White,
    val misses: Int = 0,
    val hintVisible: Boolean = false,
    val notQuite: Boolean = false,
    val shakeCount: Int = 0,
    /** The solution is being played out after three misses. */
    val solutionShown: Boolean = false,
    /** Selected quiz option. */
    val selectedOption: Int? = null,
    /** The step is finished and Continue / Next is offered. */
    val stepDone: Boolean = false,
    val cleanSteps: Int = 0,
    val helpedSteps: Int = 0,
    val nextLessonId: String? = null,
    /** Indices of scored (move / quiz) steps, and of those that needed help; read by the onboarding check-in. */
    val scoredIndices: Set<Int> = emptySet(),
    val helpedIndices: Set<Int> = emptySet(),
)

@HiltViewModel
class LessonViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repo: CurriculumRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(LessonUiState())
    val state: StateFlow<LessonUiState> = _state.asStateFlow()

    val haptics: StateFlow<Boolean> = settings.haptics.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private var lesson: Lesson? = null
    private var game: ChessGame? = null
    private var line: List<String> = emptyList()
    private var lineIndex = 0
    private var awaitingUser = false
    private var job: Job? = null
    private var loadJob: Job? = null

    /** True for lessons given to [startCustom] (not in the curriculum): progress is not saved. */
    private var custom = false

    /** Steps that count towards the summary (move and quiz steps), and the ones that needed help. */
    private val scored = HashSet<Int>()
    private val helped = HashSet<Int>()

    init {
        startLesson(savedStateHandle.get<String>(LessonArgs.LESSON_ID).orEmpty())
    }

    fun startLesson(lessonId: String) {
        job?.cancel()
        loadJob?.cancel()
        custom = false
        _state.value = LessonUiState()
        loadJob = viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                repo.lesson(lessonId)?.let { it to repo.unitOf(lessonId).title }
            }
            if (loaded == null || loaded.first.steps.isEmpty()) {
                _state.update { it.copy(phase = LessonPhase.NotFound) }
                return@launch
            }
            lesson = loaded.first
            scored.clear()
            helped.clear()
            _state.update {
                it.copy(
                    phase = LessonPhase.Playing,
                    lessonTitle = loaded.first.title,
                    unitName = loaded.second,
                    stepCount = loaded.first.steps.size,
                )
            }
            enterStep(0)
        }
    }

    /** Plays [lesson] that is not part of the curriculum (the onboarding check-in); nothing is saved as progress. */
    fun startCustom(lesson: Lesson, unitName: String) {
        job?.cancel()
        loadJob?.cancel()
        custom = true
        this.lesson = lesson
        scored.clear()
        helped.clear()
        _state.value = LessonUiState(
            phase = LessonPhase.Playing,
            lessonTitle = lesson.title,
            unitName = unitName,
            stepCount = lesson.steps.size,
        )
        if (lesson.steps.isEmpty()) complete(lesson) else enterStep(0)
    }

    fun legalMoves(from: Square): List<Move> = game?.legalMoves(from).orEmpty()

    /** Next on text and demo steps, Continue after a finished move or quiz step. */
    fun next() {
        val l = lesson ?: return
        val s = _state.value
        if (s.phase != LessonPhase.Playing) return
        if (s.stepIndex + 1 < l.steps.size) enterStep(s.stepIndex + 1) else complete(l)
    }

    fun replayDemo() {
        val s = _state.value
        if (s.step is DemoStep && !s.demoPlaying) enterStep(s.stepIndex)
    }

    fun answerQuiz(index: Int) {
        val s = _state.value
        val quiz = s.step as? QuizStep ?: return
        if (s.selectedOption != null) return
        scored += s.stepIndex
        if (index != quiz.answer) helped += s.stepIndex
        _state.update { it.copy(selectedOption = index, stepDone = true) }
    }

    fun onMove(move: Move) {
        val s = _state.value
        val step = s.step as? MoveStep ?: return
        val g = game ?: return
        if (!awaitingUser || s.stepDone) return
        val expected = line[lineIndex]
        val correct = move.uci == expected || (lineIndex == 0 && move.uci in step.accept)
        if (!correct) {
            wrongMove(step, s.misses + 1)
            return
        }
        g.move(move.from, move.to, move.promotion)
        val alternative = move.uci != expected
        lineIndex++
        awaitingUser = false
        publishBoard(notQuite = false)
        if (alternative || lineIndex >= line.size) {
            finishMove(helpedStep = false)
            return
        }
        job = viewModelScope.launch {
            delay(REPLY_MS)
            g.move(line[lineIndex])
            lineIndex++
            if (lineIndex >= line.size) {
                publishBoard()
                finishMove(helpedStep = false)
            } else {
                awaitingUser = true
                publishBoard()
            }
        }
    }

    private fun wrongMove(step: MoveStep, misses: Int) {
        _state.update {
            it.copy(
                misses = misses,
                shakeCount = it.shakeCount + 1,
                notQuite = true,
                hintVisible = misses >= HINT_AFTER_MISSES,
            )
        }
        if (misses >= SOLUTION_AFTER_MISSES) playSolution(step)
    }

    private fun playSolution(step: MoveStep) {
        val g = game ?: return
        awaitingUser = false
        _state.update { it.copy(solutionShown = true, interaction = BoardInteraction.None) }
        job = viewModelScope.launch {
            delay(SOLUTION_START_MS)
            while (lineIndex < line.size) {
                g.move(line[lineIndex])
                lineIndex++
                publishBoard()
                delay(SOLUTION_MS)
            }
            finishMove(helpedStep = true)
        }
    }

    private fun finishMove(helpedStep: Boolean) {
        val index = _state.value.stepIndex
        scored += index
        if (helpedStep) helped += index
        awaitingUser = false
        _state.update { it.copy(stepDone = true, notQuite = false, interaction = BoardInteraction.None) }
    }

    private fun publishBoard(notQuite: Boolean? = null) {
        val g = game ?: return
        _state.update {
            it.copy(
                board = g.state,
                interaction = interactionFor(it.userSide),
                notQuite = notQuite ?: it.notQuite,
            )
        }
    }

    private fun interactionFor(side: Side) = when {
        !awaitingUser -> BoardInteraction.None
        side == Side.White -> BoardInteraction.White
        else -> BoardInteraction.Black
    }

    private fun enterStep(index: Int) {
        job?.cancel()
        val l = lesson ?: return
        val step = l.steps[index]
        awaitingUser = false
        game = null
        line = emptyList()
        lineIndex = 0
        val base = _state.value.copy(
            stepIndex = index,
            step = step,
            board = null,
            interaction = BoardInteraction.None,
            highlights = emptyList(),
            arrows = emptyList(),
            demoPlaying = false,
            misses = 0,
            hintVisible = false,
            notQuite = false,
            solutionShown = false,
            selectedOption = null,
            stepDone = false,
        )
        when (step) {
            is TextStep -> _state.value = base.copy(stepDone = true)
            is DemoStep -> startDemo(step, base)
            is MoveStep -> startMove(step, base)
            is QuizStep -> {
                val g = step.fen?.let { ChessGame.fromFen(it) }
                _state.value = if (g == null) base else base.copy(board = g.state, orientation = orientationOf(step, g))
            }
        }
    }

    private fun startDemo(step: DemoStep, base: LessonUiState) {
        val g = ChessGame.fromFen(step.fen)
        if (g == null) {
            _state.value = base.copy(stepDone = true)
            return
        }
        game = g
        _state.value = base.copy(board = g.state, orientation = orientationOf(step, g), demoPlaying = step.moves.isNotEmpty())
        job = viewModelScope.launch {
            if (step.moves.isNotEmpty()) delay(DEMO_START_MS)
            for (uci in step.moves) {
                g.move(uci)
                _state.update { it.copy(board = g.state) }
                delay(DEMO_MOVE_MS)
            }
            _state.update {
                it.copy(
                    demoPlaying = false,
                    stepDone = true,
                    highlights = step.highlights.mapNotNull(Square::fromName),
                    arrows = step.arrows.mapNotNull { pair ->
                        val from = pair.getOrNull(0)?.let(Square::fromName)
                        val to = pair.getOrNull(1)?.let(Square::fromName)
                        if (from != null && to != null) BoardArrow(from, to) else null
                    },
                )
            }
        }
    }

    private fun startMove(step: MoveStep, base: LessonUiState) {
        val g = ChessGame.fromFen(step.fen)
        if (g == null || step.line.isEmpty()) {
            _state.value = base.copy(stepDone = true)
            return
        }
        game = g
        line = step.line
        awaitingUser = true
        val side = g.sideToMove
        _state.value = base.copy(
            board = g.state,
            orientation = orientationOf(step, g),
            userSide = side,
            interaction = interactionFor(side),
        )
    }

    private fun orientationOf(step: Step, g: ChessGame): Side = when (step.orientation) {
        "white" -> Side.White
        "black" -> Side.Black
        else -> g.sideToMove
    }

    private fun complete(l: Lesson) {
        job?.cancel()
        val total = scored.size
        val helpedCount = scored.count { it in helped }
        _state.update {
            it.copy(
                phase = LessonPhase.Complete,
                board = null,
                step = null,
                stepIndex = l.steps.size,
                cleanSteps = total - helpedCount,
                helpedSteps = helpedCount,
                scoredIndices = scored.toSet(),
                helpedIndices = helped.toSet(),
            )
        }
        if (custom) return
        viewModelScope.launch {
            repo.markDone(l.id)
            val next = repo.nextLesson()
            _state.update { it.copy(nextLessonId = next?.id) }
        }
    }

    /** Opens the next lesson in curriculum order from the summary card. */
    fun continueToNext() {
        _state.value.nextLessonId?.let(::startLesson)
    }

    companion object {
        const val DEMO_START_MS = 600L
        const val DEMO_MOVE_MS = 900L
        const val REPLY_MS = 500L
        const val SOLUTION_START_MS = 500L
        const val SOLUTION_MS = 800L
        const val HINT_AFTER_MISSES = 2
        const val SOLUTION_AFTER_MISSES = 3
    }
}
