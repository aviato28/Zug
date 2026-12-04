package app.zug.chess.feature.learn.lesson

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zug.chess.R
import app.zug.chess.core.chess.Side
import app.zug.chess.core.learn.DemoStep
import app.zug.chess.core.learn.MoveStep
import app.zug.chess.core.learn.QuizStep
import app.zug.chess.core.learn.TextStep
import app.zug.chess.ui.board.ChessBoard
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugButtonStyle
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.components.ZugChip
import app.zug.chess.ui.theme.ZugTheme
import kotlin.math.roundToInt

/**
 * The lesson player. [onFinish] is "Back to map" after the summary; [onBack] is the close button.
 * The view model reads the lesson id from the navigation argument [LessonArgs.LESSON_ID]; [lessonId] documents it.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun LessonScreen(
    lessonId: String,
    onFinish: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** False inside the daily session: no "next lesson" shortcut, the session decides what comes next. */
    allowNextLesson: Boolean = true,
    viewModel: LessonViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val haptics by viewModel.haptics.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Header(ui, onBack)
        when (ui.phase) {
            LessonPhase.Loading -> Spacer(Modifier.weight(1f))
            LessonPhase.NotFound -> NotFound(onBack)
            LessonPhase.Playing -> StepContent(ui, haptics, viewModel)
            LessonPhase.Complete -> Summary(ui, allowNextLesson, onContinue = viewModel::continueToNext, onMap = onFinish)
        }
    }
}

@Composable
private fun Header(ui: LessonUiState, onBack: () -> Unit) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimens.space12),
    ) {
        ZugChip(text = stringResource(R.string.lesson_close), outlined = true, onClick = onBack)
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(dimens.space4)) {
            repeat(ui.stepCount) { i ->
                val color = when {
                    i < ui.stepIndex || (i == ui.stepIndex && ui.stepDone) || ui.phase == LessonPhase.Complete -> colors.accent
                    i == ui.stepIndex -> colors.text
                    else -> colors.hairline
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(dimens.space4)
                        .clip(CircleShape)
                        .background(color),
                )
            }
        }
        if (ui.stepCount > 0) {
            Text(
                text = stringResource(R.string.lesson_step_counter, (ui.stepIndex + 1).coerceAtMost(ui.stepCount), ui.stepCount),
                style = ZugTheme.typography.monoCaption,
                color = colors.muted,
            )
        }
    }
}

@Composable
internal fun StepContent(ui: LessonUiState, haptics: Boolean, vm: LessonViewModel) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    val step = ui.step ?: return
    val kind = stringResource(
        when (step) {
            is TextStep -> R.string.lesson_kind_text
            is DemoStep -> R.string.lesson_kind_demo
            is MoveStep -> R.string.lesson_kind_move
            is QuizStep -> R.string.lesson_kind_quiz
        },
    )

    Column(modifier = Modifier.fillMaxSize()) {
        // Title row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.lesson_unit_kind, ui.unitName, kind),
                    style = ZugTheme.typography.caption,
                    color = colors.muted,
                )
                Text(text = ui.lessonTitle, style = ZugTheme.typography.title, color = colors.text)
            }
            when (step) {
                is DemoStep -> if (!ui.demoPlaying) {
                    ZugChip(text = stringResource(R.string.lesson_replay), onClick = vm::replayDemo)
                }
                is MoveStep -> ZugChip(text = stringResource(R.string.lesson_attempts) + " " + ui.misses)
                else -> Unit
            }
        }

        val board = ui.board
        if (board != null) {
            LessonBoard(ui, haptics, vm)
        }

        // Body: fills the space under the board and scrolls on small screens.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.screenPadding, vertical = dimens.space12),
            verticalArrangement = if (board == null) Arrangement.Center else Arrangement.spacedBy(dimens.space12),
        ) {
            when (step) {
                is TextStep -> TextCard(step.text, large = board == null)
                is DemoStep -> {
                    TextCard(step.text)
                    SideChip(ui)
                }
                is MoveStep -> MoveBody(ui, step)
                is QuizStep -> QuizBody(ui, step, onAnswer = vm::answerQuiz)
            }
        }

        // Actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
            verticalArrangement = Arrangement.spacedBy(dimens.space8),
        ) {
            when (step) {
                is TextStep, is DemoStep ->
                    ZugButton(text = stringResource(R.string.lesson_next), onClick = vm::next)
                is MoveStep, is QuizStep -> if (ui.stepDone) {
                    ZugButton(text = stringResource(R.string.lesson_continue), onClick = vm::next)
                }
            }
        }
    }
}

