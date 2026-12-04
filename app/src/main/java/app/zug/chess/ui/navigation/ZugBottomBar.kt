package app.zug.chess.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import app.zug.chess.ui.theme.ZugTheme

/** Bottom bar per mock-up: hairline on top, selected tab gets a surface-2 pill behind the icon. */
@Composable
fun ZugBottomBar(
    selected: ZugTab?,
    onSelect: (ZugTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ZugTheme.colors
    val dimens = ZugTheme.dimens
    Column(modifier = modifier.background(colors.background)) {
        HorizontalDivider(thickness = dimens.hairline, color = colors.hairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = dimens.space8, vertical = dimens.space8),
        ) {
            ZugTab.entries.forEach { tab ->
                val isSelected = tab == selected
                val tint = if (isSelected) colors.text else colors.muted
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(dimens.space4),
                ) {
                    Box(
                        modifier = Modifier
                            .size(dimens.navPillWidth, dimens.navPillHeight)
                            .clip(CircleShape)
                            .background(if (isSelected) colors.surface2 else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(tab.icon),
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(dimens.iconSize),
                        )
                    }
                    Text(
                        text = stringResource(tab.label),
                        style = if (isSelected) ZugTheme.typography.captionMedium else ZugTheme.typography.caption,
                        color = tint,
                    )
                }
            }
        }
    }
}
