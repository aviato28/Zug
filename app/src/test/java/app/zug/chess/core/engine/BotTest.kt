package app.zug.chess.core.engine

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BotTest {
    private fun line(rank: Int, cp: Int, move: String) = PvLine(rank, 3, Score.Cp(cp), listOf(move))

    /** Best move is a free capture (+300); the rest are quiet or bad. */
    private val lines = listOf(
        line(1, 300, "e4d5"),
        line(2, 0, "g1f3"),
        line(3, -20, "d2d4"),
        line(4, -400, "d1h5"),
        line(5, -900, "a2a3"),
    )

    private fun counts(level: BotLevel, n: Int = 4000, seed: Int = 1): Map<String, Int> {
        val params = BotTuning.noiseParams(level)
        val random = Random(seed)
        return (1..n).mapNotNull { BotMoveSelector.select(lines, params, random)?.bestMoveUci }
            .groupingBy { it }.eachCount()
    }

    @Test
    fun ratingLabelsMatchSpec() {
        val expected = listOf(400, 600, 800, 1000, 1200, 1400, 1600, 1800, 2100, 2400)
        assertEquals(expected, BotLevel.entries.map { it.rating })
        assertEquals((1..10).toList(), BotLevel.entries.map { it.level })
        assertEquals("~400", BotLevel.L1.label)
        assertEquals(BotLevel.L1, BotLevel.fromLevel(0))
        assertEquals(BotLevel.L10, BotLevel.fromLevel(99))
        assertEquals(BotLevel.L7, BotLevel.fromLevel(7))
    }

    @Test
    fun levelsOneToFiveUseNoiseOthersUseElo() {
        assertTrue(BotLevel.entries.filter { it.usesCandidateNoise }.map { it.level } == (1..5).toList())
    }

    @Test
    fun eloIsClampedToEngineMinimum() {
        assertEquals(1400, BotTuning.uciElo(BotLevel.L6))
        assertEquals(2400, BotTuning.uciElo(BotLevel.L10))
        assertTrue(BotLevel.entries.filter { !it.usesCandidateNoise }.all { BotTuning.uciElo(it) >= 1320 })
    }

    @Test
    fun noiseParamsAreMonotonic() {
        val ps = (1..5).map { BotTuning.noiseParams(BotLevel.fromLevel(it)) }
        ps.forEach { assertTrue(it.multiPv in 5..8) }
        for (i in 0 until 4) {
            assertTrue(ps[i].blunderProbability > ps[i + 1].blunderProbability)
            assertTrue(ps[i].temperatureCp > ps[i + 1].temperatureCp)
            assertTrue(ps[i].depth <= ps[i + 1].depth)
        }
    }

    @Test
    fun selectReturnsNullWithoutCandidates() {
        val p = BotTuning.noiseParams(BotLevel.L1)
        assertNull(BotMoveSelector.select(emptyList(), p, Random(1)))
        assertNull(BotMoveSelector.select(listOf(PvLine(1, 1, Score.Cp(0), emptyList())), p, Random(1)))
    }

    @Test
    fun singleCandidateIsChosen() {
        val p = BotTuning.noiseParams(BotLevel.L1)
        assertEquals("e2e4", BotMoveSelector.select(listOf(line(1, 0, "e2e4")), p, Random(1))!!.bestMoveUci)
    }

    @Test
    fun levelOneBlundersOftenButStillTakesFreeMaterial() {
        val c = counts(BotLevel.L1)
        val n = c.values.sum().toDouble()
        val takes = (c["e4d5"] ?: 0) / n
        val clearlyBad = ((c["d1h5"] ?: 0) + (c["a2a3"] ?: 0)) / n
        assertTrue("takes free piece sometimes: $takes", takes in 0.25..0.6)
        assertTrue("blunders sometimes: $clearlyBad", clearlyBad > 0.15)
    }

    @Test
    fun higherLevelsPickTheBestMoreOftenAndBlunderLess() {
        val bestShare = (1..5).map { (counts(BotLevel.fromLevel(it))["e4d5"] ?: 0) }
        val badShare = (1..5).map { l ->
            val c = counts(BotLevel.fromLevel(l))
            (c["d1h5"] ?: 0) + (c["a2a3"] ?: 0)
        }
        for (i in 0 until 4) {
            assertTrue("best $bestShare", bestShare[i] < bestShare[i + 1])
            assertTrue("bad $badShare", badShare[i] > badShare[i + 1])
        }
    }

    @Test
    fun blunderPicksOnlyClearlyWorseCandidates() {
        val p = BotTuning.noiseParams(BotLevel.L1).copy(blunderProbability = 1.0)
        val random = Random(7)
        repeat(200) {
            val m = BotMoveSelector.select(lines, p, random)!!
            assertTrue(300 - m.score.toCentipawns() >= p.blunderMinLossCp)
        }
    }

    @Test
    fun noBlunderWhenNoCandidateIsClearlyWorse() {
        val close = listOf(line(1, 10, "a2a3"), line(2, 0, "b2b3"))
        val p = BotTuning.noiseParams(BotLevel.L1).copy(blunderProbability = 1.0)
        val random = Random(3)
        repeat(50) { assertTrue(BotMoveSelector.select(close, p, random) != null) }
    }

    @Test
    fun zeroBlunderAndLowTemperatureAlmostAlwaysBest() {
        val p = NoiseParams(multiPv = 5, depth = 4, temperatureCp = 5, blunderProbability = 0.0, blunderMinLossCp = 100)
        val random = Random(5)
        repeat(200) { assertEquals("e4d5", BotMoveSelector.select(lines, p, random)!!.bestMoveUci) }
    }

    @Test
    fun mateScoresDoNotBreakWeighting() {
        val ls = listOf(
            PvLine(1, 5, Score.Mate(1), listOf("d1h5")),
            line(2, 0, "a2a3"),
            PvLine(3, 5, Score.Mate(-1), listOf("b2b3")),
        )
        val p = BotTuning.noiseParams(BotLevel.L5).copy(blunderProbability = 0.0)
        val random = Random(9)
        repeat(100) { assertEquals("d1h5", BotMoveSelector.select(ls, p, random)!!.bestMoveUci) }
    }

    @Test
    fun selectIsDeterministicForSeed() {
        val p = BotTuning.noiseParams(BotLevel.L2)
        val a = (1..20).map { BotMoveSelector.select(lines, p, Random(11))!!.bestMoveUci }
        assertEquals(1, a.toSet().size)
    }

    @Test
    fun thinkTimeRanges() {
        val random = Random(42)
        repeat(500) {
            assertTrue(BotThinkTime.next(random, false) in 500L..2000L)
            assertTrue(BotThinkTime.next(random, true) in 300L..800L)
        }
    }

    @Test
    fun botReturnsNullWhenEngineMissing() = kotlinx.coroutines.test.runTest {
        val engine = EngineService(binary = { null }, dispatcher = kotlinx.coroutines.Dispatchers.Unconfined)
        val bot = Bot(engine, Random(1), { 0L }, { error("must not sleep") })
        assertTrue(!bot.isAvailable)
        assertNull(bot.chooseMove("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", BotLevel.L3))
        assertNull(bot.chooseMove("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", BotLevel.L8))
    }
}
