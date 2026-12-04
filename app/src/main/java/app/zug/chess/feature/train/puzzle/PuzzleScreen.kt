package app.zug.chess.feature.train.puzzle

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.zug.chess.core.data.puzzles.PuzzleOutcome
import app.zug.chess.ui.board.BoardArrow
import app.zug.chess.ui.board.BoardInteraction
import app.zug.chess.ui.board.ChessBoard
import app.zug.chess.ui.components.ZugBottomSheet
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugButtonStyle
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.components.ZugChip
import app.zug.chess.ui.theme.ZugTheme
import kotlin.math.roundToInt

/** The puzzle screen for every [PuzzleMode]. Board on top, feedback under it, actions or the result bar at the bottom. */
@Composable
fun PuzzleScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Called when a session limit is reached or the user taps Done on an end state; defaults to [onBack]. */
    onDone: () -> Unit = onBack,
    viewModel: PuzzleViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val haptics by viewModel.haptics.collectAsStateWithLifecycle()
    val dimens = ZugTheme.dimens

    Column(modifier = modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Header(ui, onBack)
        when (ui.phase) {
            PuzzlePhase.Loading -> Spacer(Modifier.weight(1f))
            PuzzlePhase.LimitReached -> {
                LaunchedEffect(Unit) { onDone() }
                Spacer(Modifier.weight(1f))
            }
            PuzzlePhase.Unavailable -> EmptyState(
                title = stringResource(R.string.train_pack_missing),
                detail = stringResource(R.string.train_pack_missing_detail),
                onDone = onDone,
            )
            PuzzlePhase.Empty -> if (ui.mode == PuzzleMode.Review) {
                EmptyState(
                    title = stringResource(R.string.train_review_nothing),
                    detail = stringResource(R.string.train_review_nothing_detail),
                    onDone = onDone,
                )
            } else {
                EmptyState(
                    title = stringResource(R.string.puzzle_empty_title),
                    detail = stringResource(R.string.puzzle_empty_detail),
                    onDone = onDone,
                )
            }
            PuzzlePhase.ReviewDone -> EmptyState(
                title = stringResource(R.string.puzzle_review_done_title),
                detail = stringResource(R.string.puzzle_review_done_detail),
                onDone = onDone,
            )
            PuzzlePhase.SprintOver -> SprintSummary(ui, onAgain = viewModel::restartSprint, onDone = onBack)
            else -> {
                PuzzleBoard(ui, haptics, viewModel)
                Notice(ui.notice)
                Chips(ui)
                Spacer(Modifier.weight(1f))
                if (ui.phase == PuzzlePhase.Finished) {
                    ResultBar(ui, onNext = viewModel::next)
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
                        horizontalArrangement = Arrangement.spacedBy(dimens.space12),
                    ) {
                        if (ui.mode != PuzzleMode.Sprint) {
                            ZugButton(
                                text = stringResource(R.string.puzzle_hint),
                                onClick = viewModel::hint,
                                modifier = Modifier.weight(1f),
                                style = ZugButtonStyle.Ghost,
                                enabled = ui.canAct,
                            )
                            ZugButton(
                                text = stringResource(R.string.puzzle_solution),
                                onClick = viewModel::showSolution,
                                modifier = Modifier.weight(1f),
                                style = ZugButtonStyle.Ghost,
                                enabled = ui.canAct,
                            )
                        }
                        ZugButton(
                            text = stringResource(R.string.puzzle_skip),
                            onClick = viewModel::skip,
                            modifier = Modifier.weight(1f),
                            style = ZugButtonStyle.Ghost,
                            enabled = ui.canAct,
                        )
                    }
                }
            }
        }
    }

    ui.quiz?.let { quiz -> ThinkFirstSheet(quiz, onAnswer = viewModel::answerQuiz, onDismiss = viewModel::skipQuiz) }
}

@Composable
private fun Header(ui: PuzzleUiState, onBack: () -> Unit) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val sprint = ui.sprint
        if (ui.mode == PuzzleMode.Sprint && sprint != null) {
            Column {
                Text(
                    text = clockText(sprint.remainingMs),
                    style = ZugTheme.typography.monoDisplay,
                    color = if (sprint.remainingMs <= LOW_TIME_MS) colors.blunder else colors.text,
                )
                Text(
                    text = stringResource(R.string.puzzle_sprint_solved, sprint.solved) + "  " + "✗".repeat(sprint.fails),
                    style = ZugTheme.typography.monoCaption,
                    color = colors.muted,
                )
            }
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.puzzle_find_best),
                    style = ZugTheme.typography.title,
                    color = colors.text,
                )
                val side = stringResource(
                    if (ui.userSide == Side.White) R.string.puzzle_white_to_move else R.string.puzzle_black_to_move,
                )
                val progress = if (ui.mode == PuzzleMode.Review && ui.reviewTotal > 0) {
                    "  ·  " + stringResource(R.string.puzzle_review_progress, ui.reviewPosition, ui.reviewTotal)
                } else if (ui.limit > 0) {
                    "  ·  " + stringResource(R.string.puzzle_review_progress, ui.position.coerceAtMost(ui.limit), ui.limit)
                } else {
                    ""
                }
                Text(text = side + progress, style = ZugTheme.typography.caption, color = colors.muted)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.space8)) {
            if (ui.mode != PuzzleMode.Sprint && ui.mode != PuzzleMode.Review) {
                Text(text = ui.userRating.toString(), style = ZugTheme.typography.mono, color = colors.text)
            }
            ZugChip(text = stringResource(R.string.puzzle_close), outlined = true, onClick = onBack)
        }
    }
}

