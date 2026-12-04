package app.zug.chess.feature.play

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zug.chess.R
import app.zug.chess.core.chess.Piece
import app.zug.chess.core.chess.PieceType
import app.zug.chess.core.chess.Side
import app.zug.chess.feature.play.analysis.MoveStrip
import app.zug.chess.ui.board.BoardArrow
import app.zug.chess.ui.board.BoardInteraction
import app.zug.chess.ui.board.ChessBoard
import app.zug.chess.ui.board.pieceDrawable
import app.zug.chess.ui.components.ZugBottomSheet
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugButtonStyle
import app.zug.chess.ui.components.ZugChip
import app.zug.chess.ui.theme.ZugTheme

/** A game against the bot: board edge to edge, opponent row on top, user row below. */
@Composable
fun GameScreen(
    onBack: () -> Unit,
    onReview: (gameId: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val haptics by viewModel.haptics.collectAsStateWithLifecycle()
    val dimens = ZugTheme.dimens
    val material = ui.material
    val whiteLead = material.difference
    val bot = ui.botSide

    Column(modifier = modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        if (ui.engineUnavailable) {
            Text(
                text = stringResource(R.string.game_engine_unavailable),
                style = ZugTheme.typography.caption,
                color = ZugTheme.colors.inaccuracy,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ZugTheme.colors.surface)
                    .padding(horizontal = dimens.screenPadding, vertical = dimens.space4),
            )
        }
        PlayerRow(
            name = stringResource(R.string.game_bot_name, ui.botLevel.level),
            detail = stringResource(R.string.game_bot_rating, ui.botLevel.rating),
            captured = if (bot == Side.White) material.capturedByWhite else material.capturedByBlack,
            capturedSide = ui.playerSide,
            lead = if (bot == Side.White) whiteLead else -whiteLead,
            clockMs = if (bot == Side.White) ui.whiteMs else ui.blackMs,
            showClock = ui.timeControl.isTimed,
            clockActive = ui.activeClock == bot,
            thinking = ui.thinking,
        )
        ChessBoard(
            state = ui.board,
            onMove = viewModel::onMove,
            legalMoves = viewModel::legalMoves,
            modifier = Modifier.fillMaxWidth(),
            orientation = ui.playerSide,
            interaction = when {
                !ui.boardInputEnabled -> BoardInteraction.None
                ui.playerSide == Side.White -> BoardInteraction.White
                else -> BoardInteraction.Black
            },
            arrows = listOfNotNull(ui.hint?.let { BoardArrow(it.from, it.to) }),
            hapticsEnabled = haptics,
        )
        PlayerRow(
            name = ui.userName,
            detail = null,
            captured = if (ui.playerSide == Side.White) material.capturedByWhite else material.capturedByBlack,
            capturedSide = bot,
            lead = if (ui.playerSide == Side.White) whiteLead else -whiteLead,
            clockMs = if (ui.playerSide == Side.White) ui.whiteMs else ui.blackMs,
            showClock = ui.timeControl.isTimed,
            clockActive = ui.activeClock == ui.playerSide,
            thinking = false,
        )
        MoveStrip(ui.sanMoves, emptyText = stringResource(R.string.game_moves_empty))
        Spacer(Modifier.weight(1f))

        val pending = ui.pending
        if (pending != null && pending.confirmFirst) {
            Text(
                text = stringResource(R.string.game_pending_move, pending.san),
                style = ZugTheme.typography.mono,
                color = ZugTheme.colors.text,
                modifier = Modifier.padding(horizontal = dimens.screenPadding),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
                horizontalArrangement = Arrangement.spacedBy(dimens.space12),
            ) {
                ZugButton(
                    text = stringResource(R.string.game_cancel),
                    onClick = viewModel::cancelPending,
                    modifier = Modifier.weight(1f),
                    style = ZugButtonStyle.Ghost,
                )
                ZugButton(
                    text = stringResource(R.string.game_confirm),
                    onClick = viewModel::confirmPending,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
                horizontalArrangement = Arrangement.spacedBy(dimens.space12),
            ) {
                if (!ui.rated) {
                    ZugButton(
                        text = stringResource(R.string.game_takeback),
                        onClick = viewModel::takeback,
                        modifier = Modifier.weight(1f),
                        style = ZugButtonStyle.Ghost,
                        enabled = ui.canTakeback,
                    )
                    ZugButton(
                        text = stringResource(R.string.game_hint),
                        onClick = viewModel::requestHint,
                        modifier = Modifier.weight(1f),
                        style = ZugButtonStyle.Ghost,
                        enabled = ui.canHint,
                    )
                }
                ZugButton(
                    text = stringResource(R.string.game_resign),
                    onClick = viewModel::askResign,
                    modifier = Modifier.weight(1f),
                    style = ZugButtonStyle.Danger,
                    enabled = ui.over == null,
                )
            }
        }
        if (ui.over != null && !ui.showResult) {
            // Result sheet dismissed: keep the exits one tap away.
            ZugButton(
                text = stringResource(R.string.play_new_game),
                onClick = onBack,
                modifier = Modifier.padding(horizontal = dimens.screenPadding),
                style = ZugButtonStyle.Secondary,
            )
        }
    }

    val hanging = ui.pending?.takeIf { !it.confirmFirst }
    if (hanging?.hanging != null) {
        TrainingWheelsSheet(pending = hanging, onRethink = viewModel::cancelPending, onPlayIt = viewModel::confirmPending)
    }
    if (ui.confirmResign) {
        ResignSheet(onResign = viewModel::resign, onKeepPlaying = viewModel::dismissResign)
    }
    val over = ui.over
    if (over != null && ui.showResult) {
        ResultSheet(
            over = over,
            playerSide = ui.playerSide,
            savedGameId = ui.savedGameId,
            onReview = onReview,
            onRematch = viewModel::rematch,
            onNewGame = onBack,
            onDismiss = viewModel::dismissResult,
        )
    }
}

@Composable
private fun PlayerRow(
    name: String,
    detail: String?,
    captured: List<PieceType>,
    capturedSide: Side,
    lead: Int,
    clockMs: Long,
    showClock: Boolean,
    clockActive: Boolean,
    thinking: Boolean,
) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimens.space12),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.space8)) {
                Text(text = name, style = ZugTheme.typography.label, color = colors.text)
                if (detail != null) {
                    Text(text = detail, style = ZugTheme.typography.monoCaption, color = colors.muted)
                }
                if (thinking) {
                    Text(text = stringResource(R.string.game_thinking), style = ZugTheme.typography.caption, color = colors.muted)
                }
            }
            // Fixed height so the board does not jump when the first capture happens.
            Row(
                modifier = Modifier.height(dimens.space20),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CapturedPieces(captured, capturedSide)
                if (lead > 0) {
                    Text(
                        text = stringResource(R.string.game_material_ahead, lead),
                        style = ZugTheme.typography.monoCaption,
                        color = colors.muted,
                        modifier = Modifier.padding(start = dimens.space8),
                    )
                }
            }
        }
        if (showClock) ClockBadge(clockMs, clockActive)
    }
}

