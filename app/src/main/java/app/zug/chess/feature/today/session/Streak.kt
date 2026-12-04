package app.zug.chess.feature.today.session

import java.time.LocalDate

/** Streak maths over the days with a completed session (a Quick 10 counts). */
object Streak {
    /**
     * Consecutive days ending [today] with a completed session. If today has none yet the streak is still alive
     * when yesterday has one (the day is not over), so it counts back from yesterday.
     */
    fun current(completedDays: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in completedDays) today else today.minusDays(1)
        var n = 0
        while (day in completedDays) {
            n++
            day = day.minusDays(1)
        }
        return n
    }
}
