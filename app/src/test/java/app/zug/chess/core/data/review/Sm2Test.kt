package app.zug.chess.core.data.review

import app.zug.chess.core.data.puzzles.PuzzleOutcome
import app.zug.chess.core.data.review.Sm2.Grade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Sm2Test {
    private val now = 1_000_000L
    private val fresh = Sm2.Card(2.5, 0, 0)

    @Test
    fun againOnNewCardRetriesInTenMinutes() {
        val s = Sm2.schedule(fresh, Grade.Again, now)
        assertEquals(0, s.intervalDays)
        assertEquals(1, s.lapses)
        assertEquals(2.3, s.ease, 1e-9)
        assertEquals(now + Sm2.RELEARN_DELAY_MS, s.dueAt)
    }

    @Test
    fun goodGraduatesWithGrowingIntervals() {
        var card = fresh
        val intervals = ArrayList<Int>()
        var t = now
        repeat(5) {
            val s = Sm2.schedule(card, Grade.Good, t)
            intervals += s.intervalDays
            assertEquals(t + s.intervalDays * Sm2.DAY_MS, s.dueAt)
            card = Sm2.Card(s.ease, s.intervalDays, s.lapses)
            t = s.dueAt
        }
        // 1, 3, then x2.5: 8 (7.5 rounds up), 20, 50
        assertEquals(listOf(1, 3, 8, 20, 50), intervals)
    }

    @Test
    fun lapseResetsIntervalAndReducesEase() {
        val s = Sm2.schedule(Sm2.Card(2.5, 30, 0), Grade.Again, now)
        assertEquals(0, s.intervalDays)
        assertEquals(1, s.lapses)
        assertEquals(2.3, s.ease, 1e-9)
    }

    @Test
    fun easeNeverDropsBelowMinimum() {
        var card = Sm2.Card(1.4, 5, 0)
        repeat(10) {
            val s = Sm2.schedule(card, Grade.Again, now)
            card = Sm2.Card(s.ease, s.intervalDays, s.lapses)
        }
        assertEquals(Sm2.MIN_EASE, card.ease, 1e-9)
    }

    @Test
    fun hardGrowsSlowlyAndCostsEase() {
        val s = Sm2.schedule(Sm2.Card(2.5, 10, 0), Grade.Hard, now)
        assertEquals(12, s.intervalDays)
        assertEquals(2.35, s.ease, 1e-9)
        assertEquals(1, Sm2.schedule(fresh, Grade.Hard, now).intervalDays)
    }

    @Test
    fun easyJumpsAheadAndRaisesEase() {
        assertEquals(3, Sm2.schedule(fresh, Grade.Easy, now).intervalDays)
        val s = Sm2.schedule(Sm2.Card(2.5, 10, 0), Grade.Easy, now)
        assertEquals(33, s.intervalDays) // 10 * 2.5 * 1.3 = 32.5
        assertEquals(2.65, s.ease, 1e-9)
    }

    @Test
    fun easyBeatsGoodBeatsHard() {
        val card = Sm2.Card(2.5, 10, 0)
        val h = Sm2.schedule(card, Grade.Hard, now).intervalDays
        val g = Sm2.schedule(card, Grade.Good, now).intervalDays
        val e = Sm2.schedule(card, Grade.Easy, now).intervalDays
        assertTrue(h < g && g < e)
    }

    @Test
    fun intervalIsCapped() {
        assertEquals(Sm2.MAX_INTERVAL_DAYS, Sm2.schedule(Sm2.Card(3.0, 300, 0), Grade.Easy, now).intervalDays)
    }

    @Test
    fun passingGradesKeepLapses() {
        assertEquals(2, Sm2.schedule(Sm2.Card(2.5, 3, 2), Grade.Good, now).lapses)
    }

    @Test
    fun gradeDerivation() {
        assertEquals(Grade.Again, Sm2.gradeFor(solved = false, timeMs = 1000, hintUsed = false))
        assertEquals(Grade.Again, Sm2.gradeFor(solved = false, timeMs = 1000, hintUsed = true))
        assertEquals(Grade.Hard, Sm2.gradeFor(solved = true, timeMs = 1000, hintUsed = true))
        assertEquals(Grade.Easy, Sm2.gradeFor(solved = true, timeMs = 5000, hintUsed = false))
        assertEquals(Grade.Good, Sm2.gradeFor(solved = true, timeMs = 30_000, hintUsed = false))
        assertEquals(Grade.Again, Sm2.gradeFor(PuzzleOutcome.Failed, 1000))
        assertEquals(Grade.Hard, Sm2.gradeFor(PuzzleOutcome.SolvedWithHelp, 1000))
        assertEquals(Grade.Easy, Sm2.gradeFor(PuzzleOutcome.SolvedClean, 1000))
        assertEquals(Grade.Good, Sm2.gradeFor(PuzzleOutcome.SolvedClean, 60_000))
    }
}
