package app.zug.chess.feature.onboarding

import app.zug.chess.core.learn.CheckinQuestion

/** Works out which units the check-in passed. Pure so it is unit-testable. */
object CheckinScoring {
    /**
     * Units for which every question was answered without help: the question's index must be in [scored] (it was
     * answered) and not in [helped] (a wrong answer, a hint-level miss or a shown solution). Units appear in the
     * order of their first question.
     */
    fun passedUnits(questions: List<CheckinQuestion>, scored: Set<Int>, helped: Set<Int>): List<String> =
        questions.withIndex()
            .groupBy({ it.value.unit }, { it.index })
            .filterValues { indices -> indices.all { it in scored && it !in helped } }
            .keys
            .toList()

    /** Units that had questions but were not passed. */
    fun missedUnits(questions: List<CheckinQuestion>, passed: List<String>): List<String> =
        questions.map { it.unit }.distinct().filter { it !in passed }
}
