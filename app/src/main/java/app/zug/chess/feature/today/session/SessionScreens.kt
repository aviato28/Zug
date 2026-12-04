package app.zug.chess.feature.today.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zug.chess.R
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.theme.ZugTheme

/** Counts the time this screen is in the foreground towards the session's logged minutes. */
@Composable
fun SessionClock(viewModel: SessionViewModel) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.resumed()
                Lifecycle.Event.ON_PAUSE -> viewModel.paused()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) viewModel.resumed()
        onDispose {
            owner.lifecycle.removeObserver(observer)
            viewModel.paused()
        }
    }
}

/** Entry of the session graph: builds the plan, then moves on to the first block via [navigate]. */
@Composable
fun SessionStartScreen(viewModel: SessionViewModel, quick: Boolean, navigate: (SessionDest) -> Unit) {
    LaunchedEffect(Unit) { viewModel.start(quick, navigate) }
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().padding(ZugTheme.dimens.screenPadding)) {
        Text(text = stringResource(R.string.session_preparing), style = ZugTheme.typography.body, color = ZugTheme.colors.muted)
    }
}

@Composable
private fun blockName(kind: BlockKind): String = stringResource(
    when (kind) {
        BlockKind.Review -> R.string.today_block_review
        BlockKind.Lesson -> R.string.today_block_lesson
        BlockKind.Drill -> R.string.today_block_drill
    },
)

/** "Review done · next: Lesson" with Continue. */
@Composable
fun SessionBetweenScreen(viewModel: SessionViewModel, navigate: (SessionDest) -> Unit) {
    SessionClock(viewModel)
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val dest = ui.dest as? SessionDest.Between
    val dimens = ZugTheme.dimens
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.space16),
    ) {
        Spacer(Modifier.weight(1f))
        if (dest != null) {
            ZugCard(modifier = Modifier.fillMaxWidth(), raised = true) {
                Text(
                    text = stringResource(R.string.session_between_done, blockName(dest.finished)),
                    style = ZugTheme.typography.headline,
                    color = ZugTheme.colors.good,
                )
                Text(
                    text = stringResource(R.string.session_between_next, blockName(dest.next.kind)),
                    style = ZugTheme.typography.bodyLarge,
                    color = ZugTheme.colors.muted,
                    modifier = Modifier.padding(top = dimens.space4),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        ZugButton(text = stringResource(R.string.session_continue), onClick = { viewModel.continueNext(navigate) })
    }
}

/** "Session complete" with the streak update. */
@Composable
fun SessionCompleteScreen(viewModel: SessionViewModel, onDone: () -> Unit) {
    SessionClock(viewModel)
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val dimens = ZugTheme.dimens
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.space16),
    ) {
        Spacer(Modifier.weight(1f))
        ZugCard(modifier = Modifier.fillMaxWidth(), raised = true) {
            Text(text = stringResource(R.string.session_complete), style = ZugTheme.typography.headline, color = ZugTheme.colors.good)
            Text(
                text = stringResource(R.string.session_complete_detail),
                style = ZugTheme.typography.bodyLarge,
                color = ZugTheme.colors.muted,
                modifier = Modifier.padding(top = dimens.space4),
            )
            Text(
                text = stringResource(R.string.session_complete_streak, ui.streak),
                style = ZugTheme.typography.monoLarge,
                color = ZugTheme.colors.text,
                modifier = Modifier.padding(top = dimens.space16),
            )
            if (ui.minutes > 0) {
                Text(
                    text = stringResource(R.string.session_complete_minutes, ui.minutes),
                    style = ZugTheme.typography.monoCaption,
                    color = ZugTheme.colors.muted,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        ZugButton(text = stringResource(R.string.session_done), onClick = onDone)
    }
}