/**
 * Captured pieces, grouped by type (queens first), drawn small and slightly overlapped on a pill in the
 * board's light-square colour: black pieces vanish on the dark screen background, white ones read on it.
 */
@Composable
private fun CapturedPieces(captured: List<PieceType>, side: Side) {
    if (captured.isEmpty()) return
    val size = ZugTheme.dimens.space16
    val overlap = -ZugTheme.dimens.space4 - ZugTheme.dimens.space4 / 2
    val grouped = captured.groupBy { it }.toList().sortedByDescending { it.first.points }
    Row(
        modifier = Modifier
            .background(ZugTheme.colors.boardLight, ZugTheme.shapes.chip)
            .padding(horizontal = ZugTheme.dimens.space8, vertical = ZugTheme.dimens.space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space4),
    ) {
        for ((type, list) in grouped) {
            Row(horizontalArrangement = Arrangement.spacedBy(overlap)) {
                repeat(list.size) {
                    Image(
                        painter = painterResource(pieceDrawable(Piece(type, side))),
                        contentDescription = null,
                        modifier = Modifier.size(size),
                    )
                }
            }
        }
    }
}

@Composable
private fun ClockBadge(ms: Long, active: Boolean) {
    val colors = ZugTheme.colors
    Surface(
        shape = ZugTheme.shapes.button,
        color = colors.surface,
        border = BorderStroke(
            width = if (active) ZugTheme.dimens.hairline * 2 else ZugTheme.dimens.hairline,
            color = if (active) colors.accent else colors.hairline,
        ),
    ) {
        Text(
            text = formatClock(ms),
            style = ZugTheme.typography.monoLarge,
            color = if (active) colors.text else colors.muted,
            modifier = Modifier.padding(horizontal = ZugTheme.dimens.space12, vertical = ZugTheme.dimens.space4),
        )
    }
}

