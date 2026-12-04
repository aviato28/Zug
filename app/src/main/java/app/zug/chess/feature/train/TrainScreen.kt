package app.zug.chess.feature.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zug.chess.R
import app.zug.chess.feature.train.puzzle.PuzzleMode
import app.zug.chess.ui.components.AvatarButton
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugButtonStyle
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.theme.ZugTheme

/** Train tab: review queue, rated puzzles, themes and the sprint. One lime action at a time. */
@Composable
fun TrainScreen(
    onOpenMe: () -> Unit,
    onOpenPuzzle: (PuzzleMode) -> Unit,
    onOpenThemes: () -> Unit,
    onOpenReviewQueue: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TrainViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    val nothingDue = ui.dueCount == 0

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(text = stringResource(R.string.tab_train), style = ZugTheme.typography.headline, color = colors.text)
                Text(
                    text = stringResource(R.string.train_puzzle_rating),
                    style = ZugTheme.typography.caption,
                    color = colors.muted,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.space12)) {
                Text(text = ui.puzzleRating.toString(), style = ZugTheme.typography.monoLarge, color = colors.text)
                AvatarButton(onClick = onOpenMe, initial = ui.userInitial)
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
            verticalArrangement = Arrangement.spacedBy(dimens.space12),
        ) {
            ReviewCard(
                dueCount = ui.dueCount,
                onStart = { onOpenPuzzle(PuzzleMode.Review) },
                onOpenQueue = onOpenReviewQueue,
            )
            if (ui.puzzlesAvailable) {
                ActionCard(
                    title = stringResource(R.string.train_puzzles_title),
                    detail = stringResource(R.string.train_puzzles_detail),
                    action = stringResource(R.string.train_play),
                    primary = nothingDue,
                    onClick = { onOpenPuzzle(PuzzleMode.Rated) },
                )
                ActionCard(
                    title = stringResource(R.string.train_themes_title),
                    detail = stringResource(R.string.train_themes_detail),
                    action = null,
                    primary = false,
                    onClick = onOpenThemes,
                )
                ActionCard(
                    title = stringResource(R.string.train_sprint_title),
                    detail = stringResource(R.string.train_sprint_detail),
                    action = null,
                    primary = false,
                    onClick = { onOpenPuzzle(PuzzleMode.Sprint) },
                    trailing = if (ui.sprintBest > 0) stringResource(R.string.train_sprint_best, ui.sprintBest) else null,
                )
            } else {
                ZugCard(modifier = Modifier.fillMaxWidth(), outlined = true) {
                    Text(
                        text = stringResource(R.string.train_pack_missing),
                        style = ZugTheme.typography.title,
                        color = colors.text,
                    )
                    Text(
                        text = stringResource(R.string.train_pack_missing_detail),
                        style = ZugTheme.typography.body,
                        color = colors.muted,
                        modifier = Modifier.padding(top = dimens.space4),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewCard(dueCount: Int, onStart: () -> Unit, onOpenQueue: () -> Unit) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    ZugCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenQueue, outlined = dueCount == 0) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.space12)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.train_review_title), style = ZugTheme.typography.title, color = colors.text)
                if (dueCount > 0) {
                    Text(
                        text = stringResource(R.string.train_review_due, dueCount),
                        style = ZugTheme.typography.mono,
                        color = colors.text,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.train_review_nothing),
                        style = ZugTheme.typography.body,
                        color = colors.muted,
                    )
                }
            }
            if (dueCount > 0) {
                ZugButton(
                    text = stringResource(R.string.train_start),
                    onClick = onStart,
                    modifier = Modifier.weight(0.6f),
                )
            }
        }
        if (dueCount == 0) {
            Text(
                text = stringResource(R.string.train_review_nothing_detail),
                style = ZugTheme.typography.caption,
                color = colors.muted,
                modifier = Modifier.padding(top = dimens.space8),
            )
        }
    }
}

@Composable
private fun ActionCard(
    title: String,
    detail: String,
    action: String?,
    primary: Boolean,
    onClick: () -> Unit,
    trailing: String? = null,
) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    ZugCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.space12)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = ZugTheme.typography.title, color = colors.text)
                Text(text = detail, style = ZugTheme.typography.body, color = colors.muted)
            }
            if (trailing != null) {
                Text(text = trailing, style = ZugTheme.typography.monoCaption, color = colors.muted)
            }
            if (action != null) {
                ZugButton(
                    text = action,
                    onClick = onClick,
                    modifier = Modifier.weight(0.6f),
                    style = if (primary) ZugButtonStyle.Primary else ZugButtonStyle.Secondary,
                )
            }
        }
    }
}
