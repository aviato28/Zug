package app.zug.chess.feature.play

import app.zug.chess.core.chess.Move
import app.zug.chess.core.engine.Bot
import app.zug.chess.core.engine.BotLevel
import app.zug.chess.core.engine.EngineService
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the game screen needs from the engine; a seam so the view-model can be tested with a fake. */
interface PlayEngine {
    val isAvailable: Boolean

    /** The bot's reply, or null when the engine cannot answer (caller falls back to a random move). */
    suspend fun botMove(fen: String, level: BotLevel, lastMove: Move?): Move?

    /** Best move at full strength for the hint arrow, or null. */
    suspend fun hint(fen: String): Move?

    /** Kills and forgets the engine process after a hang or failure; the next call starts a fresh one. */
    suspend fun reset() = Unit
}

class EnginePlayEngine @Inject constructor(
    private val bot: Bot,
    private val engine: EngineService,
) : PlayEngine {
    override val isAvailable: Boolean get() = bot.isAvailable

    override suspend fun botMove(fen: String, level: BotLevel, lastMove: Move?): Move? =
        withContext(Dispatchers.Default) { bot.chooseMove(fen, level, lastMove) }

    override suspend fun hint(fen: String): Move? = withContext(Dispatchers.Default) {
        engine.analyseMovetime(fen, HINT_MOVETIME_MS).firstOrNull()?.bestMoveUci?.let(Move::fromUci)
    }

    override suspend fun reset() = withContext(Dispatchers.IO) { engine.shutdown() }

    private companion object {
        const val HINT_MOVETIME_MS = 600L
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PlayModule {
    @Binds abstract fun playEngine(impl: EnginePlayEngine): PlayEngine
}
