package app.zug.chess.core.data.ratings

import app.zug.chess.core.data.db.RatingState
import app.zug.chess.core.data.db.RatingStateDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeRatingDao : RatingStateDao {
    val rows = MutableStateFlow<Map<String, RatingState>>(emptyMap())
    override suspend fun upsert(rating: RatingState) { rows.value = rows.value + (rating.kind to rating) }
    override suspend fun get(kind: String): RatingState? = rows.value[kind]
    override fun observe(kind: String): Flow<RatingState?> = rows.map { it[kind] }
}

class RatingRepositoryTest {
    private val dao = FakeRatingDao()
    private val repo = RatingRepository(dao)

    @Test
    fun startsAt800WithRd350() = runTest {
        val s = repo.observe(RatingKind.PUZZLE).first()
        assertEquals(800.0, s.rating, 0.0)
        assertEquals(350.0, s.rd, 0.0)
        assertEquals(800.0, repo.observe(RatingKind.PLAY).first().rating, 0.0)
    }

    @Test
    fun solvingRaisesPuzzleRatingAndPersists() = runTest {
        val next = repo.recordPuzzle(900, 80, solved = true)
        assertTrue(next.rating > 800.0)
        assertTrue(next.rd < 350.0)
        assertEquals(next, dao.get(RatingKind.PUZZLE))
        assertEquals(next, repo.observe(RatingKind.PUZZLE).first())
    }

    @Test
    fun failingLowersPuzzleRating() = runTest {
        assertTrue(repo.recordPuzzle(800, 80, solved = false).rating < 800.0)
    }

    @Test
    fun puzzleAndPlayRatingsAreIndependent() = runTest {
        repo.recordPuzzle(1500, 80, solved = true)
        assertEquals(800.0, repo.current(RatingKind.PLAY).rating, 0.0)
    }

    @Test
    fun winningVsEqualBotAsNewPlayerGainsTwenty() = runTest {
        // Equal rating: expected score 0.5; new player K = 40 -> +20.
        val next = repo.recordGame(botRating = 800, score = 1.0)
        assertEquals(820.0, next.rating, 0.001)
        assertTrue(next.rd < 350.0)
    }

    @Test
    fun drawAgainstWeakerBotLowersRating() = runTest {
        assertTrue(repo.recordGame(botRating = 400, score = 0.5).rating < 800.0)
    }

    @Test
    fun kFactorShrinksAsGamesAccumulate() = runTest {
        val first = repo.recordGame(800, 1.0).rating - 800.0
        repeat(30) { repo.recordGame(repo.current(RatingKind.PLAY).rating.toInt(), 0.5) }
        val before = repo.current(RatingKind.PLAY).rating
        val later = repo.recordGame(before.toInt(), 1.0).rating - before
        assertTrue(later < first)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsScoreOutOfRange() = runTest { repo.recordGame(800, 2.0) }
}
