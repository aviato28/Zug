package app.zug.chess.core.analysis

import app.zug.chess.core.engine.Score
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisMathTest {
    @Test
    fun winPercentIsFiftyAtZeroAndSymmetric() {
        assertEquals(50.0, AnalysisMath.winPercent(0), 1e-9)
        assertEquals(100.0, AnalysisMath.winPercent(300) + AnalysisMath.winPercent(-300), 1e-9)
    }

    @Test
    fun winPercentMatchesLichessValues() {
        assertEquals(59.1, AnalysisMath.winPercent(100), 0.1)
        assertEquals(81.3, AnalysisMath.winPercent(400), 0.1)
    }

    @Test
    fun mateScoresAreCertain() {
        assertEquals(100.0, AnalysisMath.winPercent(Score.Mate(3)), 0.0)
        assertEquals(0.0, AnalysisMath.winPercent(Score.Mate(-2)), 0.0)
        assertEquals(0.0, AnalysisMath.winPercent(Score.Mate(0)), 0.0)
    }

    @Test
    fun accuracyIsHundredForNoDropAndFallsWithDrop() {
        assertEquals(100.0, AnalysisMath.moveAccuracy(0.0), 1e-3)
        assertEquals(63.6, AnalysisMath.moveAccuracy(10.0), 0.1)
        assertTrue(AnalysisMath.moveAccuracy(30.0) < AnalysisMath.moveAccuracy(10.0))
        assertEquals(0.0, AnalysisMath.moveAccuracy(500.0), 0.5)
    }

    @Test
    fun classificationThresholds() {
        assertEquals(MoveClass.Good, AnalysisMath.classify(9.99, false))
        assertEquals(MoveClass.Inaccuracy, AnalysisMath.classify(10.0, false))
        assertEquals(MoveClass.Inaccuracy, AnalysisMath.classify(19.99, false))
        assertEquals(MoveClass.Mistake, AnalysisMath.classify(20.0, false))
        assertEquals(MoveClass.Mistake, AnalysisMath.classify(29.99, false))
        assertEquals(MoveClass.Blunder, AnalysisMath.classify(30.0, false))
        assertEquals(MoveClass.Best, AnalysisMath.classify(0.0, true))
    }

    @Test
    fun moverDropsLookAtTheMoversSide() {
        // White drops from +0 to -400 (blunder), then Black improves its own position: no drop.
        val drops = AnalysisMath.moverDrops(listOf(0, -400, -400))
        assertEquals(31.5, drops[0], 0.5)
        assertEquals(0.0, drops[1], 1e-9)
        // Black moves and the evaluation swings towards White: Black's drop.
        val black = AnalysisMath.moverDrops(listOf(0, 0, 400))
        assertEquals(0.0, black[0], 1e-9)
        assertEquals(31.3, black[1], 0.1)
    }

    @Test
    fun accuraciesAreAveragedPerSide() {
        val (white, black) = AnalysisMath.accuracies(listOf(0.0, 10.0, 0.0, 10.0))
        assertEquals(100.0, white!!, 1e-3)
        assertEquals(AnalysisMath.moveAccuracy(10.0), black!!, 1e-9)
        assertEquals(null, AnalysisMath.accuracies(emptyList()).first)
    }

    @Test
    fun storedMateScoresDecode() {
        assertEquals(Score.Cp(123), AnalysisMath.scoreFromCp(123))
        assertEquals(Score.Mate(3), AnalysisMath.scoreFromCp(Score.Mate(3).toCentipawns()))
        assertEquals(Score.Mate(-2), AnalysisMath.scoreFromCp(Score.Mate(-2).toCentipawns()))
        assertEquals(Score.Mate(-4), AnalysisMath.negate(Score.Mate(4)))
    }
}