@Composable
private fun PuzzleBoard(ui: PuzzleUiState, haptics: Boolean, viewModel: PuzzleViewModel) {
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

    val interaction = when {
        !ui.boardInteractive -> BoardInteraction.None
        ui.userSide == Side.White -> BoardInteraction.White
        else -> BoardInteraction.Black
    }
    Box(modifier = Modifier.fillMaxWidth().offset { IntOffset((shake.value * amplitudePx).roundToInt(), 0) }) {
        ChessBoard(
            state = ui.board,
            onMove = viewModel::onMove,
            legalMoves = viewModel::legalMoves,
            modifier = Modifier.fillMaxWidth(),
            orientation = ui.orientation,
            interaction = interaction,
            highlights = listOfNotNull(ui.hintSquare),
            arrows = listOfNotNull(ui.hintArrow?.let { BoardArrow(it.from, it.to) }),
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
private fun Notice(notice: PuzzleNotice?) {
    val colors = ZugTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(ZugTheme.dimens.space32 + ZugTheme.dimens.space8)
            .padding(horizontal = ZugTheme.dimens.screenPadding),
        contentAlignment = Alignment.CenterStart,
    ) {
        when (notice) {
            PuzzleNotice.Correct -> Text(
                text = stringResource(R.string.puzzle_flash_correct),
                style = ZugTheme.typography.title,
                color = colors.good,
            )
            PuzzleNotice.TryAgain -> Text(
                text = stringResource(R.string.puzzle_try_again),
                style = ZugTheme.typography.label,
                color = colors.mistake,
            )
            PuzzleNotice.GoodEye -> Text(
                text = stringResource(R.string.puzzle_good_eye),
                style = ZugTheme.typography.label,
                color = colors.good,
            )
            null -> Unit
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(ui: PuzzleUiState) {
    val dimens = ZugTheme.dimens
    val fromGame = ui.isPersonal && ui.phase != PuzzlePhase.Loading
    if (ui.themes.isEmpty() && !fromGame) return
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding),
        horizontalArrangement = Arrangement.spacedBy(dimens.space8),
        verticalArrangement = Arrangement.spacedBy(dimens.space8),
    ) {
        if (fromGame) {
            ZugChip(
                text = ui.fromGameBotLevel?.let { stringResource(R.string.puzzle_from_game, it) }
                    ?: stringResource(R.string.puzzle_from_game_unknown),
                outlined = true,
            )
        }
        ui.themes.forEach { ZugChip(text = it) }
    }
}

@Composable
private fun ResultBar(ui: PuzzleUiState, onNext: () -> Unit) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    val result = ui.result
    ZugCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
        raised = true,
    ) {
        if (result != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (label, color) = when (result.outcome) {
                    PuzzleOutcome.SolvedClean -> R.string.puzzle_correct to colors.good
                    PuzzleOutcome.SolvedWithHelp -> R.string.puzzle_solved_help to colors.inaccuracy
                    PuzzleOutcome.Failed -> R.string.puzzle_failed to colors.blunder
                }
                Text(
                    text = stringResource(label),
                    style = ZugTheme.typography.title,
                    color = color,
                    modifier = Modifier.weight(1f),
                )
                val delta = result.delta
                if (delta != null) {
                    Text(
                        text = if (delta >= 0) stringResource(R.string.puzzle_delta_plus, delta)
                        else stringResource(R.string.puzzle_delta_minus, -delta),
                        style = ZugTheme.typography.monoLarge,
                        color = if (delta >= 0) colors.good else colors.blunder,
                    )
                }
            }
            if (result.ratingBefore != null && result.ratingAfter != null) {
                Text(
                    text = stringResource(R.string.puzzle_rating_change, result.ratingBefore, result.ratingAfter),
                    style = ZugTheme.typography.monoCaption,
                    color = colors.muted,
                    modifier = Modifier.padding(top = dimens.space4),
                )
            }
        }
        ZugButton(
            text = stringResource(R.string.puzzle_next),
            onClick = onNext,
            modifier = Modifier.padding(top = dimens.space12),
        )
    }
}

