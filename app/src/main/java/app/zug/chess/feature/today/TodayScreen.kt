package app.zug.chess.feature.today

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.zug.chess.R
import app.zug.chess.core.data.review.ReviewRepository
import app.zug.chess.ui.components.ScreenHeader
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.theme.ZugTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** Interim: only the live due count. The full Today session builder is task C8. */
@HiltViewModel
class TodayViewModel @Inject constructor(reviews: ReviewRepository) : ViewModel() {
    val dueCount: StateFlow<Int> = reviews.dueCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}

@Composable
fun TodayScreen(
    onOpenMe: () -> Unit,
    onOpenTrain: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val due by viewModel.dueCount.collectAsStateWithLifecycle()
    val dimens = ZugTheme.dimens
    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(onAvatarClick = onOpenMe) {
            Image(
                painter = painterResource(R.drawable.ic_wordmark),
                contentDescription = stringResource(R.string.wordmark_description),
                modifier = Modifier.height(dimens.wordmarkHeight),
            )
            // TODO(C4): the name comes from onboarding; "Naman" is the owner's default (spec 3).
            Text(
                text = "Good morning, Naman",
                style = ZugTheme.typography.headline,
                color = ZugTheme.colors.text,
            )
        }
        // TODO(C8): replaced by the real session builder (Review -> Learn -> Drill).
        Column(
            modifier = Modifier.padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
            verticalArrangement = Arrangement.spacedBy(dimens.space8),
        ) {
            ZugCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenTrain) {
                TodayLine(
                    title = stringResource(R.string.today_review_line),
                    value = if (due > 0) stringResource(R.string.train_review_due, due) else stringResource(R.string.train_review_nothing),
                )
                TodayLine(
                    title = stringResource(R.string.today_drill_line),
                    value = stringResource(R.string.today_drill_detail),
                    modifier = Modifier.padding(top = dimens.space12),
                )
            }
        }
    }
}

@Composable
private fun TodayLine(title: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = ZugTheme.typography.label, color = ZugTheme.colors.text)
        Text(text = value, style = ZugTheme.typography.mono, color = ZugTheme.colors.muted)
    }
}
