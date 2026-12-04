package app.zug.chess.core.data.puzzles

import app.zug.chess.core.data.db.PuzzleAttempt
import app.zug.chess.core.data.db.PuzzleAttemptDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeSource(
    private val rows: List<PuzzleRow>,
    override val isAvailable: Boolean = true,
) : PuzzleSource {
    /** Every [random] call as (min, max, theme, exclude). */
    val calls = mutableListOf<List<Any?>>()

    override suspend fun byId(id: String) = rows.firstOrNull { it.id == id }

    override suspend fun random(minRating: Int, maxRating: Int, theme: String?, exclude: Set<String>): PuzzleRow? {
        calls += listOf(minRating, maxRating, theme, exclude)
        return rows.filter { it.rating in minRating..maxRating && it.id !in exclude && (theme == null || theme in it.themes.split(' ')) }
            .minByOrNull { it.id }
    }

    override suspend fun themeCounts() =
        rows.flatMap { it.themes.split(' ') }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }

    override suspend fun count() = rows.size
}

private class FakeAttempts(private val recent: List<String> = emptyList()) : PuzzleAttemptDao {
    override suspend fun insert(attempt: PuzzleAttempt) = 0L
    override fun observeRecent(limit: Int): Flow<List<PuzzleAttempt>> = emptyFlow()
    override suspend fun forPuzzle(puzzleId: String) = emptyList<PuzzleAttempt>()
    override suspend fun recentPuzzleIds(limit: Int) = recent.take(limit)
    override fun observeSolvedSince(since: Long): Flow<Int> = emptyFlow()
    override suspend fun since(since: Long, limit: Int) = emptyList<PuzzleAttempt>()
    override fun observeCountSince(since: Long): Flow<Int> = emptyFlow()
}

private fun row(id: String, rating: Int, themes: String = "fork short") =
    PUZZLE_00008.copy(id = id, rating = rating, themes = themes)

class PuzzleRepositoryTest {
    private val rows = listOf(row("a", 800), row("b", 850, "pin short"), row("c", 1500), row("d", 2200, "mateIn2 mate"))

    private fun repo(source: PuzzleSource = FakeSource(rows), recent: List<String> = emptyList()) =
        PuzzleRepository(source, FakeAttempts(recent))

    @Test
    fun picksWithinOneHundredOfTarget() = runTest {
        val p = repo().next(targetRating = 820)!!
        assertTrue(p.rating in 720..920)
    }

    @Test
    fun widensTheRangeWhenNothingIsClose() = runTest {
        val source = FakeSource(rows)
        val p = repo(source).next(targetRating = 1900)!!
        assertEquals("c", p.id) // 1500 is within +-800 of 1900
        assertTrue(source.calls.size > 1)
    }

    @Test
    fun eventuallyReturnsAnyPuzzleForAFarTarget() = runTest {
        assertNotNull(repo().next(targetRating = 3000))
    }

    @Test
    fun filtersByTheme() = runTest {
        assertEquals("b", repo().next(800, theme = "pin")!!.id)
        assertEquals("d", repo().next(800, theme = "mateIn2")!!.id)
        assertNull(repo().next(800, theme = "doesNotExist"))
    }

    @Test
    fun excludesGivenAndRecentlyAttemptedPuzzles() = runTest {
        assertEquals("b", repo().next(800, excludeIds = setOf("a"))!!.id)
        assertEquals("b", repo(recent = listOf("a")).next(800)!!.id)
    }

    @Test
    fun dropsExclusionWhenItWouldLeaveNothing() = runTest {
        val only = repo(FakeSource(listOf(row("a", 800))), recent = listOf("a"))
        assertEquals("a", only.next(800)!!.id)
    }

    @Test
    fun unavailableDatabaseDoesNotCrash() = runTest {
        val r = repo(FakeSource(emptyList(), isAvailable = false))
        assertFalse(r.isAvailable)
        assertNull(r.next(800))
        assertNull(r.byId("a"))
        assertEquals(0, r.count())
        assertTrue(r.themes().isEmpty())
    }

    @Test
    fun byIdParsesAndCountsAndThemes() = runTest {
        val r = repo()
        assertEquals("f2g3", r.byId("a")!!.setupMove!!.uci)
        assertNull(r.byId("zzz"))
        assertEquals(4, r.count())
        val fork = r.themes().first { it.key == "fork" }
        assertEquals("Fork", fork.name)
        assertEquals(2, fork.count)
    }
}
