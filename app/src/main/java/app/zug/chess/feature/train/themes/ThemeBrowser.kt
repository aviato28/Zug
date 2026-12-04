package app.zug.chess.feature.train.themes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import app.zug.chess.core.data.puzzles.PuzzleRepository
import app.zug.chess.core.data.puzzles.ThemeGroup
import app.zug.chess.core.data.puzzles.ThemeGroupKind
import app.zug.chess.core.data.puzzles.ThemeGroups
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.components.ZugChip
import app.zug.chess.ui.theme.ZugTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ThemeBrowserState(val loading: Boolean = true, val groups: List<ThemeGroup> = emptyList())

@HiltViewModel
class ThemeBrowserViewModel @Inject constructor(puzzles: PuzzleRepository) : ViewModel() {
    private val _state = MutableStateFlow(ThemeBrowserState())
    val state: StateFlow<ThemeBrowserState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val groups = if (puzzles.isAvailable) ThemeGroups.group(puzzles.themes()) else emptyList()
            _state.value = ThemeBrowserState(loading = false, groups = groups)
        }
    }
}

/** Grid of puzzle themes grouped by kind; tapping one starts theme mode. */
@Composable
fun ThemeBrowserScreen(
    onBack: () -> Unit,
    onOpenTheme: (themeKey: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ThemeBrowserViewModel = hiltViewModel(),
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
            Text(text = stringResource(R.string.themes_title), style = ZugTheme.typography.headline, color = colors.text)
            ZugChip(text = stringResource(R.string.back), outlined = true, onClick = onBack)
        }
        if (!ui.loading && ui.groups.isEmpty()) {
            Text(
                text = stringResource(R.string.themes_empty),
                style = ZugTheme.typography.body,
                color = colors.muted,
                modifier = Modifier.padding(dimens.screenPadding),
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = dimens.screenPadding,
                vertical = dimens.space8,
            ),
            horizontalArrangement = Arrangement.spacedBy(dimens.space12),
            verticalArrangement = Arrangement.spacedBy(dimens.space12),
        ) {
            for (group in ui.groups) {
                item(key = "h-${group.kind}", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = stringResource(groupTitle(group.kind)),
                        style = ZugTheme.typography.title,
                        color = colors.text,
                        modifier = Modifier.padding(top = dimens.space8),
                    )
                }
                items(group.themes, key = { "t-${it.key}" }) { theme ->
                    ZugCard(modifier = Modifier.fillMaxWidth(), onClick = { onOpenTheme(theme.key) }) {
                        Text(text = theme.name, style = ZugTheme.typography.label, color = colors.text)
                        Text(text = theme.count.toString(), style = ZugTheme.typography.monoCaption, color = colors.muted)
                    }
                }
            }
        }
    }
}

private fun groupTitle(kind: ThemeGroupKind): Int = when (kind) {
    ThemeGroupKind.Tactics -> R.string.themes_group_tactics
    ThemeGroupKind.Mates -> R.string.themes_group_mates
    ThemeGroupKind.Endgames -> R.string.themes_group_endgames
    ThemeGroupKind.Phases -> R.string.themes_group_phases
    ThemeGroupKind.Other -> R.string.themes_group_other
}
