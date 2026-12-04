package app.zug.chess.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Semantic colour tokens (spec section 3). Dark only for v1; a light set can be added later. */
@Immutable
data class ZugColors(
    val background: Color,
    val surface: Color,
    val surface2: Color,
    val text: Color,
    val muted: Color,
    val hairline: Color,
    val accent: Color,
    val onAccent: Color,
    val good: Color,
    val inaccuracy: Color,
    val mistake: Color,
    val blunder: Color,
    /** Board Slate squares. */
    val boardLight: Color,
    val boardDark: Color,
    /** Accent highlight fill on light squares (~50% alpha). */
    val highlightOnLight: Color,
    /** Accent highlight fill on dark squares (~72% alpha). */
    val highlightOnDark: Color,
    /** Inset outline drawn around highlighted squares. */
    val highlightOutline: Color,
    /** Outline width as a fraction of the board width. */
    val highlightOutlineFraction: Float,
)

private val Lime = Color(0xFFC6F432)

val DarkZugColors = ZugColors(
    background = Color(0xFF0E0E10),
    surface = Color(0xFF17171B),
    surface2 = Color(0xFF202026),
    text = Color(0xFFEDEDEF),
    muted = Color(0xFF8A8A93),
    hairline = Color(0xFF2A2A31),
    accent = Lime,
    onAccent = Color(0xFF0E0E10),
    good = Color(0xFF3DDC84),
    inaccuracy = Color(0xFFF5C542),
    mistake = Color(0xFFFF9F43),
    blunder = Color(0xFFFF5C5C),
    boardLight = Color(0xFFAEB8C6),
    boardDark = Color(0xFF4A566A),
    highlightOnLight = Lime.copy(alpha = 0.50f),
    highlightOnDark = Lime.copy(alpha = 0.72f),
    highlightOutline = Lime.copy(alpha = 0.95f),
    highlightOutlineFraction = 0.005f,
)

val LocalZugColors = staticCompositionLocalOf { DarkZugColors }
