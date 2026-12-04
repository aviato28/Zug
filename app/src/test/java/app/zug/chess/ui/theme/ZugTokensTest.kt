package app.zug.chess.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ZugTokensTest {
    @Test
    fun accentAndBoardSlateMatchSpec() {
        val c = DarkZugColors
        assertEquals(Color(0xFFC6F432), c.accent)
        assertEquals(Color(0xFFAEB8C6), c.boardLight)
        assertEquals(Color(0xFF4A566A), c.boardDark)
    }

    @Test
    fun highlightAlphaIsStrongerOnDarkSquares() {
        val c = DarkZugColors
        assertEquals(0.50f, c.highlightOnLight.alpha, 0.01f)
        assertEquals(0.72f, c.highlightOnDark.alpha, 0.01f)
    }
}
