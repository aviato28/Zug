package app.zug.chess.feature.play.analysis

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zug.chess.R
import app.zug.chess.core.chess.GameEnd
import app.zug.chess.core.chess.GameResult
import app.zug.chess.core.chess.Side
import app.zug.chess.ui.board.ChessBoard
import app.zug.chess.ui.components.ZugBottomSheet
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugButtonStyle
import app.zug.chess.ui.theme.ZugTheme

@Composable
fun AnalysisScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AnalysisViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val haptics by viewModel.haptics.collectAsStateWithLifecycle()

    BoxWithConstraints(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        val wide = maxWidth > maxHeight
        if (wide) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    PlayBoard(ui, viewModel, haptics)
                }
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Header(onBack)
                    Spacer(Modifier.weight(1f))
                    MoveStrip(ui.sanMoves)
                    Controls(ui, viewModel)
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Header(onBack)
                PlayBoard(ui, viewModel, haptics, Modifier.fillMaxWidth())
                Spacer(Modifier.height(ZugTheme.dimens.space12))
                MoveStrip(ui.sanMoves)
                Controls(ui, viewModel)
            }
        }
    }

    val result = ui.result
    if (ui.showResult && result != null) {
        ResultSheet(result = result, onNewGame = viewModel::newGame, onDismiss = viewModel::dismissResult)
    }
}

@Composable
private fun Header(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = ZugTheme.dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack) {
            Text(text = stringResource(R.string.back), style = ZugTheme.typography.label, color = ZugTheme.colors.text)
        }
        Text(text = stringResource(R.string.play_analysis_title), style = ZugTheme.typography.title, color = ZugTheme.colors.text)
    }
}

@Composable
private fun PlayBoard(ui: AnalysisUiState, viewModel: AnalysisViewModel, haptics: Boolean, modifier: Modifier = Modifier) {
    ChessBoard(
        state = ui.board,
        onMove = viewModel::onMove,
        legalMoves = viewModel::legalMoves,
        modifier = modifier,
        orientation = ui.orientation,
        hapticsEnabled = haptics,
    )
}

/** SAN moves in mono, numbered, scrolling to the latest ply. */
@Composable
internal fun MoveStrip(
    sanMoves: List<String>,
    modifier: Modifier = Modifier,
    emptyText: String = stringResource(R.string.play_no_moves),
) {
    val listState = rememberLazyListState()
    LaunchedEffect(sanMoves.size) {
        if (sanMoves.isNotEmpty()) listState.animateScrollToItem(sanMoves.lastIndex)
    }
    Box(modifier = modifier.fillMaxWidth().height(ZugTheme.dimens.chipHeight + ZugTheme.dimens.space16)) {
        if (sanMoves.isEmpty()) {
            Text(
                text = emptyText,
                style = ZugTheme.typography.caption,
                color = ZugTheme.colors.muted,
                modifier = Modifier.padding(horizontal = ZugTheme.dimens.screenPadding).align(Alignment.CenterStart),
            )
        } else {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = ZugTheme.dimens.screenPadding),
                horizontalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(sanMoves) { ply, san ->
                    val isLast = ply == sanMoves.lastIndex
                    Row(
                        modifier = Modifier
                            .clip(ZugTheme.shapes.button)
                            .background(if (isLast) ZugTheme.colors.surface2 else androidx.compose.ui.graphics.Color.Transparent)
                            .padding(horizontal = ZugTheme.dimens.space8, vertical = ZugTheme.dimens.space4),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space4),
                    ) {
                        if (ply % 2 == 0) {
                            Text("${ply / 2 + 1}.", style = ZugTheme.typography.mono, color = ZugTheme.colors.muted)
                        }
                        Text(san, style = ZugTheme.typography.mono, color = ZugTheme.colors.text)
                    }
                }
            }
        }
    }
}

@Composable
private fun Controls(ui: AnalysisUiState, viewModel: AnalysisViewModel) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZugTheme.dimens.screenPadding, vertical = ZugTheme.dimens.space8),
        horizontalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space12),
    ) {
        ZugButton(
            text = stringResource(R.string.play_undo),
            onClick = viewModel::undo,
            modifier = Modifier.weight(1f),
            style = ZugButtonStyle.Secondary,
            enabled = ui.canUndo,
        )
        ZugButton(
            text = stringResource(R.string.play_flip),
            onClick = viewModel::flip,
            modifier = Modifier.weight(1f),
            style = ZugButtonStyle.Secondary,
        )
        ZugButton(
            text = stringResource(R.string.play_new_game),
            onClick = viewModel::newGame,
            modifier = Modifier.weight(1f),
            style = ZugButtonStyle.Ghost,
        )
    }
}

@Composable
private fun ResultSheet(result: GameResult, onNewGame: () -> Unit, onDismiss: () -> Unit) {
    val headline = when (result.reason) {
        GameEnd.Checkmate -> stringResource(R.string.result_checkmate)
        GameEnd.Stalemate -> stringResource(R.string.result_stalemate)
        else -> stringResource(R.string.result_draw)
    }
    val detail = when (result.reason) {
        GameEnd.Checkmate ->
            stringResource(if (result.winner == Side.White) R.string.result_white_wins else R.string.result_black_wins)
        GameEnd.Stalemate -> stringResource(R.string.result_stalemate_detail)
        GameEnd.Repetition -> stringResource(R.string.result_repetition)
        GameEnd.FiftyMoves -> stringResource(R.string.result_fifty_moves)
        GameEnd.InsufficientMaterial -> stringResource(R.string.result_insufficient)
    }
    ZugBottomSheet(onDismiss = onDismiss) {
        Text(headline, style = ZugTheme.typography.headline, color = ZugTheme.colors.text)
        Spacer(Modifier.height(ZugTheme.dimens.space4))
        Text(detail, style = ZugTheme.typography.bodyLarge, color = ZugTheme.colors.muted)
        Spacer(Modifier.height(ZugTheme.dimens.space24))
        ZugButton(text = stringResource(R.string.play_new_game), onClick = onNewGame)
    }
}
