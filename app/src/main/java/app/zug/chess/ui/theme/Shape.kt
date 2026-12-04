package app.zug.chess.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Shape tokens: 16 dp cards, 12 dp buttons. Elevation is shown by surface tone, never shadows. */
@Immutable
data class ZugShapes(
    val card: CornerBasedShape = RoundedCornerShape(16.dp),
    val button: CornerBasedShape = RoundedCornerShape(12.dp),
    val chip: Shape = CircleShape,
    val avatar: Shape = CircleShape,
    val sheet: Shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    val progress: Shape = CircleShape,
)

/** Spacing and component size tokens, so screens never hard-code dp values. */
@Immutable
data class ZugDimens(
    val space2: Dp = 2.dp,
    val space4: Dp = 4.dp,
    val space8: Dp = 8.dp,
    val space12: Dp = 12.dp,
    val space16: Dp = 16.dp,
    val space20: Dp = 20.dp,
    val space24: Dp = 24.dp,
    val space32: Dp = 32.dp,
    val screenPadding: Dp = 20.dp,
    val hairline: Dp = 1.dp,
    val buttonHeight: Dp = 48.dp,
    val chipHeight: Dp = 28.dp,
    val iconSize: Dp = 24.dp,
    val avatarSize: Dp = 36.dp,
    val navPillWidth: Dp = 52.dp,
    val navPillHeight: Dp = 28.dp,
    val progressBarHeight: Dp = 6.dp,
    val ringSize: Dp = 72.dp,
    val ringStroke: Dp = 6.dp,
    val wordmarkHeight: Dp = 22.dp,
)

val LocalZugShapes = staticCompositionLocalOf { ZugShapes() }
val LocalZugDimens = staticCompositionLocalOf { ZugDimens() }

internal fun ZugShapes.toMaterial(): Shapes = Shapes(
    extraSmall = button,
    small = button,
    medium = card,
    large = card,
    extraLarge = card,
)
