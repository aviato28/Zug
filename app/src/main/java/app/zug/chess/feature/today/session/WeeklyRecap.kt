package app.zug.chess.feature.today.session

import app.zug.chess.core.data.puzzles.AttemptWithThemes
import app.zug.chess.core.data.puzzles.ThemeNames
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class WeakTheme(val key: String, val accuracy: Float, val attempts: Int)

data class WeeklyRecap(
    /** Puzzles solved cleanly in the last 7 days. */
    val solved: Int,
    /** Daily accuracy (0..1) for the last 7 days, oldest first; null for days without attempts. */
    val dailyAccuracy: List<Float?>,
    /** Lowest accuracy among themes with enough attempts in 30 days; null when none qualifies. */
    val weakest: WeakTheme?,
)

/** Weekly recap stats (spec 1.4). Pure so it is unit-testable. */
object WeeklyRecapCalculator {
    const val WEEK_DAYS = 7
    const val THEME_WINDOW_DAYS = 30
    const val MIN_THEME_ATTEMPTS = 5

    fun compute(attempts: List<AttemptWithThemes>, today: LocalDate, zone: ZoneId): WeeklyRecap {
        fun AttemptWithThemes.day(): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        val weekStart = today.minusDays((WEEK_DAYS - 1).toLong())
        val week = attempts.filter { it.day() in weekStart..today }
        val byDay = week.groupBy { it.day() }
        val daily = (0 until WEEK_DAYS).map { i ->
            byDay[weekStart.plusDays(i.toLong())]?.let { list -> list.count { it.solved }.toFloat() / list.size }
        }
        val monthStart = today.minusDays((THEME_WINDOW_DAYS - 1).toLong())
        val perTheme = HashMap<String, IntArray>()
        attempts.filter { it.day() in monthStart..today }.forEach { a ->
            a.themes.filter { it !in ThemeNames.NEUTRAL }.forEach { t ->
                val c = perTheme.getOrPut(t) { IntArray(2) }
                c[0]++
                if (a.solved) c[1]++
            }
        }
        val weakest = perTheme.entries
            .filter { it.value[0] >= MIN_THEME_ATTEMPTS }
            .map { WeakTheme(it.key, it.value[1].toFloat() / it.value[0], it.value[0]) }
            .minWithOrNull(compareBy<WeakTheme> { it.accuracy }.thenBy { it.key })
        return WeeklyRecap(week.count { it.solved }, daily, weakest)
    }
}
