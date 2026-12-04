package app.zug.chess.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import app.zug.chess.ui.theme.ZugTheme

enum class ZugButtonStyle { Primary, Secondary, Ghost, Danger }

/** 48 dp, 12 dp radius. Primary = lime fill with dark text (one per screen). */
@Composable
fun ZugButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ZugButtonStyle = ZugButtonStyle.Primary,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    /** Shows a small spinner before the label and ignores taps while true. */
    loading: Boolean = false,
) {
    val colors = ZugTheme.colors
    val container: Color
    val content: Color
    val border: BorderStroke?
    val textStyle: TextStyle
    when (style) {
        ZugButtonStyle.Primary -> {
            container = colors.accent; content = colors.onAccent; border = null
            textStyle = ZugTheme.typography.buttonLarge
        }
        ZugButtonStyle.Secondary -> {
            container = colors.surface2; content = colors.text; border = null
            textStyle = ZugTheme.typography.label
        }
        ZugButtonStyle.Ghost -> {
            container = Color.Transparent; content = colors.text
            border = BorderStroke(ZugTheme.dimens.hairline, colors.hairline)
            textStyle = ZugTheme.typography.label
        }
        ZugButtonStyle.Danger -> {
            container = colors.blunder.copy(alpha = 0.14f); content = colors.blunder; border = null
            textStyle = ZugTheme.typography.label
        }
    }
    Surface(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.fillMaxWidth().height(ZugTheme.dimens.buttonHeight),
        shape = ZugTheme.shapes.button,
        color = container,
        contentColor = content,
        border = border,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = ZugTheme.dimens.space16),
            horizontalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space8, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(ZugTheme.dimens.space16),
                    strokeWidth = ZugTheme.dimens.space2,
                    color = content,
                )
            }
            leading?.invoke()
            Text(text = text, style = textStyle, color = if (enabled || loading) content else content.copy(alpha = 0.4f))
        }
    }
}
