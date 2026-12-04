package app.zug.chess.feature.play

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.zug.chess.R
import app.zug.chess.core.engine.BotLevel
import app.zug.chess.ui.components.ScreenHeader
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.components.ZugChip
import app.zug.chess.ui.components.ZugSwitchRow
import app.zug.chess.ui.theme.ZugTheme

/** What the user picked on the landing screen. */
data class NewGameConfig(
    val level: Int,
    val color: ColorChoice,
    val timeControl: TimeControl,
    val rated: Boolean,
)

/** Play tab: set up a game against the bot, open the history or the free analysis board. */
@Composable
fun PlayLandingScreen(
    onOpenMe: () -> Unit,
    onStart: (NewGameConfig) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAnalysis: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var level by rememberSaveable { mutableStateOf(3) }
    var color by rememberSaveable { mutableStateOf(ColorChoice.Random) }
    var timeControl by rememberSaveable { mutableStateOf(TimeControl.None) }
    var rated by rememberSaveable { mutableStateOf(false) }
    val dimens = ZugTheme.dimens

    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(onAvatarClick = onOpenMe) {
            Text(text = stringResource(R.string.tab_play), style = ZugTheme.typography.headline, color = ZugTheme.colors.text)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
            verticalArrangement = Arrangement.spacedBy(dimens.space12),
        ) {
            ZugCard(modifier = Modifier.fillMaxWidth(), outlined = true) {
                Text(
                    text = stringResource(R.string.play_new_game_title),
                    style = ZugTheme.typography.title,
                    color = ZugTheme.colors.text,
                )

                Section(R.string.play_section_level)
                val botLevel = BotLevel.fromLevel(level)
                Text(
                    text = stringResource(R.string.play_level_label, botLevel.level, botLevel.rating),
                    style = ZugTheme.typography.mono,
                    color = ZugTheme.colors.text,
                )
                ChipRow {
                    BotLevel.entries.forEach { l ->
                        ZugChip(
                            text = stringResource(R.string.play_level_chip, l.level),
                            selected = l.level == level,
                            outlined = true,
                            onClick = { level = l.level },
                        )
                    }
                }

                Section(R.string.play_section_colour)
                ChipRow {
                    ColorChoice.entries.forEach { c ->
                        ZugChip(
                            text = stringResource(
                                when (c) {
                                    ColorChoice.White -> R.string.play_colour_white
                                    ColorChoice.Black -> R.string.play_colour_black
                                    ColorChoice.Random -> R.string.play_colour_random
                                },
                            ),
                            selected = c == color,
                            outlined = true,
                            onClick = { color = c },
                        )
                    }
                }

                Section(R.string.play_section_time)
                ChipRow {
                    TimeControl.entries.forEach { tc ->
                        ZugChip(
                            text = if (tc.isTimed) tc.label else stringResource(R.string.play_time_none),
                            selected = tc == timeControl,
                            outlined = true,
                            onClick = { timeControl = tc },
                        )
                    }
                }

                ZugSwitchRow(
                    title = stringResource(R.string.play_rated),
                    detail = stringResource(R.string.play_rated_detail),
                    checked = rated,
                    onCheckedChange = { rated = it },
                    modifier = Modifier.padding(top = dimens.space12),
                )
                ZugButton(
                    text = stringResource(R.string.play_start),
                    onClick = { onStart(NewGameConfig(level, color, timeControl, rated)) },
                    modifier = Modifier.padding(top = dimens.space12),
                )
            }

            LinkRow(
                title = stringResource(R.string.play_history_row),
                detail = stringResource(R.string.play_history_detail),
                onClick = onOpenHistory,
            )
            LinkRow(
                title = stringResource(R.string.play_analysis_entry),
                detail = stringResource(R.string.play_analysis_entry_detail),
                onClick = onOpenAnalysis,
            )
        }
    }
}

@Composable
private fun Section(label: Int) {
    Text(
        text = stringResource(label),
        style = ZugTheme.typography.captionMedium,
        color = ZugTheme.colors.muted,
        modifier = Modifier.padding(top = ZugTheme.dimens.space16, bottom = ZugTheme.dimens.space8),
    )
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun LinkRow(title: String, detail: String, onClick: () -> Unit) {
    ZugCard(modifier = Modifier.fillMaxWidth(), onClick = onClick, outlined = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(text = title, style = ZugTheme.typography.label, color = ZugTheme.colors.text)
                Text(text = detail, style = ZugTheme.typography.caption, color = ZugTheme.colors.muted)
            }
            Text(text = ">", style = ZugTheme.typography.mono, color = ZugTheme.colors.muted)
        }
    }
}
