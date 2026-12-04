package app.zug.chess.core.analysis

import app.zug.chess.core.engine.EngineService
import app.zug.chess.core.engine.PvLine
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

/** What analysis needs from the engine. A seam so tests can use a fake. */
interface PositionEvaluator {
    val isAvailable: Boolean

    /** Best-first lines for the side to move; empty when the engine cannot run. */
    suspend fun analyse(fen: String, depth: Int, multiPv: Int = 1): List<PvLine>
}

class EnginePositionEvaluator @Inject constructor(private val engine: EngineService) : PositionEvaluator {
    override val isAvailable: Boolean get() = engine.isAvailable

    override suspend fun analyse(fen: String, depth: Int, multiPv: Int): List<PvLine> =
        engine.analyse(fen, depth, multiPv)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AnalysisModule {
    @Binds
    abstract fun positionEvaluator(impl: EnginePositionEvaluator): PositionEvaluator
}
