package app.zug.chess.feature.learn

import androidx.compose.runtime.Immutable
import app.zug.chess.core.learn.Curriculum
import app.zug.chess.core.learn.LessonState

enum class NodeState { Done, Current, Locked }

@Immutable
data class LessonRow(val id: String, val title: String, val minutes: Int, val done: Boolean)

@Immutable
data class UnitRow(
    val id: String,
    val title: String,
    val summary: String,
    val state: NodeState,
    val doneLessons: Int,
    val totalLessons: Int,
    val lessons: List<LessonRow>,
    /** First not-done lesson of the unit (the Continue target), if any. */
    val nextLessonId: String?,
    /** Title of the unit the user has to finish first (locked units only). */
    val finishFirst: String?,
)

@Immutable
data class StageRow(
    val stage: Int,
    val title: String,
    val state: NodeState,
    val units: List<UnitRow>,
    val doneLessons: Int,
    val totalLessons: Int,
    /** Number of the stage before this one (shown as "unlocks after Stage N"). */
    val previousStage: Int?,
) {
    val progress: Float get() = if (totalLessons == 0) 0f else doneLessons.toFloat() / totalLessons
}

/**
 * Derives the map from the curriculum and progress. The current unit is the first unit (in curriculum order)
 * with a lesson not done; units before it that are done stay replayable, units after it are locked.
 * Units without lessons are treated as done.
 */
fun buildLearnMap(curriculum: Curriculum, progress: Map<String, LessonState>): List<StageRow> {
    fun isDone(lessonId: String) = progress[lessonId] == LessonState.Done
    val currentUnitId = curriculum.units.firstOrNull { u -> u.lessons.any { !isDone(it.id) } }?.id
    val currentUnitTitle = curriculum.units.firstOrNull { it.id == currentUnitId }?.title
    var reachedCurrent = false

    val stages = curriculum.stages.filter { it.units.isNotEmpty() }
    return stages.mapIndexed { index, stage ->
        val units = stage.units.map { unit ->
            val doneCount = unit.lessons.count { isDone(it.id) }
            val state = when {
                unit.id == currentUnitId -> NodeState.Current.also { reachedCurrent = true }
                reachedCurrent -> NodeState.Locked
                else -> NodeState.Done
            }
            // Units finished out of order (for example via the onboarding check-in) stay done.
            val effective = if (state == NodeState.Locked && doneCount == unit.lessons.size) NodeState.Done else state
            UnitRow(
                id = unit.id,
                title = unit.title,
                summary = unit.summary,
                state = effective,
                doneLessons = doneCount,
                totalLessons = unit.lessons.size,
                lessons = unit.lessons.map { LessonRow(it.id, it.title, it.minutes, isDone(it.id)) },
                nextLessonId = unit.lessons.firstOrNull { !isDone(it.id) }?.id,
                finishFirst = if (effective == NodeState.Locked) currentUnitTitle else null,
            )
        }
        val stageState = when {
            units.any { it.state == NodeState.Current } -> NodeState.Current
            units.all { it.state == NodeState.Done } -> NodeState.Done
            else -> NodeState.Locked
        }
        StageRow(
            stage = stage.stage,
            title = stage.title,
            state = stageState,
            units = units,
            doneLessons = units.sumOf { it.doneLessons },
            totalLessons = units.sumOf { it.totalLessons },
            previousStage = stages.getOrNull(index - 1)?.stage,
        )
    }
}
