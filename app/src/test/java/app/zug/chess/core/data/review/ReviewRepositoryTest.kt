package app.zug.chess.core.data.review

import app.zug.chess.core.data.db.PersonalPuzzle
import app.zug.chess.core.data.db.PersonalPuzzleDao
import app.zug.chess.core.data.db.ReviewItem
import app.zug.chess.core.data.db.ReviewItemDao
import app.zug.chess.core.data.puzzles.PuzzleOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

private class FakeReviewDao : ReviewItemDao {
    val items = MutableStateFlow<Map<String, ReviewItem>>(emptyMap())
    override suspend fun upsert(item: ReviewItem) { items.value = items.value + (item.id to item) }
    override suspend fun get(id: String) = items.value[id]
    override suspend fun due(now: Long, limit: Int) =
        items.value.values.filter { it.dueAt <= now }.sortedBy { it.dueAt }.take(limit)
    override suspend fun refIds(type: String) = items.value.values.filter { it.type == type }.map { it.refId }
    override fun observeDueCount(now: Long): Flow<Int> = items.map { m -> m.values.count { it.dueAt <= now } }
}

private class FakePersonalDao : PersonalPuzzleDao {
    val rows = MutableStateFlow<List<PersonalPuzzle>>(emptyList())
    override suspend fun insert(puzzle: PersonalPuzzle): Long {
        val id = rows.value.size + 1L
        rows.value = rows.value + puzzle.copy(id = id)
        return id
    }
    override suspend fun get(id: Long) = rows.value.firstOrNull { it.id == id }
    override fun observeAll(): Flow<List<PersonalPuzzle>> = rows
}

class ReviewRepositoryTest {
    private var now = 1_000_000L
    private val dao = FakeReviewDao()
    private val personal = FakePersonalDao()
    private val repo = ReviewRepository(dao, personal) { now }

    private suspend fun addPersonal() =
        personal.insert(PersonalPuzzle(gameId = 1, ply = 3, fen = "x", solutionUci = "e2e4"))

    @Test
    fun failedPuzzleEntersQueueAndComesDueAfterTenMinutes() = runTest {
        val item = repo.addPuzzleForReview("abc")
        assertEquals("puzzle:abc", item.id)
        assertEquals(ReviewType.PUZZLE, item.type)
        assertEquals("abc", item.refId)
        assertEquals(emptyList<ReviewItem>(), repo.dueItems(now))
        now += Sm2.RELEARN_DELAY_MS
        assertEquals(listOf("puzzle:abc"), repo.dueItems(now).map { it.id })
    }

    @Test
    fun failingAnAlreadyQueuedPuzzleCountsALapse() = runTest {
        repo.addPuzzleForReview("abc")
        repo.grade("puzzle:abc", Sm2.Grade.Good, now)
        val again = repo.addPuzzleForReview("abc")
        assertEquals(1, again.lapses)
        assertEquals(0, again.intervalDays)
    }

    @Test
    fun solvedReviewItemsGraduateWithGrowingIntervals() = runTest {
        repo.addPuzzleForReview("abc")
        val intervals = ArrayList<Int>()
        repeat(4) {
            now += 400 * Sm2.DAY_MS
            intervals += repo.grade("puzzle:abc", PuzzleOutcome.SolvedClean, timeMs = 20_000, now = now)!!.intervalDays
        }
        assertEquals(listOf(1, 3, 8, 20), intervals)
    }

    @Test
    fun gradeUnknownItemReturnsNull() = runTest {
        assertNull(repo.grade("nope", Sm2.Grade.Good))
    }

    @Test
    fun personalPuzzlesGetReviewItemsLazily() = runTest {
        val id = addPersonal()
        val due = repo.dueItems(now)
        assertEquals(listOf("personal:$id"), due.map { it.id })
        assertEquals(ReviewType.PERSONAL_PUZZLE, due[0].type)
        assertEquals(id.toString(), due[0].refId)
        // A second call creates no duplicate and keeps progress.
        repo.grade("personal:$id", Sm2.Grade.Good, now)
        assertEquals(emptyList<ReviewItem>(), repo.dueItems(now))
        assertEquals(1, dao.items.value.size)
    }

    @Test
    fun addPersonalPuzzleIsIdempotent() = runTest {
        val a = repo.addPersonalPuzzle(7)
        repo.grade(a.id, Sm2.Grade.Good, now)
        assertEquals(1, repo.addPersonalPuzzle(7).intervalDays)
    }

    @Test
    fun dueItemsRespectLimitAndOrder() = runTest {
        repeat(3) { dao.upsert(ReviewItem("i$it", ReviewType.PUZZLE, "p$it", dueAt = now - it * 1000L)) }
        assertEquals(listOf("i2", "i1"), repo.dueItems(now, limit = 2).map { it.id })
    }

    @Test
    fun dueCountFlowCountsDueItemsIncludingUnsyncedPersonalPuzzles() = runTest {
        dao.upsert(ReviewItem("a", ReviewType.PUZZLE, "a", dueAt = now - 1))
        dao.upsert(ReviewItem("b", ReviewType.PUZZLE, "b", dueAt = now + Sm2.DAY_MS))
        addPersonal()
        assertEquals(2, repo.dueCount().first())
        assertNotNull(dao.get("personal:1"))
    }
}
