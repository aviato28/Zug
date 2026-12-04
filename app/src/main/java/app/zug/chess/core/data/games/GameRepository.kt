package app.zug.chess.core.data.games

import app.zug.chess.core.data.db.Game
import app.zug.chess.core.data.db.GameDao
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/** Saved games (played vs the bot). Thin layer over [GameDao]; the DAO is the single source of truth. */
@Singleton
class GameRepository @Inject constructor(private val dao: GameDao) {

    /** Stores a finished game and returns its new id. [playerColor] is "white" or "black". */
    suspend fun saveGame(
        pgn: String,
        result: String,
        botLevel: Int,
        playerColor: String,
        timeControl: String,
        playedAt: Long,
    ): Long {
        require(playerColor == "white" || playerColor == "black") { "playerColor must be white or black" }
        return dao.insert(
            Game(
                pgn = pgn,
                result = result,
                botLevel = botLevel,
                color = playerColor,
                timeControl = timeControl,
                playedAt = playedAt,
            ),
        )
    }

    /** Overwrites the stored row with the same id. */
    suspend fun updateGame(game: Game) {
        require(game.id != 0L) { "game must already be saved" }
        dao.update(game)
    }

    suspend fun getGame(id: Long): Game? = dao.get(id)

    /** All games, newest first. */
    fun observeGames(): Flow<List<Game>> = dao.observeAll()

    suspend fun deleteGame(id: Long) = dao.delete(id)

    suspend fun markAnalysed(id: Long) = dao.markAnalysed(id)
}
