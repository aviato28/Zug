package app.zug.chess.core.data.games

import app.zug.chess.core.data.db.Game
import app.zug.chess.core.data.db.GameDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** In-memory [GameDao] that mimics Room's auto-generated ids and newest-first ordering. */
private class FakeGameDao : GameDao {
    private val rows = MutableStateFlow<List<Game>>(emptyList())
    private var nextId = 1L

    override suspend fun insert(game: Game): Long {
        val id = nextId++
        rows.value = rows.value + game.copy(id = id)
        return id
    }

    override suspend fun update(game: Game) {
        rows.value = rows.value.map { if (it.id == game.id) game else it }
    }

    override suspend fun get(id: Long): Game? = rows.value.firstOrNull { it.id == id }

    override fun observeAll(): Flow<List<Game>> = rows.map { list -> list.sortedByDescending { it.playedAt } }

    override suspend fun markAnalysed(id: Long) {
        rows.value = rows.value.map { if (it.id == id) it.copy(analysed = true) else it }
    }

    override suspend fun delete(id: Long) {
        rows.value = rows.value.filterNot { it.id == id }
    }

    fun all(): List<Game> = rows.value
}

class GameRepositoryTest {
    private val dao = FakeGameDao()
    private val repo = GameRepository(dao)

    @Test
    fun saveGameReturnsIdAndStoresFields() = runTest {
        val id = repo.saveGame(
            pgn = "1. e4 e5 1-0",
            result = "1-0",
            botLevel = 3,
            playerColor = "white",
            timeControl = "10+0",
            playedAt = 1_000L,
        )

        assertEquals(1L, id)
        val saved = repo.getGame(id)!!
        assertEquals("1. e4 e5 1-0", saved.pgn)
        assertEquals("1-0", saved.result)
        assertEquals(3, saved.botLevel)
        assertEquals("white", saved.color)
        assertEquals("10+0", saved.timeControl)
        assertEquals(1_000L, saved.playedAt)
        assertFalse(saved.analysed)
    }

    @Test
    fun saveGameRejectsUnknownColour() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repo.saveGame("*", "*", 1, "green", "5+0", 0L) }
        }
    }

    @Test
    fun getGameReturnsNullForUnknownId() = runTest {
        assertNull(repo.getGame(42L))
    }

    @Test
    fun updateGameOverwritesStoredRow() = runTest {
        val id = repo.saveGame("*", "*", 2, "black", "5+0", 0L)
        val stored = repo.getGame(id)!!

        repo.updateGame(stored.copy(pgn = "1. d4 *", result = "0-1"))

        val updated = repo.getGame(id)!!
        assertEquals("1. d4 *", updated.pgn)
        assertEquals("0-1", updated.result)
    }

    @Test
    fun updateGameRequiresSavedGame() {
        val unsaved = Game(pgn = "*", result = "*", botLevel = 1, color = "white", timeControl = "5+0", playedAt = 0L)
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repo.updateGame(unsaved) }
        }
    }

    @Test
    fun markAnalysedSetsFlag() = runTest {
        val id = repo.saveGame("*", "*", 1, "white", "5+0", 0L)

        repo.markAnalysed(id)

        assertTrue(repo.getGame(id)!!.analysed)
    }

    @Test
    fun deleteGameRemovesRow() = runTest {
        val first = repo.saveGame("*", "*", 1, "white", "5+0", 0L)
        val second = repo.saveGame("*", "*", 1, "white", "5+0", 1L)

        repo.deleteGame(first)

        assertNull(repo.getGame(first))
        assertEquals(listOf(second), dao.all().map { it.id })
    }

    @Test
    fun observeGamesEmitsNewestFirst() = runTest {
        repo.saveGame("older", "*", 1, "white", "5+0", 100L)
        repo.saveGame("newer", "*", 1, "white", "5+0", 200L)

        val games = repo.observeGames().first()

        assertEquals(listOf("newer", "older"), games.map { it.pgn })
    }
}
