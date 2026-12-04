package app.zug.chess.core.data.puzzles

/**
 * Scoring and difficulty progression of the 3-minute puzzle sprint: puzzles start at rating [START_RATING] and
 * the target climbs [STEP] per solve; failing keeps the difficulty. [MAX_FAILS] fails end the sprint early.
 * No ratings change.
 */
data class SprintProgress(val solved: Int = 0, val fails: Int = 0, val highestSolved: Int = 0) {
    val targetRating: Int get() = START_RATING + STEP * solved
    val isOver: Boolean get() = fails >= MAX_FAILS

    fun onSolved(puzzleRating: Int) = copy(solved = solved + 1, highestSolved = maxOf(highestSolved, puzzleRating))

    fun onFailed() = copy(fails = fails + 1)

    companion object {
        const val DURATION_MS = 180_000L
        const val START_RATING = 600
        const val STEP = 50
        const val MAX_FAILS = 3
    }
}
