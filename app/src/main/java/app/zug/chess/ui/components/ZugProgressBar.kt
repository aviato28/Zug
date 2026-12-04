package app.zug.chess.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import app.zug.chess.ui.theme.ZugTheme

/** Thin rounded bar (0..1), hairline track and accent fill. */
@Composable
fun ZugProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = ZugTheme.dimens.progressBarHeight,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(ZugTheme.colors.hairline),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .clip(CircleShape)
                .background(ZugTheme.colors.accent),
        )
    }
}