@Composable
private fun EmptyState(title: String, detail: String, onDone: () -> Unit) {
    val dimens = ZugTheme.dimens
    Column(
        modifier = Modifier.fillMaxSize().padding(dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.space16),
    ) {
        ZugCard(modifier = Modifier.fillMaxWidth(), outlined = true) {
            Text(text = title, style = ZugTheme.typography.title, color = ZugTheme.colors.text)
            Text(
                text = detail,
                style = ZugTheme.typography.body,
                color = ZugTheme.colors.muted,
                modifier = Modifier.padding(top = dimens.space4),
            )
        }
        ZugButton(text = stringResource(R.string.puzzle_done), onClick = onDone, style = ZugButtonStyle.Secondary)
    }
}

@Composable
private fun SprintSummary(ui: PuzzleUiState, onAgain: () -> Unit, onDone: () -> Unit) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    val sprint = ui.sprint ?: return
    Column(
        modifier = Modifier.fillMaxSize().padding(dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.space16),
    ) {
        ZugCard(modifier = Modifier.fillMaxWidth(), raised = true) {
            Text(
                text = stringResource(if (sprint.fails >= 3) R.string.puzzle_sprint_over_fails else R.string.puzzle_sprint_over),
                style = ZugTheme.typography.title,
                color = colors.muted,
            )
            Text(
                text = sprint.solved.toString(),
                style = ZugTheme.typography.monoDisplay,
                color = colors.text,
                modifier = Modifier.padding(top = dimens.space8),
            )
            Text(text = stringResource(R.string.puzzle_sprint_summary_solved), style = ZugTheme.typography.caption, color = colors.muted)
            SummaryRow(stringResource(R.string.puzzle_sprint_summary_highest), sprint.highestSolved.takeIf { it > 0 }?.toString() ?: "–")
            SummaryRow(stringResource(R.string.puzzle_sprint_summary_best), sprint.best.toString())
            if (sprint.newBest) {
                Text(
                    text = stringResource(R.string.puzzle_sprint_new_best),
                    style = ZugTheme.typography.label,
                    color = colors.good,
                    modifier = Modifier.padding(top = dimens.space8),
                )
            }
        }
        ZugButton(text = stringResource(R.string.puzzle_sprint_again), onClick = onAgain)
        ZugButton(text = stringResource(R.string.puzzle_done), onClick = onDone, style = ZugButtonStyle.Ghost)
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = ZugTheme.dimens.space12),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = ZugTheme.typography.body, color = ZugTheme.colors.muted)
        Text(text = value, style = ZugTheme.typography.mono, color = ZugTheme.colors.text)
    }
}

@Composable
private fun ThinkFirstSheet(quiz: QuizUi, onAnswer: (Int) -> Unit, onDismiss: () -> Unit) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    val q = quiz.question
    ZugBottomSheet(onDismiss = onDismiss) {
        ZugChip(text = stringResource(R.string.puzzle_think_first))
        val opponent = stringResource(if (q.opponent == Side.White) R.string.puzzle_opponent_white else R.string.puzzle_opponent_black)
        Text(
            text = stringResource(R.string.puzzle_quiz_title, opponent),
            style = ZugTheme.typography.title,
            color = colors.text,
            modifier = Modifier.padding(vertical = dimens.space12),
        )
        Column(verticalArrangement = Arrangement.spacedBy(dimens.space8)) {
            q.options.forEachIndexed { i, text ->
                val answered = quiz.selected != null
                val border: Color = when {
                    answered && i == q.correctIndex -> colors.good
                    answered && i == quiz.selected -> colors.blunder
                    else -> colors.hairline
                }
                Surface(
                    onClick = { onAnswer(i) },
                    enabled = !answered,
                    shape = ZugTheme.shapes.button,
                    color = colors.surface2,
                    contentColor = colors.text,
                    border = BorderStroke(dimens.hairline, border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(dimens.space12),
                        horizontalArrangement = Arrangement.spacedBy(dimens.space12),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = ('A' + i).toString(), style = ZugTheme.typography.mono, color = colors.muted)
                        Text(text = text, style = ZugTheme.typography.body, color = colors.text)
                    }
                }
            }
        }
        if (quiz.selected != null && quiz.selected != q.correctIndex) {
            Text(
                text = stringResource(R.string.puzzle_quiz_answer, q.correctAnswer),
                style = ZugTheme.typography.caption,
                color = colors.muted,
                modifier = Modifier.padding(top = dimens.space12),
            )
        }
    }
}

private fun clockText(ms: Long): String {
    val total = ((ms + 999) / 1000).toInt()
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}

private const val SHAKES = 2
private const val SHAKE_MS = 45
private const val TINT_FADE_MS = 400
private const val TINT_ALPHA = 0.3f
private const val LOW_TIME_MS = 10_000L