@Composable
private fun LessonBoard(ui: LessonUiState, haptics: Boolean, vm: LessonViewModel) {
    val colors = ZugTheme.colors
    val density = LocalDensity.current
    val feedback = LocalHapticFeedback.current
    val shake = remember { Animatable(0f) }
    val tint = remember { Animatable(0f) }
    val amplitudePx = with(density) { ZugTheme.dimens.space4.toPx() }

    LaunchedEffect(ui.shakeCount) {
        if (ui.shakeCount == 0) return@LaunchedEffect
        if (haptics) feedback.performHapticFeedback(HapticFeedbackType.LongPress)
        tint.snapTo(1f)
        repeat(SHAKES) {
            shake.animateTo(1f, tween(SHAKE_MS))
            shake.animateTo(-1f, tween(SHAKE_MS))
        }
        shake.animateTo(0f, tween(SHAKE_MS))
        tint.animateTo(0f, tween(TINT_FADE_MS))
    }

    val board = ui.board ?: return
    Box(modifier = Modifier.fillMaxWidth().offset { IntOffset((shake.value * amplitudePx).roundToInt(), 0) }) {
        ChessBoard(
            state = board,
            onMove = vm::onMove,
            legalMoves = vm::legalMoves,
            modifier = Modifier.fillMaxWidth(),
            orientation = ui.orientation,
            interaction = ui.interaction,
            highlights = ui.highlights,
            arrows = ui.arrows,
            hapticsEnabled = haptics,
        )
        val tintColor = colors.blunder
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind { drawRect(tintColor.copy(alpha = TINT_ALPHA * tint.value)) },
        )
    }
}

@Composable
private fun TextCard(text: String, large: Boolean = false) {
    ZugCard(modifier = Modifier.fillMaxWidth(), raised = true) {
        Text(
            text = text,
            style = if (large) ZugTheme.typography.title else ZugTheme.typography.bodyLarge,
            color = ZugTheme.colors.text,
        )
    }
}

@Composable
private fun SideChip(ui: LessonUiState) {
    val board = ui.board ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        ZugChip(
            text = stringResource(if (board.sideToMove == Side.White) R.string.lesson_white_to_move else R.string.lesson_black_to_move),
            outlined = true,
        )
    }
}

@Composable
private fun MoveBody(ui: LessonUiState, step: MoveStep) {
    val colors = ZugTheme.colors
    val dimens = ZugTheme.dimens
    ZugCard(modifier = Modifier.fillMaxWidth(), raised = true) {
        Text(
            text = stringResource(R.string.lesson_your_move) + " · " +
                stringResource(if (ui.userSide == Side.White) R.string.lesson_white_to_move else R.string.lesson_black_to_move),
            style = ZugTheme.typography.label,
            color = colors.text,
        )
        Text(
            text = step.text,
            style = ZugTheme.typography.body,
            color = colors.muted,
            modifier = Modifier.padding(top = dimens.space4),
        )
    }
    if (ui.notQuite && !ui.solutionShown) {
        Text(text = stringResource(R.string.lesson_not_quite), style = ZugTheme.typography.title, color = colors.mistake)
        Text(text = stringResource(R.string.lesson_try_again), style = ZugTheme.typography.caption, color = colors.muted)
    }
    if (ui.hintVisible && !ui.stepDone) {
        ZugCard(modifier = Modifier.fillMaxWidth(), outlined = true) {
            Text(text = stringResource(R.string.lesson_hint_title), style = ZugTheme.typography.label, color = colors.inaccuracy)
            Text(
                text = step.hint.ifBlank { stringResource(R.string.lesson_hint_default) },
                style = ZugTheme.typography.body,
                color = colors.text,
                modifier = Modifier.padding(top = dimens.space4),
            )
        }
    }
    if (ui.solutionShown && !ui.stepDone) {
        Text(text = stringResource(R.string.lesson_solution_shown), style = ZugTheme.typography.label, color = colors.muted)
    }
    if (ui.stepDone) {
        ZugCard(modifier = Modifier.fillMaxWidth(), outlined = true) {
            Text(
                text = stringResource(if (ui.solutionShown) R.string.lesson_solution_shown else R.string.lesson_correct),
                style = ZugTheme.typography.title,
                color = if (ui.solutionShown) colors.inaccuracy else colors.good,
            )
            val success = step.success.ifBlank { stringResource(R.string.lesson_correct_default) }
            Text(
                text = success,
                style = ZugTheme.typography.body,
                color = colors.text,
                modifier = Modifier.padding(top = dimens.space4),
            )
        }
    }
}

