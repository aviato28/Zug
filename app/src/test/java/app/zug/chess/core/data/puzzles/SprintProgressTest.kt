package app.zug.chess.core.data.puzzles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SprintProgressTest {
    @Test
    fun startsAt600AndClimbs50PerSolve() {
        var p = SprintProgress()
        assertEquals(600, p.targetRating)
        p = p.onSolved(620).onSolved(700).onSolved(640)
        assertEquals(750, p.targetRating)
        assertEquals(3, p.solved)
    }

    @Test
    fun failureKeepsDifficultyAndThreeFailsEndTheSprint() {
        var p = SprintProgress().onSolved(600)
        p = p.onFailed()
        assertEquals(650, p.targetRating)
        assertFalse(p.isOver)
        p = p.onFailed().onFailed()
        assertTrue(p.isOver)
        assertEquals(1, p.solved)
    }

    @Test
    fun tracksHighestSolvedRating() {
        val p = SprintProgress().onSolved(640).onSolved(910).onSolved(700)
        assertEquals(910, p.highestSolved)
    }

    @Test
    fun durationIsThreeMinutes() = assertEquals(180_000L, SprintProgress.DURATION_MS)
}
