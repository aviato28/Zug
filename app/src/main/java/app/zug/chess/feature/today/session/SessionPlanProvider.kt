package app.zug.chess.feature.today.session

import app.zug.chess.core.data.puzzles.PuzzleRepository
import app.zug.chess.core.data.review.ReviewRepository
import app.zug.chess.core.learn.CurriculumRepository
import app.zug.chess.core.learn.LessonState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Gathers what [SessionPlanner] needs from the repositories. Used by Today (display) and the session runner. */
@Singleton
class SessionPlanProvider @Inject constructor(
    private val curriculum: CurriculumRepository,
    private val reviews: ReviewRepository,
    private val puzzles: PuzzleRepository,
) {
    /** The next lesson with its unit's drill themes, or null when every lesson is done (or none exist). */
    suspend fun nextLesson(): PlannedLesson? = withContext(Dispatchers.IO) {
        val lesson = curriculum.nextLesson() ?: return@withContext null
        val unit = curriculum.unitOf(lesson.id)
        val progress = curriculum.observeProgress().first()
        val done = unit.lessons.count { progress[it.id] == LessonState.Done }
        PlannedLesson(lesson.id, lesson.title, unit.title, unit.drillThemes, done, unit.lessons.size)
    }

    fun build(quick: Boolean, dueCount: Int, next: PlannedLesson?): SessionPlan =
        SessionPlanner.build(quick, dueCount, next, puzzles.isAvailable)

    /** A fresh plan from the current database state. */
    suspend fun plan(quick: Boolean): SessionPlan = build(quick, reviews.dueCount().first(), nextLesson())
}
