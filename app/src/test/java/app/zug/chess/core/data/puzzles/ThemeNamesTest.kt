package app.zug.chess.core.data.puzzles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeNamesTest {
    @Test
    fun coversAtLeastFortyThemes() {
        assertTrue(ThemeNames.knownCount >= 40)
    }

    @Test
    fun friendlyNames() {
        assertEquals("Fork", ThemeNames.nameOf("fork"))
        assertEquals("Mate in 2", ThemeNames.nameOf("mateIn2"))
        assertEquals("Back-rank mate", ThemeNames.nameOf("backRankMate"))
        assertEquals("Pin", ThemeNames.nameOf("pin"))
        assertEquals("Removing the defender", ThemeNames.nameOf("capturingDefender"))
    }

    @Test
    fun commonLichessThemesAreAllNamed() {
        val common = listOf(
            "advantage", "advancedPawn", "attackingF2F7", "attraction", "backRankMate", "bishopEndgame", "capturingDefender",
            "clearance", "crushing", "defensiveMove", "deflection", "discoveredAttack", "doubleCheck", "endgame",
            "exposedKing", "fork", "hangingPiece", "interference", "intermezzo", "kingsideAttack", "knightEndgame", "long",
            "master", "mate", "mateIn1", "mateIn2", "mateIn3", "mateIn4", "middlegame", "oneMove", "opening", "pawnEndgame",
            "pin", "promotion", "queenEndgame", "queensideAttack", "quietMove", "rookEndgame", "sacrifice", "short",
            "skewer", "smotheredMate", "trappedPiece", "underPromotion", "veryLong", "xRayAttack", "zugzwang",
        )
        // A key without an explicit entry would fall back to a split-camelCase title, which differs from the key itself.
        for (key in common) assertTrue("$key unnamed", ThemeNames.nameOf(key) != key)
    }

    @Test
    fun unknownKeysFallBackToReadableTitle() {
        assertEquals("Some new theme", ThemeNames.nameOf("someNewTheme"))
        assertEquals("", ThemeNames.nameOf(""))
    }
}
