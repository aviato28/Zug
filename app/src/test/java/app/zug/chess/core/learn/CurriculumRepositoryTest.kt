package app.zug.chess.core.learn

import app.zug.chess.core.data.db.LessonProgress
import app.zug.chess.core.data.db.LessonProgressDao
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeLessonDao : LessonProgressDao {
    val rows = MutableStateFlow<Map<String, LessonProgress>>(emptyMap())
    override suspend fun upsert(progress: LessonProgress) { rows.value = rows.value + (progress.lessonId to progress) }
    override suspend fun get(lessonId: String) = rows.value[lessonId]
    override fun observeAll(): Flow<List<LessonProgress>> = rows.map { it.values.toList() }
}

class CurriculumRepositoryTest {
    private val dir = File(checkNotNull(javaClass.getResource("/lessons/curriculum.json")).toURI()).parentFile
    private val dao = FakeLessonDao()
    private val repo = CurriculumRepository(FileLessonSource(dir), dao)

    @Test
    fun loadsFixtureAndSkipsMissingUnit() {
        val c = repo.curriculum()
        assertEquals(1, c.stages.size)
        assertEquals(listOf("fixture-mates"), c.units.map { it.id })
        assertEquals(2, c.lessons.size)
        val back = repo.lesson("fixture-mates-back-rank")
        assertNotNull(back)
        assertEquals(5, back!!.steps.size)
        assertTrue(back.steps[1] is DemoStep)
        assertTrue(back.steps[2] is MoveStep)
        assertTrue(back.steps[4] is QuizStep)
        assertEquals("fixture-mates", repo.unitOf("fixture-mates-opening").id)
        assertNull(repo.lesson("nope"))
        assertNull(repo.unit("ghost-unit"))
    }

    @Test
    fun missingCurriculumGivesEmpty() {
        val empty = CurriculumRepository(FileLessonSource(File(dir, "does-not-exist")), dao)
        assertTrue(empty.curriculum().stages.isEmpty())
    }

    @Test
    fun nextLessonFollowsOrderAndProgress() = runTest {
        assertEquals("fixture-mates-back-rank", repo.nextLesson()?.id)
        repo.markDone("fixture-mates-back-rank")
        assertEquals(LessonState.Done, repo.observeProgress().first()["fixture-mates-back-rank"])
        assertEquals("fixture-mates-opening", repo.nextLesson()?.id)
        repo.markDone("fixture-mates-opening")
        assertNull(repo.nextLesson())
    }

    @Test
    fun markUnitDoneMarksAllLessons() = runTest {
        repo.markUnitDone("fixture-mates")
        val progress = repo.observeProgress().first()
        assertEquals(setOf("fixture-mates-back-rank", "fixture-mates-opening"), progress.keys)
        assertTrue(progress.values.all { it == LessonState.Done })
    }

    @Test
    fun fixtureIsValidAndValidatorCatchesProblems() {
        val unit = repo.unit("fixture-mates")!!
        assertEquals(emptyList<String>(), LessonValidator.validateUnit(unit, HashSet()))

        val bad = unit.copy(
            lessons = listOf(
                Lesson(
                    "bad-one", "Bad", 3,
                    listOf(
                        MoveStep(fen = "7k/8/5K2/8/8/8/8/6Q1 w - - 0 1", line = listOf("g1a1"), success = "That is mate.", text = "x"),
                        MoveStep(fen = "bogus", line = listOf("e2e4"), text = "x"),
                        QuizStep(question = "q", options = listOf("a", "b"), answer = 2),
                    ),
                ),
            ),
        )
        val errors = LessonValidator.validateUnit(bad, HashSet())
        assertTrue(errors.any { "does not end in checkmate" in it })
        assertTrue(errors.any { "invalid FEN" in it })
        assertTrue(errors.any { "answer index" in it })
    }
}
