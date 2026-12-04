package app.zug.chess.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zug.chess.R
import app.zug.chess.core.analysis.MoveClass
import app.zug.chess.core.chess.Move
import app.zug.chess.ui.board.BoardArrow
import app.zug.chess.ui.board.BoardInteraction
import app.zug.chess.ui.board.ChessBoard
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugButtonStyle
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.components.ZugProgressBar
import app.zug.chess.ui.theme.ZugColors
import app.zug.chess.ui.theme.ZugTheme

private val KeyMomentCardWidth = 280.dp
private val BadgeCorner = 6.dp
private val SwipeThreshold = 48.dp

/** Post-game review. Route `review/{gameId}`; [onRetryFromPosition] receives the FEN before the chosen move. */
@Composable
fun ReviewScreen(
    gameId: Long,
    onBack: () -> Unit,
    onRetryFromPosition: (fen: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReviewViewModel = hiltViewModel(),
) {
    LaunchedEffect(gameId) { viewModel.load(gameId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ReviewContent(
        state = state,
        onBack = onBack,
        onGoTo = viewModel::goTo,
        onFirst = viewModel::first,
        onPrevious = viewModel::previous,
        onNext = viewModel::next,
        onLast = viewModel::last,
        onWhy = viewModel::explain,
        onRetry = onRetryFromPosition,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewContent(
    state: ReviewUiState,
    onBack: () -> Unit,
    onGoTo: (Int) -> Unit,
    onFirst: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onLast: () -> Unit,
    onWhy: (Int) -> Unit,
    onRetry: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ZugTheme.colors
    val dimens = ZugTheme.dimens
    Box(modifier.fillMaxSize().background(colors.background).statusBarsPadding()) {
        if (state.notFound) {
            Column(Modifier.fillMaxSize().padding(dimens.screenPadding)) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                Text(stringResource(R.string.review_not_found), style = ZugTheme.typography.body, color = colors.muted)
            }
            return@Box
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = dimens.screenPadding, vertical = dimens.space8),
            verticalArrangement = Arrangement.spacedBy(dimens.space12),
        ) {
            item { Header(state, onBack) }
            item { AnalysisBanner(state) }
            if (state.hasEvals) {
                item {
                    ZugCard {
                        EvalGraph(state.moves, state.currentPly, onGoTo)
                    }
                }
            }
            item { ReviewBoard(state, onPrevious, onNext) }
            item { Controls(state, onFirst, onPrevious, onNext, onLast) }
            if (state.keyMoments.isNotEmpty()) {
                item {
                    Text(stringResource(R.string.review_key_moments), style = ZugTheme.typography.label, color = colors.muted)
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.space12)) {
                        items(state.keyMoments, key = { it.move.ply }) { moment ->
                            KeyMomentCard(
                                moment = moment,
                                explanation = state.explanations[moment.move.ply],
                                explaining = moment.move.ply in state.explaining,
                                onJump = { onGoTo(moment.move.ply) },
                                onWhy = { onWhy(moment.move.ply) },
                                onRetry = { onRetry(moment.move.fenBefore) },
                            )
                        }
                    }
                }
            }
            if (state.moves.isNotEmpty()) {
                item {
                    Text(stringResource(R.string.review_moves), style = ZugTheme.typography.label, color = colors.muted)
                }
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(dimens.space4),
                        verticalArrangement = Arrangement.spacedBy(dimens.space4),
                    ) {
                        state.moves.forEach { move ->
                            if (move.ply % 2 == 1) {
                                Text(
                                    "${move.moveNumber}.",
                                    style = ZugTheme.typography.monoCaption,
                                    color = colors.muted,
                                    modifier = Modifier.padding(start = dimens.space4, top = dimens.space8),
                                )
                            }
                            MoveCell(move, selected = move.ply == state.currentPly, onClick = { onGoTo(move.ply) })
                        }
                    }
                }
            }
            item { Box(Modifier.padding(bottom = dimens.space24)) }
        }
    }
}

@Composable
private fun Header(state: ReviewUiState, onBack: () -> Unit) {
    val colors = ZugTheme.colors
    Column {
        TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) {
            Text("‹ " + stringResource(R.string.back), style = ZugTheme.typography.label, color = colors.muted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                if (!state.loading) {
                    Text(
                        stringResource(R.string.review_subtitle, state.opponent, state.resultText, (state.plyCount + 1) / 2),
                        style = ZugTheme.typography.caption,
                        color = colors.muted,
                    )
                }
                Text(stringResource(R.string.review_title), style = ZugTheme.typography.title, color = colors.text)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space8)) {
                state.userAccuracy?.let { MonoChip(stringResource(R.string.review_accuracy_you, it)) }
                state.botAccuracy?.let { MonoChip(stringResource(R.string.review_accuracy_bot, it)) }
            }
        }
    }
}

@Composable
private fun MonoChip(text: String) {
    Surface(shape = ZugTheme.shapes.chip, color = ZugTheme.colors.surface2, contentColor = ZugTheme.colors.text) {
        Text(
            text,
            style = ZugTheme.typography.monoCaption,
            modifier = Modifier.padding(horizontal = ZugTheme.dimens.space12, vertical = ZugTheme.dimens.space4),
        )
    }
}

@Composable
private fun AnalysisBanner(state: ReviewUiState) {
    val colors = ZugTheme.colors
    when (val a = state.analysis) {
        is AnalysisStatus.Running -> Column(verticalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space4)) {
            ZugProgressBar(if (a.total == 0) 0f else a.done.toFloat() / a.total)
            Text(
                stringResource(R.string.review_analysing, a.done.coerceAtLeast(1), a.total),
                style = ZugTheme.typography.monoCaption,
                color = colors.muted,
            )
        }
        AnalysisStatus.EngineUnavailable ->
            Text(stringResource(R.string.review_engine_unavailable), style = ZugTheme.typography.body, color = colors.muted)
        is AnalysisStatus.Failed ->
            Text(stringResource(R.string.review_analysis_failed, a.message), style = ZugTheme.typography.body, color = colors.muted)
        else -> Unit
    }
}

