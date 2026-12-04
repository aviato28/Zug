package app.zug.chess.feature.play.history

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zug.chess.R
import app.zug.chess.core.data.games.Outcome
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.components.ZugChip
import app.zug.chess.ui.theme.ZugTheme
import android.content.Intent

/** Past games, newest first. Tap opens a game; long-press offers Share PGN and Delete. */
@Composable
fun GameHistoryScreen(
    onOpenGame: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GameHistoryViewModel = hiltViewModel(),
) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val backDescription = stringResource(R.string.back)

    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = ZugTheme.dimens.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onBack,
                modifier = Modifier.semantics { contentDescription = backDescription },
            ) {
                Text(text = backDescription, style = ZugTheme.typography.label, color = ZugTheme.colors.text)
            }
            Text(
                text = stringResource(R.string.history_title),
                style = ZugTheme.typography.headline,
                color = ZugTheme.colors.text,
            )
        }

        if (rows.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(horizontal = ZugTheme.dimens.screenPadding), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.history_empty),
                    style = ZugTheme.typography.body,
                    color = ZugTheme.colors.muted,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = ZugTheme.dimens.screenPadding, vertical = ZugTheme.dimens.space8),
                verticalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space8),
            ) {
                items(rows, key = { it.game.id }) { row ->
                    HistoryRow(
                        row = row,
                        onOpen = { onOpenGame(row.game.id) },
                        onShare = {
                            context.startActivity(Intent.createChooser(pgnShareIntent(row.game), null))
                        },
                        onDelete = { viewModel.deleteGame(row.game.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    row: GameRow,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val colors = ZugTheme.colors

    Box(modifier = Modifier.fillMaxWidth()) {
        ZugCard(
            modifier = Modifier.fillMaxWidth().combinedClickable(
                onClick = onOpen,
                onLongClick = { menuOpen = true },
            ),
            outlined = true,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val label = row.outcome.label()
                val tint = row.outcome.tint()
                Box(
                    modifier = Modifier
                        .size(ZugTheme.dimens.space12)
                        .background(tint, ZugTheme.shapes.progress),
                )
                Text(
                    text = label,
                    style = ZugTheme.typography.label,
                    color = tint,
                    modifier = Modifier.padding(horizontal = ZugTheme.dimens.space8),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.history_opponent, row.game.botLevel),
                        style = ZugTheme.typography.label,
                        color = colors.text,
                    )
                    Text(
                        text = stringResource(R.string.history_summary, row.dateText, row.moveCount),
                        style = ZugTheme.typography.caption,
                        color = colors.muted,
                    )
                }
                if (row.game.analysed) {
                    ZugChip(text = stringResource(R.string.history_analysed), selected = true)
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.history_share_pgn)) },
                onClick = {
                    menuOpen = false
                    onShare()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.history_delete), color = colors.blunder) },
                onClick = {
                    menuOpen = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun Outcome.label(): String = stringResource(
    when (this) {
        Outcome.Win -> R.string.history_win
        Outcome.Loss -> R.string.history_loss
        Outcome.Draw -> R.string.history_draw
        Outcome.Unfinished -> R.string.history_unfinished
    },
)

@Composable
private fun Outcome.tint(): Color {
    val colors = ZugTheme.colors
    return when (this) {
        Outcome.Win -> colors.good
        Outcome.Loss -> colors.blunder
        Outcome.Draw, Outcome.Unfinished -> colors.muted
    }
}
