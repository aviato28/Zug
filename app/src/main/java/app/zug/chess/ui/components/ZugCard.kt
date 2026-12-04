package app.zug.chess.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.zug.chess.ui.theme.ZugTheme

/** 16 dp card on surface (or surface-2 when [raised]). No shadow; tone shows elevation. */
@Composable
fun ZugCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    raised: Boolean = false,
    outlined: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ZugTheme.colors
    val container = if (raised) colors.surface2 else colors.surface
    val border = if (outlined) BorderStroke(ZugTheme.dimens.hairline, colors.hairline) else null
    val inner: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(ZugTheme.dimens.space16), content = content)
    }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = ZugTheme.shapes.card, color = container, contentColor = colors.text, border = border, content = inner)
    } else {
        Surface(modifier = modifier, shape = ZugTheme.shapes.card, color = container, contentColor = colors.text, border = border, content = inner)
    }
}
