package app.zug.chess.feature.train.queue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.zug.chess.R
import app.zug.chess.core.data.db.ReviewItem
import app.zug.chess.core.data.review.ReviewRepository
import app.zug.chess.core.data.review.ReviewType
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.components.ZugChip
import app.zug.chess.ui.theme.ZugTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ReviewQueueState(val loading: Boolean = true, val items: List<ReviewItem> = emptyList())

/** The items due for review right now. */
@HiltViewModel
class ReviewQueueViewModel @Inject constructor(private val reviews: ReviewRepository) : ViewModel() {
    private val _state = MutableStateFlow(ReviewQueueState())
    val state: StateFlow<ReviewQueueState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = ReviewQueueState(loading = false, items = reviews.dueItems(limit = MAX_SHOWN))
        }
    }

    private companion object {
        const val MAX_SHOWN = 100
    }
}

@Composable
fun ReviewQueueScreen(
    onBack: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReviewQueueViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    Column(modifier = modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(text = stringResource(R.string.queue_title), style = ZugTheme.typography.headline, color = colors.text)
                Text(
                    text = if (ui.items.isEmpty()) stringResource(R.string.train_review_nothing)
                    else stringResource(R.string.train_review_due, ui.items.size),
                    style = ZugTheme.typography.mono,
                    color = colors.muted,
                )
            }
            ZugChip(text = stringResource(R.string.back), outlined = true, onClick = onBack)
        }
        if (!ui.loading && ui.items.isEmpty()) {
            Text(
                text = stringResource(R.string.train_review_nothing_detail),
                style = ZugTheme.typography.body,
                color = colors.muted,
                modifier = Modifier.padding(dimens.screenPadding),
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = dimens.screenPadding, vertical = dimens.space8),
            verticalArrangement = Arrangement.spacedBy(dimens.space8),
        ) {
            items(ui.items, key = { it.id }) { item ->
                ZugCard(modifier = Modifier.fillMaxWidth()) {
                    Text(text = stringResource(itemTitle(item)), style = ZugTheme.typography.label, color = colors.text)
                    Text(
                        text = if (item.intervalDays == 0 && item.lapses == 0) stringResource(R.string.queue_item_new)
                        else stringResource(R.string.queue_item_detail, item.intervalDays, item.lapses),
                        style = ZugTheme.typography.monoCaption,
                        color = colors.muted,
                    )
                }
            }
        }
        if (ui.items.isNotEmpty()) {
            ZugButton(
                text = stringResource(R.string.train_start),
                onClick = onStart,
                modifier = Modifier.padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
            )
        }
    }
}

private fun itemTitle(item: ReviewItem): Int = when (item.type) {
    ReviewType.PUZZLE -> R.string.queue_item_puzzle
    ReviewType.PERSONAL_PUZZLE -> R.string.queue_item_personal
    else -> R.string.queue_item_other
}
