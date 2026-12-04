package app.zug.chess.core.data.review

import app.zug.chess.core.data.puzzles.PuzzleOutcome
import kotlin.math.roundToInt

/**
 * Pure SM-2 style scheduler over the fields of a ReviewItem (ease, interval in days, lapses).
 *
 * - Again: lapse, ease -0.20, back to interval 0 and due again after [RELEARN_DELAY_MS] (10 min).
 * - Hard: interval x1.2 (at least 1 day), ease -0.15.
 * - Good: 0 -> 1 day, 1 -> 3 days, then interval x ease.
 * - Easy: 0 -> 3 days, then interval x ease x1.3 (at least +1 day), ease +0.15.
 * Ease never drops below [MIN_EASE]; intervals are capped at [MAX_INTERVAL_DAYS].
 */
object Sm2 {
    enum class Grade { Again, Hard, Good, Easy }

    data class Card(val ease: Double, val intervalDays: Int, val lapses: Int)

    data class Schedule(val ease: Double, val intervalDays: Int, val lapses: Int, val dueAt: Long)

    const val DEFAULT_EASE = 2.5
    const val MIN_EASE = 1.3
    const val MAX_INTERVAL_DAYS = 365
    const val DAY_MS = 86_400_000L
    const val RELEARN_DELAY_MS = 10 * 60_000L

    /** A correct puzzle solved faster than this without help counts as Easy. */
    const val EASY_TIME_MS = 8_000L

    fun schedule(card: Card, grade: Grade, now: Long): Schedule {
        val i = card.intervalDays
        return when (grade) {
            Grade.Again -> Schedule(
                ease = (card.ease - 0.20).coerceAtLeast(MIN_EASE),
                intervalDays = 0,
                lapses = card.lapses + 1,
                dueAt = now + RELEARN_DELAY_MS,
            )
            Grade.Hard -> days(card, (i * 1.2).roundToInt().coerceAtLeast(1), card.ease - 0.15, now)
            Grade.Good -> {
                val next = when (i) {
                    0 -> 1
                    1 -> 3
                    else -> (i * card.ease).roundToInt()
                }
                days(card, next, card.ease, now)
            }
            Grade.Easy -> {
                val next = if (i == 0) 3 else maxOf(i + 1, (i * card.ease * 1.3).roundToInt())
                days(card, next, card.ease + 0.15, now)
            }
        }
    }

    private fun days(card: Card, interval: Int, ease: Double, now: Long): Schedule {
        val clamped = interval.coerceIn(1, MAX_INTERVAL_DAYS)
        return Schedule(ease.coerceAtLeast(MIN_EASE), clamped, card.lapses, now + clamped * DAY_MS)
    }

    /** Derives a grade from how a puzzle went: failed -> Again, helped -> Hard, quick and clean -> Easy, else Good. */
    fun gradeFor(solved: Boolean, timeMs: Long, hintUsed: Boolean): Grade = when {
        !solved -> Grade.Again
        hintUsed -> Grade.Hard
        timeMs <= EASY_TIME_MS -> Grade.Easy
        else -> Grade.Good
    }

    fun gradeFor(outcome: PuzzleOutcome, timeMs: Long): Grade = when (outcome) {
        PuzzleOutcome.Failed -> Grade.Again
        PuzzleOutcome.SolvedWithHelp -> Grade.Hard
        PuzzleOutcome.SolvedClean -> if (timeMs <= EASY_TIME_MS) Grade.Easy else Grade.Good
    }
}
