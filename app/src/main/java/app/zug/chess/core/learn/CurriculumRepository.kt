package app.zug.chess.core.learn

import app.zug.chess.core.data.db.LessonProgress
import app.zug.chess.core.data.db.LessonProgressDao
import java.util.logging.Logger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** Loads the curriculum from lesson JSON and keeps per-lesson progress in the LessonProgress table. */
@Singleton
class CurriculumRepository @Inject constructor(
    private val source: LessonSource,
    private val dao: LessonProgressDao,
) {
    private val log = Logger.getLogger("CurriculumRepository")
    private val cached: Curriculum by lazy { load() }
    private val lessonsById: Map<String, Pair<Lesson, LearnUnit>> by lazy {
        buildMap { cached.units.forEach { u -> u.lessons.forEach { put(it.id, it to u) } } }
    }

    /** Parsed and cached. Blocking file read on first call: call off the main thread. */
    fun curriculum(): Curriculum = cached

    fun lesson(id: String): Lesson? = lessonsById[id]?.first

    fun unit(id: String): LearnUnit? = cached.units.firstOrNull { it.id == id }

    /** The unit a lesson belongs to; throws for an unknown lesson id (use [lesson] first). */
    fun unitOf(lessonId: String): LearnUnit =
        lessonsById[lessonId]?.second ?: error("Unknown lesson: $lessonId")

    /** Lessons with a progress row; others are [LessonState.NotStarted]. */
    fun observeProgress(): Flow<Map<String, LessonState>> = dao.observeAll().map { rows ->
        rows.associate { it.lessonId to it.state.toLessonState() }
    }

    suspend fun markDone(lessonId: String) {
        if (lessonId in lessonsById) {
            dao.upsert(LessonProgress(lessonId, DONE, System.currentTimeMillis()))
        }
    }

    suspend fun markUnitDone(unitId: String) {
        val unit = unit(unitId) ?: return
        val done = doneIds()
        val now = System.currentTimeMillis()
        unit.lessons.filter { it.id !in done }.forEach { dao.upsert(LessonProgress(it.id, DONE, now)) }
    }

    /** First not-done lesson in curriculum order, or null when everything is done. */
    suspend fun nextLesson(): Lesson? {
        val done = doneIds()
        return cached.lessons.firstOrNull { it.id !in done }
    }

    /** Onboarding check-in, or null when the file is missing or unreadable. */
    fun checkin(): CheckinFile? = source.read("checkin.json")?.let {
        runCatching { json.decodeFromString<CheckinFile>(it) }
            .onFailure { e -> log.warning("checkin.json unreadable: ${e.message}") }
            .getOrNull()
    }

    private suspend fun doneIds(): Set<String> =
        dao.observeAll().first().filter { it.state == DONE }.map { it.lessonId }.toSet()

    private fun load(): Curriculum {
        val text = source.read("curriculum.json")
        if (text == null) {
            log.warning("curriculum.json not found; no lessons available")
            return Curriculum(emptyList())
        }
        val file = runCatching { json.decodeFromString<CurriculumFile>(text) }.getOrElse {
            log.warning("curriculum.json unreadable: ${it.message}")
            return Curriculum(emptyList())
        }
        val seenLessons = HashSet<String>()
        val stages = file.stages.map { stage ->
            val units = stage.units.mapNotNull { unitId ->
                val raw = source.read("s${stage.stage}/$unitId.json")
                if (raw == null) {
                    log.info("Unit '$unitId' (stage ${stage.stage}) listed in curriculum but file missing; skipped")
                    return@mapNotNull null
                }
                val unit = runCatching { json.decodeFromString<LearnUnit>(raw) }.getOrElse {
                    log.warning("Unit '$unitId' unreadable, skipped: ${it.message}")
                    return@mapNotNull null
                }
                unit.copy(lessons = unit.lessons.filter { seenLessons.add(it.id) })
            }
            Stage(stage.stage, stage.title, units)
        }
        return Curriculum(stages)
    }

    private fun String.toLessonState() =
        if (this == DONE) LessonState.Done else LessonState.NotStarted

    companion object {
        /** Stored in LessonProgress.state; matches the database LessonState.Completed name. */
        private const val DONE = "Completed"

        val json = Json { ignoreUnknownKeys = true }
    }
}