@Composable
private fun pieceName(type: PieceType): String = stringResource(
    when (type) {
        PieceType.King -> R.string.piece_king
        PieceType.Queen -> R.string.piece_queen
        PieceType.Rook -> R.string.piece_rook
        PieceType.Bishop -> R.string.piece_bishop
        PieceType.Knight -> R.string.piece_knight
        PieceType.Pawn -> R.string.piece_pawn
    },
)

@Composable
private fun TrainingWheelsSheet(pending: PendingMove, onRethink: () -> Unit, onPlayIt: () -> Unit) {
    val hanging = pending.hanging ?: return
    val text = stringResource(
        if (hanging.defended) R.string.game_hanging_attacked else R.string.game_hanging_undefended,
        pieceName(hanging.piece.type),
        hanging.square.name,
        pending.san,
    )
    ZugBottomSheet(onDismiss = onRethink) {
        ZugChip(
            text = stringResource(R.string.game_training_wheels),
            modifier = Modifier.padding(bottom = ZugTheme.dimens.space8),
        )
        Text(text = text, style = ZugTheme.typography.bodyLarge, color = ZugTheme.colors.text)
        Spacer(Modifier.height(ZugTheme.dimens.space24))
        Row(horizontalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space12)) {
            ZugButton(text = stringResource(R.string.game_rethink), onClick = onRethink, modifier = Modifier.weight(1.3f))
            ZugButton(
                text = stringResource(R.string.game_play_it),
                onClick = onPlayIt,
                modifier = Modifier.weight(1f),
                style = ZugButtonStyle.Ghost,
            )
        }
    }
}

@Composable
private fun ResignSheet(onResign: () -> Unit, onKeepPlaying: () -> Unit) {
    ZugBottomSheet(onDismiss = onKeepPlaying) {
        Text(stringResource(R.string.game_resign_title), style = ZugTheme.typography.title, color = ZugTheme.colors.text)
        Text(stringResource(R.string.game_resign_detail), style = ZugTheme.typography.body, color = ZugTheme.colors.muted)
        Spacer(Modifier.height(ZugTheme.dimens.space24))
        Row(horizontalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space12)) {
            ZugButton(
                text = stringResource(R.string.game_keep_playing),
                onClick = onKeepPlaying,
                modifier = Modifier.weight(1f),
                style = ZugButtonStyle.Ghost,
            )
            ZugButton(
                text = stringResource(R.string.game_resign),
                onClick = onResign,
                modifier = Modifier.weight(1f),
                style = ZugButtonStyle.Danger,
            )
        }
    }
}

@Composable
private fun ResultSheet(
    over: GameOver,
    playerSide: Side,
    savedGameId: Long?,
    onReview: (Long) -> Unit,
    onRematch: () -> Unit,
    onNewGame: () -> Unit,
    onDismiss: () -> Unit,
) {
    val headline = stringResource(
        when (over.winner) {
            null -> R.string.result_draw
            playerSide -> R.string.game_result_you_win
            else -> R.string.game_result_you_lose
        },
    )
    val detail = stringResource(
        when (over.reason) {
            EndReason.Checkmate -> R.string.game_result_by_checkmate
            EndReason.Resignation -> R.string.game_result_by_resignation
            EndReason.Timeout -> R.string.game_result_on_time
            EndReason.Stalemate -> R.string.result_stalemate_detail
            EndReason.Repetition -> R.string.result_repetition
            EndReason.FiftyMoves -> R.string.result_fifty_moves
            EndReason.InsufficientMaterial -> R.string.result_insufficient
        },
    )
    ZugBottomSheet(onDismiss = onDismiss) {
        Text(headline, style = ZugTheme.typography.headline, color = ZugTheme.colors.text)
        Spacer(Modifier.height(ZugTheme.dimens.space4))
        Text(detail, style = ZugTheme.typography.bodyLarge, color = ZugTheme.colors.muted)
        Spacer(Modifier.height(ZugTheme.dimens.space24))
        ZugButton(
            text = stringResource(R.string.game_review),
            onClick = { savedGameId?.let(onReview) },
            loading = savedGameId == null,
        )
        Spacer(Modifier.height(ZugTheme.dimens.space8))
        Row(horizontalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space12)) {
            ZugButton(
                text = stringResource(R.string.game_rematch),
                onClick = onRematch,
                modifier = Modifier.weight(1f),
                style = ZugButtonStyle.Secondary,
            )
            ZugButton(
                text = stringResource(R.string.play_new_game),
                onClick = onNewGame,
                modifier = Modifier.weight(1f),
                style = ZugButtonStyle.Ghost,
            )
        }
    }
}
