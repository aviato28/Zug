package app.zug.chess.feature.today

import app.zug.chess.feature.today.session.Streak
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class StreakTest {
    private val today = LocalDate.of(2026, 12, 4)
    private fun days(vararg back: Long) = back.map { today.minusDays(it) }.toSet()

    @Test fun noDaysIsZero() = assertEquals(0, Streak.current(emptySet(), today))

    @Test fun countsConsecutiveDaysIncludingToday() = assertEquals(3, Streak.current(days(0, 1, 2, 4), today))

    @Test fun todayNotYetDoneKeepsStreakFromYesterday() = assertEquals(2, Streak.current(days(1, 2), today))

    @Test fun gapOfAFullDayBreaksIt() = assertEquals(0, Streak.current(days(2, 3), today))

    @Test fun crossesMonthBoundary() {
        val set = setOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2))
        assertEquals(3, Streak.current(set, LocalDate.of(2026, 12, 2)))
    }
}
