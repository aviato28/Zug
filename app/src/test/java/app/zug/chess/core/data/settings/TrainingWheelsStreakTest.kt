package app.zug.chess.core.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingWheelsStreakTest {
    @Test
    fun tenCleanGamesTurnWheelsOff() {
        var streak = 0
        repeat(9) {
            val u = TrainingWheelsStreak.next(streak, hungPiece = false)
            assertFalse(u.turnOff)
            streak = u.streak
        }
        assertEquals(9, streak)
        assertTrue(TrainingWheelsStreak.next(streak, hungPiece = false).turnOff)
    }

    @Test
    fun hungPieceResetsTheStreak() {
        val u = TrainingWheelsStreak.next(9, hungPiece = true)
        assertEquals(0, u.streak)
        assertFalse(u.turnOff)
    }

    @Test
    fun eligibility() {
        assertTrue(TrainingWheelsStreak.isEligible(4, rated = false, fromSetupPosition = false))
        assertFalse(TrainingWheelsStreak.isEligible(3, rated = false, fromSetupPosition = false))
        assertFalse(TrainingWheelsStreak.isEligible(5, rated = true, fromSetupPosition = false))
        assertFalse(TrainingWheelsStreak.isEligible(5, rated = false, fromSetupPosition = true))
    }
}
