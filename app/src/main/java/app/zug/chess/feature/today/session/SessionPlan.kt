package app.zug.chess.feature.today.session

/** One block of the daily session. */
sealed interface SessionBlock {
    /** Due spaced-repetition items, at most [count]. */
    data class Review(val count: Int) : SessionBlock

    /** The next lesson of the curriculum. */
    data class Lesson(val lessonId: String, val lessonTitle: String, val unitTitle: String) : SessionBlock

    /** [count] puzzles rotating through [themes] (Lichess keys); rated puzzles when [themes] is empty. */
    data class Drill(val count: Int, val themes: List<String>) : SessionBlock
}

/** The block kinds, for labels and the interstitial. */
enum class BlockKind { Review, Lesson, Drill }

val SessionBlock.kind: BlockKind
    get() = when (this) {
        is SessionBlock.Review -> BlockKind.Review
        is SessionBlock.Lesson -> BlockKind.Lesson
        is SessionBlock.Drill -> BlockKind.Drill
    }

data class SessionPlan(val quick: Boolean, val blocks: List<SessionBlock>) {
    val isEmpty: Boolean get() = blocks.isEmpty()
}

/** What the planner needs to know about the next lesson. */
data class PlannedLesson(
    val lessonId: String,
    val lessonTitle: String,
    val unitTitle: String,
    val drillThemes: List<String>,
    /** Lessons of the unit already done, and the unit's total, for the progress bar. */
    val unitDone: Int = 0,
    val unitTotal: Int = 0,
)

/** Builds the daily session (spec 1.2). Pure so it is unit-testable. */
object SessionPlanner {
    const val REVIEW_CAP_FULL = 10
    const val REVIEW_CAP_QUICK = 4
    const val DRILL_FULL = 12
    const val DRILL_QUICK = 6

    /**
     * Review: due items capped at 10 (4 for Quick 10), left out when nothing is due. Lesson: [next], left out in
     * Quick 10 or when the curriculum is finished. Drill: puzzles on the current unit's themes (rated puzzles when
     * it has none or all lessons are done), left out when [puzzlesAvailable] is false.
     */
    fun build(quick: Boolean, dueCount: Int, next: PlannedLesson?, puzzlesAvailable: Boolean = true): SessionPlan {
        val blocks = buildList {
            val reviewCount = minOf(dueCount, if (quick) REVIEW_CAP_QUICK else REVIEW_CAP_FULL)
            if (reviewCount > 0) add(SessionBlock.Review(reviewCount))
            if (!quick && next != null) add(SessionBlock.Lesson(next.lessonId, next.lessonTitle, next.unitTitle))
            if (puzzlesAvailable) add(SessionBlock.Drill(if (quick) DRILL_QUICK else DRILL_FULL, next?.drillThemes.orEmpty()))
        }
        return SessionPlan(quick, blocks)
    }
}