@Composable
private fun ReviewBoard(state: ReviewUiState, onPrevious: () -> Unit, onNext: () -> Unit) {
    val colors = ZugTheme.colors
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    val threshold = with(LocalDensity.current) { SwipeThreshold.toPx() }
    val move = state.currentMove
    val arrows = buildList {
        if (move != null && move.isMistakeOrWorse) {
            move.bestUci?.let(Move::fromUci)?.let { add(BoardArrow(it.from, it.to)) }
            Move.fromUci(move.uci)?.let { add(BoardArrow(it.from, it.to, colors.blunder.copy(alpha = PlayedArrowAlpha))) }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .pointerInput(threshold) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total <= -threshold) next() else if (total >= threshold) previous()
                    },
                    onHorizontalDrag = { _, delta -> total += delta },
                )
            },
    ) {
        ChessBoard(
            state = state.currentBoard,
            onMove = {},
            legalMoves = { emptyList() },
            orientation = state.userSide,
            interaction = BoardInteraction.None,
            arrows = arrows,
            hapticsEnabled = false,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Controls(state: ReviewUiState, onFirst: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit, onLast: () -> Unit) {
    val atStart = state.currentPly <= 0
    val atEnd = state.currentPly >= state.plyCount
    Row(horizontalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space8)) {
        ControlButton("⏮", stringResource(R.string.review_first), onFirst, !atStart, Modifier.weight(1f))
        ControlButton("◀", stringResource(R.string.review_previous), onPrevious, !atStart, Modifier.weight(1f))
        ControlButton("▶", stringResource(R.string.review_next), onNext, !atEnd, Modifier.weight(1f))
        ControlButton("⏭", stringResource(R.string.review_last), onLast, !atEnd, Modifier.weight(1f))
    }
}

@Composable
private fun ControlButton(glyph: String, description: String, onClick: () -> Unit, enabled: Boolean, modifier: Modifier) {
    ZugButton(
        text = glyph,
        onClick = onClick,
        enabled = enabled,
        style = ZugButtonStyle.Secondary,
        modifier = modifier.semantics { contentDescription = description },
    )
}

@Composable
private fun MoveCell(move: ReviewMove, selected: Boolean, onClick: () -> Unit) {
    val colors = ZugTheme.colors
    Surface(
        onClick = onClick,
        shape = ZugTheme.shapes.button,
        color = if (selected) colors.surface2 else Color.Transparent,
        contentColor = colors.text,
    ) {
        Row(
            Modifier.padding(horizontal = ZugTheme.dimens.space8, vertical = ZugTheme.dimens.space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(move.san, style = ZugTheme.typography.mono, color = if (selected) colors.accent else colors.text)
            move.classification?.let { ClassBadge(it) }
        }
    }
}

@Composable
private fun ClassBadge(cls: MoveClass) {
    val colors = ZugTheme.colors
    val (symbol, color) = badge(cls, colors) ?: return
    Text(
        symbol,
        style = ZugTheme.typography.monoCaption,
        color = color,
        modifier = Modifier.padding(start = ZugTheme.dimens.space4),
    )
}

private fun badge(cls: MoveClass, colors: ZugColors): Pair<String, Color>? = when (cls) {
    MoveClass.Blunder -> "??" to colors.blunder
    MoveClass.Mistake -> "?" to colors.mistake
    MoveClass.Inaccuracy -> "?!" to colors.inaccuracy
    else -> null
}

@Composable
private fun KeyMomentCard(
    moment: KeyMoment,
    explanation: String?,
    explaining: Boolean,
    onJump: () -> Unit,
    onWhy: () -> Unit,
    onRetry: () -> Unit,
) {
    val colors = ZugTheme.colors
    val dimens = ZugTheme.dimens
    val move = moment.move
    val cls = move.classification ?: MoveClass.Mistake
    val accent = if (cls == MoveClass.Blunder) colors.blunder else colors.mistake
    val className = stringResource(if (cls == MoveClass.Blunder) R.string.review_class_blunder else R.string.review_class_mistake)
    val best = move.bestSan?.let { stringResource(R.string.review_moments_best, it) }
    val title = stringResource(R.string.review_moments_title, move.moveNumber, className, move.san) +
        (best?.let { " — $it" }.orEmpty())
    ZugCard(modifier = Modifier.width(KeyMomentCardWidth), onClick = onJump, outlined = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            badge(cls, colors)?.let { (symbol, _) ->
                Surface(shape = RoundedCornerShape(BadgeCorner), color = accent) {
                    Text(
                        symbol,
                        style = ZugTheme.typography.monoCaption,
                        color = colors.onAccent,
                        modifier = Modifier.padding(horizontal = dimens.space8),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Text(title, style = ZugTheme.typography.label, color = colors.text, modifier = Modifier.padding(vertical = dimens.space8))
        if (explanation != null) {
            Text(explanation, style = ZugTheme.typography.body, color = colors.muted, modifier = Modifier.padding(bottom = dimens.space8))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.space8)) {
            ZugButton(
                text = stringResource(if (explaining) R.string.review_explaining else R.string.review_why),
                onClick = onWhy,
                enabled = !explaining && explanation == null,
                style = ZugButtonStyle.Secondary,
                modifier = Modifier.weight(1f),
            )
            ZugButton(
                text = stringResource(R.string.review_retry_from_here),
                onClick = onRetry,
                style = ZugButtonStyle.Ghost,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private const val PlayedArrowAlpha = 0.75f
