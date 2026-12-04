package app.zug.chess.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/** Access point for Zug design tokens: `ZugTheme.colors.accent`, `ZugTheme.typography.body`, ... */
object ZugTheme {
    val colors: ZugColors
        @Composable get() = LocalZugColors.current
    val typography: ZugTypography
        @Composable get() = LocalZugTypography.current
    val shapes: ZugShapes
        @Composable get() = LocalZugShapes.current
    val dimens: ZugDimens
        @Composable get() = LocalZugDimens.current
}

private fun ZugColors.toMaterial() = darkColorScheme(
    primary = accent,
    onPrimary = onAccent,
    secondary = surface2,
    onSecondary = text,
    tertiary = accent,
    onTertiary = onAccent,
    background = background,
    onBackground = text,
    surface = surface,
    onSurface = text,
    surfaceVariant = surface2,
    onSurfaceVariant = muted,
    surfaceContainerLowest = background,
    surfaceContainerLow = surface,
    surfaceContainer = surface,
    surfaceContainerHigh = surface2,
    surfaceContainerHighest = surface2,
    outline = hairline,
    outlineVariant = hairline,
    error = blunder,
    onError = onAccent,
)

/** Dark-only theme. Wraps Material 3 with Zug tokens exposed through [ZugTheme]. */
@Composable
fun ZugTheme(
    colors: ZugColors = DarkZugColors,
    typography: ZugTypography = ZugTypography(),
    shapes: ZugShapes = ZugShapes(),
    dimens: ZugDimens = ZugDimens(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalZugColors provides colors,
        LocalZugTypography provides typography,
        LocalZugShapes provides shapes,
        LocalZugDimens provides dimens,
    ) {
        MaterialTheme(
            colorScheme = colors.toMaterial(),
            typography = typography.toMaterial(),
            shapes = shapes.toMaterial(),
            content = content,
        )
    }
}
