package app.zug.chess.feature.onboarding

import app.zug.chess.core.learn.CheckinQuestion
import app.zug.chess.core.learn.TextStep
import org.junit.Assert.assertEquals
import org.junit.Test

class CheckinScoringTest {
    private val qs = listOf("a", "a", "b", "c").map { CheckinQuestion(it, TextStep("x")) }

    @Test fun unitPassesWhenAllItsQuestionsAreClean() {
        assertEquals(listOf("a", "b", "c"), CheckinScoring.passedUnits(qs, setOf(0, 1, 2, 3), emptySet()))
    }

    @Test fun oneHelpedQuestionFailsTheUnit() {
        assertEquals(listOf("b", "c"), CheckinScoring.passedUnits(qs, setOf(0, 1, 2, 3), setOf(1)))
    }

    @Test fun unansweredQuestionFailsTheUnit() {
        assertEquals(listOf("a", "c"), CheckinScoring.passedUnits(qs, setOf(0, 1, 3), emptySet()))
    }

    @Test fun missedUnits() {
        assertEquals(listOf("a"), CheckinScoring.missedUnits(qs, listOf("b", "c")))
    }
}
