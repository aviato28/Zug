package app.zug.chess.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.zug.chess.ui.theme.ZugTheme

/** Pill chip. Filled (surface-2) by default, outlined with [outlined], accent-tinted when [selected]. */
@Composable
fun ZugChip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    outlined: Boolean = false,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = ZugTheme.colors
    val container = when {
        selected -> colors.accent
        outlined -> Color.Transparent
        else -> colors.surface2
    }
    val content = if (selected) colors.onAccent else colors.text
    val border = if (outlined && !selected) BorderStroke(ZugTheme.dimens.hairline, colors.hairline) else null
    val body: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = ZugTheme.dimens.chipHeight)
                .padding(horizontal = ZugTheme.dimens.space12),
            horizontalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space4 + ZugTheme.dimens.space4 / 2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Text(text = text, style = ZugTheme.typography.captionMedium)
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = ZugTheme.shapes.chip, color = container, contentColor = content, border = border, content = body)
    } else {
        Surface(modifier = modifier, shape = ZugTheme.shapes.chip, color = container, contentColor = content, border = border, content = body)
    }
}
