package app.zug.chess.core.data.puzzles

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThinkFirstTest {
    @Test
    fun fortyPercentBelow1000() {
        assertEquals(0.4, ThinkFirst.probability(600.0), 1e-9)
        assertEquals(0.4, ThinkFirst.probability(1000.0), 1e-9)
    }

    @Test
    fun fadesLinearlyToTenPercentAt1400() {
        assertEquals(0.25, ThinkFirst.probability(1200.0), 1e-9)
        assertEquals(0.1, ThinkFirst.probability(1400.0), 1e-9)
        assertEquals(0.1, ThinkFirst.probability(2000.0), 1e-9)
    }

    @Test
    fun neverInSprintOrWhenDisabled() {
        val always = object : Random() {
            override fun nextBits(bitCount: Int) = 0
            override fun nextDouble() = 0.0
        }
        assertTrue(ThinkFirst.shouldPrompt(800.0, enabled = true, sprint = false, random = always))
        assertFalse(ThinkFirst.shouldPrompt(800.0, enabled = true, sprint = true, random = always))
        assertFalse(ThinkFirst.shouldPrompt(800.0, enabled = false, sprint = false, random = always))
    }

    @Test
    fun drawIsComparedAgainstProbability() {
        val high = object : Random() {
            override fun nextBits(bitCount: Int) = 0
            override fun nextDouble() = 0.5
        }
        assertFalse(ThinkFirst.shouldPrompt(800.0, enabled = true, sprint = false, random = high))
    }
}
