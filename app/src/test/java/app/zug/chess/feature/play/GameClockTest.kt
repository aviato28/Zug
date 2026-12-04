package app.zug.chess.feature.play

import app.zug.chess.core.chess.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameClockTest {
    private val minute = 60_000L

    @Test
    fun onlyTheActiveSideLosesTime() {
        val clock = GameClock(10 * minute, 5_000)
        clock.start(Side.White, 0)
        assertEquals(10 * minute - 3_000, clock.remaining(Side.White, 3_000))
        assertEquals(10 * minute, clock.remaining(Side.Black, 3_000))
    }

    @Test
    fun incrementIsAddedToTheMoverAfterTheirMove() {
        val clock = GameClock(10 * minute, 5_000)
        clock.start(Side.White, 0)
        clock.onMoveMade(Side.White, 4_000)
        assertEquals(10 * minute - 4_000 + 5_000, clock.remaining(Side.White, 4_000))
        assertEquals(Side.Black, clock.active)
        // Black now runs; white stays put.
        assertEquals(10 * minute - 4_000 + 5_000, clock.remaining(Side.White, 20_000))
        assertEquals(10 * minute - 16_000, clock.remaining(Side.Black, 20_000))
    }

    @Test
    fun noIncrementWithSuddenDeath() {
        val clock = GameClock(30 * minute, 0)
        clock.start(Side.White, 0)
        clock.onMoveMade(Side.White, 10_000)
        assertEquals(30 * minute - 10_000, clock.remaining(Side.White, 10_000))
    }

    @Test
    fun flagFallsWhenTimeRunsOut() {
        val clock = GameClock(minute, 0)
        clock.start(Side.White, 0)
        assertNull(clock.flagged(minute - 1))
        assertEquals(Side.White, clock.flagged(minute))
        assertEquals(0L, clock.remaining(Side.White, 2 * minute))
    }

    @Test
    fun flaggedMoverGetsNoIncrementAndStaysAtZero() {
        val clock = GameClock(minute, 5_000)
        clock.start(Side.White, 0)
        clock.onMoveMade(Side.White, 2 * minute)
        assertEquals(0L, clock.remaining(Side.White, 2 * minute))
    }

    @Test
    fun stopFreezesTheClock() {
        val clock = GameClock(minute, 0)
        clock.start(Side.White, 0)
        clock.stop(10_000)
        assertNull(clock.active)
        assertEquals(minute - 10_000, clock.remaining(Side.White, 50_000))
        assertNull(clock.flagged(10 * minute))
    }

    @Test
    fun formatsClock() {
        assertEquals("10:00", formatClock(10 * minute))
        assertEquals("0:05", formatClock(4_200))
        assertEquals("0:00", formatClock(0))
        assertEquals("1:05:00", formatClock(65 * minute))
    }

    @Test
    fun timeControlPgnTag() {
        assertEquals("-", TimeControl.None.pgn)
        assertEquals("600+5", TimeControl.Rapid10Plus5.pgn)
        assertEquals("1800+0", TimeControl.Classical30Plus0.pgn)
    }
}
