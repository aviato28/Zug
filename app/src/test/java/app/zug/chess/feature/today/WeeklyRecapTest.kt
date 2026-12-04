package app.zug.chess.feature.today

import app.zug.chess.core.data.puzzles.AttemptWithThemes
import app.zug.chess.feature.today.session.WeeklyRecapCalculator
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WeeklyRecapTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 4)

    private fun at(daysBack: Long, solved: Boolean, vararg themes: String) = AttemptWithThemes(
        today.minusDays(daysBack).atTime(12, 0).toInstant(zone).toEpochMilli(), solved, themes.toList(),
    )

    @Test fun emptyHistory() {
        val r = WeeklyRecapCalculator.compute(emptyList(), today, zone)
        assertEquals(0, r.solved)
        assertEquals(List(7) { null }, r.dailyAccuracy)
        assertNull(r.weakest)
    }

    @Test fun countsSolvedOnlyInLastSevenDays() {
        val r = WeeklyRecapCalculator.compute(listOf(at(0, true), at(6, true), at(7, true), at(3, false)), today, zone)
        assertEquals(2, r.solved)
    }

    @Test fun dailyAccuracyOldestFirst() {
        val r = WeeklyRecapCalculator.compute(listOf(at(0, true), at(0, false), at(6, true)), today, zone)
        assertEquals(1f, r.dailyAccuracy[0]!!, 0f)
        assertEquals(0.5f, r.dailyAccuracy[6]!!, 0f)
        assertNull(r.dailyAccuracy[3])
    }

    @Test fun weakestThemeNeedsFiveAttempts() {
        val few = List(4) { at(1, false, "pin") }
        assertNull(WeeklyRecapCalculator.compute(few, today, zone).weakest)
    }

    @Test fun weakestThemeIsLowestAccuracyAndIgnoresNeutralThemes() {
        val attempts = List(5) { at(10, it < 4, "fork", "short") } + List(5) { at(20, it < 2, "pin", "short") }
        val weakest = WeeklyRecapCalculator.compute(attempts, today, zone).weakest
        assertNotNull(weakest)
        assertEquals("pin", weakest!!.key)
        assertEquals(0.4f, weakest.accuracy, 0.001f)
    }

    @Test fun themeWindowIsThirtyDays() {
        val old = List(6) { at(31, false, "pin") }
        assertNull(WeeklyRecapCalculator.compute(old, today, zone).weakest)
    }
}