@Composable
private fun QuizBody(ui: LessonUiState, step: QuizStep, onAnswer: (Int) -> Unit) {
    val colors = ZugTheme.colors
    val dimens = ZugTheme.dimens
    ZugCard(modifier = Modifier.fillMaxWidth(), raised = true) {
        Text(text = step.question, style = ZugTheme.typography.title, color = colors.text)
        if (step.text.isNotBlank()) {
            Text(
                text = step.text,
                style = ZugTheme.typography.body,
                color = colors.muted,
                modifier = Modifier.padding(top = dimens.space4),
            )
        }
    }
    val answered = ui.selectedOption != null
    Column(verticalArrangement = Arrangement.spacedBy(dimens.space8)) {
        step.options.forEachIndexed { i, option ->
            val accent: Color? = when {
                answered && i == step.answer -> colors.good
                answered && i == ui.selectedOption -> colors.blunder
                else -> null
            }
            Surface(
                onClick = { onAnswer(i) },
                enabled = !answered,
                shape = ZugTheme.shapes.button,
                color = accent?.copy(alpha = OPTION_TINT) ?: colors.surface2,
                contentColor = colors.text,
                border = BorderStroke(dimens.hairline, accent ?: colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(dimens.space16),
                    horizontalArrangement = Arrangement.spacedBy(dimens.space12),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = ('A' + i).toString(), style = ZugTheme.typography.mono, color = accent ?: colors.muted)
                    Text(text = option, style = ZugTheme.typography.body, color = colors.text)
                }
            }
        }
    }
    if (answered) {
        val correct = ui.selectedOption == step.answer
        Text(
            text = stringResource(if (correct) R.string.lesson_quiz_correct else R.string.lesson_quiz_wrong),
            style = ZugTheme.typography.title,
            color = if (correct) colors.good else colors.blunder,
        )
        if (step.explain.isNotBlank()) {
            Text(text = step.explain, style = ZugTheme.typography.body, color = colors.text)
        }
    }
}

@Composable
private fun Summary(ui: LessonUiState, allowNext: Boolean, onContinue: () -> Unit, onMap: () -> Unit) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.space16),
    ) {
        Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
            ZugCard(modifier = Modifier.fillMaxWidth(), raised = true) {
                Text(text = stringResource(R.string.lesson_complete), style = ZugTheme.typography.headline, color = colors.good)
                Text(
                    text = ui.lessonTitle,
                    style = ZugTheme.typography.body,
                    color = colors.muted,
                    modifier = Modifier.padding(top = dimens.space4),
                )
                if (ui.cleanSteps + ui.helpedSteps > 0) {
                    SummaryRow(stringResource(R.string.lesson_summary_clean), ui.cleanSteps.toString(), colors.good)
                    SummaryRow(stringResource(R.string.lesson_summary_helped), ui.helpedSteps.toString(), colors.inaccuracy)
                } else {
                    Text(
                        text = stringResource(R.string.lesson_summary_none),
                        style = ZugTheme.typography.body,
                        color = colors.text,
                        modifier = Modifier.padding(top = dimens.space12),
                    )
                }
            }
        }
        if (allowNext && ui.nextLessonId != null) {
            ZugButton(text = stringResource(R.string.lesson_next_lesson), onClick = onContinue)
            ZugButton(text = stringResource(R.string.lesson_back_to_map), onClick = onMap, style = ZugButtonStyle.Ghost)
        } else {
            ZugButton(
                text = stringResource(if (allowNext) R.string.lesson_back_to_map else R.string.lesson_continue),
                onClick = onMap,
            )
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = ZugTheme.dimens.space12),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = ZugTheme.typography.body, color = ZugTheme.colors.muted)
        Text(text = value, style = ZugTheme.typography.monoLarge, color = color)
    }
}

@Composable
private fun NotFound(onBack: () -> Unit) {
    val dimens = ZugTheme.dimens
    Column(
        modifier = Modifier.fillMaxSize().padding(dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.space16),
    ) {
        ZugCard(modifier = Modifier.fillMaxWidth(), outlined = true) {
            Text(text = stringResource(R.string.lesson_not_found), style = ZugTheme.typography.title, color = ZugTheme.colors.text)
            Text(
                text = stringResource(R.string.lesson_not_found_detail),
                style = ZugTheme.typography.body,
                color = ZugTheme.colors.muted,
                modifier = Modifier.padding(top = dimens.space4),
            )
        }
        ZugButton(text = stringResource(R.string.lesson_back_to_map), onClick = onBack, style = ZugButtonStyle.Secondary)
    }
}

private const val SHAKES = 2
private const val SHAKE_MS = 45
private const val TINT_FADE_MS = 400
private const val TINT_ALPHA = 0.3f
private const val OPTION_TINT = 0.14f
