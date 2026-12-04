package app.zug.chess.core.analysis

import app.zug.chess.core.engine.Score
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/** How good a move was, judged by the mover's win-probability drop. Stored by [stored] (lower case). */
enum class MoveClass {
    Best, Good, Inaccuracy, Mistake, Blunder;

    val stored: String get() = name.lowercase()

    companion object {
        fun fromStored(value: String): MoveClass? = entries.firstOrNull { it.stored == value }
    }
}

/** Pure maths shared by the analyser and the review screen. */
object AnalysisMath {
    const val INACCURACY_DROP = 10.0
    const val MISTAKE_DROP = 20.0
    const val BLUNDER_DROP = 30.0

    /** Assumed evaluation of the start position (White's view) when it was not stored. */
    const val START_CP = 20

    private const val MATE_DECODE_RANGE = 1_000

    /** Lichess win percentage (0..100) for the side the centipawn value favours when positive. */
    fun winPercent(cp: Int): Double = 50.0 + 50.0 * (2.0 / (1.0 + exp(-0.00368208 * cp)) - 1.0)

    /** Mate scores count as a certain win or loss. */
    fun winPercent(score: Score): Double = when (score) {
        is Score.Cp -> winPercent(score.cp)
        is Score.Mate -> if (score.moves > 0) 100.0 else 0.0
    }

    /** Lichess move accuracy (0..100) for a win-percentage [drop]. */
    fun moveAccuracy(drop: Double): Double =
        (103.1668 * exp(-0.04354 * max(0.0, drop)) - 3.1669).coerceIn(0.0, 100.0)

    fun classify(drop: Double, isBestMove: Boolean): MoveClass = when {
        isBestMove -> MoveClass.Best
        drop >= BLUNDER_DROP -> MoveClass.Blunder
        drop >= MISTAKE_DROP -> MoveClass.Mistake
        drop >= INACCURACY_DROP -> MoveClass.Inaccuracy
        else -> MoveClass.Good
    }

    /**
     * Win-percentage drop for each move of a game that starts with White to move.
     * [whiteCps] holds the evaluation (White's view) of the start position, then of the position after each ply.
     */
    fun moverDrops(whiteCps: List<Int>, whiteMovesFirst: Boolean = true): List<Double> =
        (1 until whiteCps.size).map { ply ->
            val before = winPercent(whiteCps[ply - 1])
            val after = winPercent(whiteCps[ply])
            max(0.0, if ((ply % 2 == 1) == whiteMovesFirst) before - after else after - before)
        }

    /** Average accuracy of White's (odd plies) and Black's (even plies) moves; null for a side that did not move. */
    fun accuracies(drops: List<Double>, whiteMovesFirst: Boolean = true): Pair<Double?, Double?> {
        fun avg(list: List<Double>) = if (list.isEmpty()) null else list.map(::moveAccuracy).average()
        val first = avg(drops.filterIndexed { i, _ -> i % 2 == 0 })
        val second = avg(drops.filterIndexed { i, _ -> i % 2 == 1 })
        return if (whiteMovesFirst) first to second else second to first
    }

    /** Converts a stored White-view centipawn value back to a [Score] (values near +-MATE_CP are mates). */
    fun scoreFromCp(cp: Int): Score = when {
        Score.MATE_CP - abs(cp) > MATE_DECODE_RANGE -> Score.Cp(cp)
        cp > 0 -> Score.Mate(Score.MATE_CP - cp)
        else -> Score.Mate(-Score.MATE_CP - cp)
    }

    /** Flips a score between the two sides' points of view. */
    fun negate(score: Score): Score = when (score) {
        is Score.Cp -> Score.Cp(-score.cp)
        is Score.Mate -> Score.Mate(-score.moves)
    }
}
