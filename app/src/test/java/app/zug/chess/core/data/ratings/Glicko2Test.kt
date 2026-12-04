package app.zug.chess.core.data.ratings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Glicko2Test {
    /** Glickman's worked example: 1500 / RD 200 / vol 0.06 vs 1400/30 (win), 1550/100 (loss), 1700/300 (loss), tau 0.5. */
    @Test
    fun paperExample() {
        val result = Glicko2.update(
            Glicko2Rating(1500.0, 200.0, 0.06),
            listOf(
                Glicko2Game(1400.0, 30.0, 1.0),
                Glicko2Game(1550.0, 100.0, 0.0),
                Glicko2Game(1700.0, 300.0, 0.0),
            ),
            tau = 0.5,
        )
        assertEquals(1464.06, result.rating, 0.01)
        assertEquals(151.52, result.rd, 0.01)
        assertEquals(0.05999, result.vol, 0.00001)
    }

    @Test
    fun singleGameWinRaisesRatingAndShrinksRd() {
        val after = Glicko2.update(Glicko2Rating(800.0, 350.0, 0.06), 900.0, 80.0, 1.0)
        assertTrue(after.rating > 800.0)
        assertTrue(after.rd < 350.0)
    }

    @Test
    fun singleGameLossLowersRating() {
        val after = Glicko2.update(Glicko2Rating(1500.0, 100.0, 0.06), 1500.0, 80.0, 0.0)
        assertTrue(after.rating < 1500.0)
    }

    @Test
    fun beatingStrongerOpponentGainsMoreThanBeatingWeaker() {
        val p = Glicko2Rating(1500.0, 100.0, 0.06)
        val vsStrong = Glicko2.update(p, 1800.0, 80.0, 1.0).rating - 1500.0
        val vsWeak = Glicko2.update(p, 1200.0, 80.0, 1.0).rating - 1500.0
        assertTrue(vsStrong > vsWeak)
        assertTrue(vsWeak > 0)
    }

    @Test
    fun noGamesOnlyGrowsRd() {
        val after = Glicko2.update(Glicko2Rating(1500.0, 100.0, 0.06), emptyList())
        assertEquals(1500.0, after.rating, 0.0)
        assertTrue(after.rd > 100.0)
    }

    @Test
    fun rdStaysWithinBounds() {
        var r = Glicko2Rating(1500.0, 40.0, 0.06)
        repeat(200) { r = Glicko2.update(r, 1500.0, 40.0, if (it % 2 == 0) 1.0 else 0.0) }
        assertTrue(r.rd >= Glicko2.MIN_RD && r.rd <= Glicko2.MAX_RD)
    }
}
