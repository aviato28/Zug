package app.zug.chess.core.data.puzzles

import kotlin.random.Random

/** When the Think-first prompt appears before a puzzle (spec 1.4). */
object ThinkFirst {
    const val HIGH_PROBABILITY = 0.4
    const val LOW_PROBABILITY = 0.1
    const val FADE_START = 1000.0
    const val FADE_END = 1400.0

    /** 40% below puzzle rating 1000, fading linearly to 10% at 1400 (and staying there). */
    fun probability(puzzleRating: Double): Double {
        val t = ((puzzleRating - FADE_START) / (FADE_END - FADE_START)).coerceIn(0.0, 1.0)
        return HIGH_PROBABILITY + (LOW_PROBABILITY - HIGH_PROBABILITY) * t
    }

    /** Never in sprint or when switched off; otherwise a random draw against [probability]. */
    fun shouldPrompt(puzzleRating: Double, enabled: Boolean, sprint: Boolean, random: Random): Boolean =
        enabled && !sprint && random.nextDouble() < probability(puzzleRating)
}
