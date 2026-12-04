package app.zug.chess.core.learn

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Models for the lesson JSON in `assets/lessons` (see `docs/lesson-format.md`). Moves are UCI. */

/** `curriculum.json`: stages in order, each listing unit ids. */
@Serializable
data class CurriculumFile(val stages: List<StageFile>)

@Serializable
data class StageFile(val stage: Int, val title: String, val units: List<String>)

/** `s<stage>/<unit-id>.json`. Named LearnUnit to avoid shadowing kotlin.Unit. */
@Serializable
data class LearnUnit(
    val id: String,
    val stage: Int,
    val title: String,
    val summary: String = "",
    val drillThemes: List<String> = emptyList(),
    val lessons: List<Lesson>,
)

@Serializable
data class Lesson(
    val id: String,
    val title: String,
    val minutes: Int = 5,
    val steps: List<Step>,
)

/** A lesson step; the JSON `type` field selects the subclass. */
@Serializable
sealed class Step {
    abstract val text: String

    /** Board orientation, `"white"` / `"black"`; null = the side to move. */
    abstract val orientation: String?
}

@Serializable
@SerialName("text")
data class TextStep(
    override val text: String,
    override val orientation: String? = null,
) : Step()

@Serializable
@SerialName("demo")
data class DemoStep(
    val fen: String,
    val moves: List<String> = emptyList(),
    /** `[from, to]` square pairs. */
    val arrows: List<List<String>> = emptyList(),
    val highlights: List<String> = emptyList(),
    override val text: String,
    override val orientation: String? = null,
) : Step()

@Serializable
@SerialName("move")
data class MoveStep(
    val fen: String,
    /** User move, reply, user move, ... */
    val line: List<String>,
    /** Alternative first moves that are equally correct. */
    val accept: List<String> = emptyList(),
    val hint: String = "",
    val success: String = "",
    override val text: String,
    override val orientation: String? = null,
) : Step()

@Serializable
@SerialName("quiz")
data class QuizStep(
    val fen: String? = null,
    val question: String,
    val options: List<String>,
    val answer: Int,
    val explain: String = "",
    override val text: String = "",
    override val orientation: String? = null,
) : Step()

/** `checkin.json`: onboarding questions, each tied to a unit. */
@Serializable
data class CheckinFile(val questions: List<CheckinQuestion>)

@Serializable
data class CheckinQuestion(val unit: String, val step: Step)

/** Resolved curriculum: stages with their loaded units (units whose file is missing are left out). */
data class Curriculum(val stages: List<Stage>) {
    val units: List<LearnUnit> get() = stages.flatMap { it.units }
    val lessons: List<Lesson> get() = units.flatMap { it.lessons }
}

data class Stage(val stage: Int, val title: String, val units: List<LearnUnit>)

enum class LessonState { NotStarted, Done }
