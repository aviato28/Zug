package app.zug.chess.core.analysis

import app.zug.chess.core.chess.Side
import app.zug.chess.core.data.db.MoveAnalysis
import app.zug.chess.core.data.db.MoveAnalysisDao
import app.zug.chess.core.data.db.PersonalPuzzle
import app.zug.chess.core.data.db.PersonalPuzzleDao
import app.zug.chess.core.data.games.GameRepository
import app.zug.chess.core.engine.Score
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Final numbers of an analysis run. Accuracies are 0..100; null when that side made no move. */
data class AnalysisSummary(
    val whiteAccuracy: Double?,
    val blackAccuracy: Double?,
    val puzzlesCreated: Int,
)

sealed interface AnalysisProgress {
    /** [done] of [total] plies have been evaluated. */
    data class Running(val done: Int, val total: Int) : AnalysisProgress
    data class Finished(val summary: AnalysisSummary) : AnalysisProgress

    /** Already analysed, or another run for the same game is in flight. */
    data object Skipped : AnalysisProgress
    data object EngineUnavailable : AnalysisProgress
    data class Failed(val reason: String) : AnalysisProgress
}

/**
 * Evaluates every position of a saved game and stores a [MoveAnalysis] per ply (ply 1 = White's first move;
 * `evalCp` is White's view after the move, mates stored as +-[Score.MATE_CP] adjusted by distance;
 * `bestMoveUci` is the engine's choice in the position before the move).
 *
 * Each position is evaluated once (the position after a move is the position before the next one).
 * Nothing is written until the whole game has been evaluated, so a cancelled run leaves the game
 * un-analysed and can simply be started again. For the user's mistakes and blunders a [PersonalPuzzle] is
 * created: the FEN before the move and the engine line trimmed to end on the user's 1st-3rd move (UCI, space separated).
 */
@Singleton
class GameAnalyzer @Inject constructor(
    private val games: GameRepository,
    private val moveAnalysis: MoveAnalysisDao,
    private val puzzles: PersonalPuzzleDao,
    private val evaluator: PositionEvaluator,
) {
    private val running = ConcurrentHashMap.newKeySet<Long>()

    fun analyse(gameId: Long, depth: Int = DEFAULT_DEPTH): Flow<AnalysisProgress> = flow {
        val game = games.getGame(gameId)
        if (game == null) {
            emit(AnalysisProgress.Failed("Game not found"))
            return@flow
        }
        if (game.analysed || !running.add(gameId)) {
            emit(AnalysisProgress.Skipped)
            return@flow
        }
        try {
            val replay = GameReplay.fromPgn(game.pgn)
            if (replay == null) {
                emit(AnalysisProgress.Failed("Could not read the game"))
                return@flow
            }
            if (!evaluator.isAvailable) {
                emit(AnalysisProgress.EngineUnavailable)
                return@flow
            }
            val total = replay.plyCount
            emit(AnalysisProgress.Running(0, total))
            // Score (side to move's view) and best line for every position.
            val scores = ArrayList<Score>(total + 1)
            val lines = ArrayList<List<String>>(total + 1)
            for (i in 0..total) {
                val terminal = if (i == total) replay.terminalScore else null
                if (terminal != null) {
                    scores += terminal
                    lines += emptyList<String>()
                } else {
                    val best = evaluator.analyse(replay.fens[i], depth, 1).firstOrNull()
                    if (best == null) {
                        emit(AnalysisProgress.EngineUnavailable)
                        return@flow
                    }
                    scores += best.score
                    lines += best.pv
                }
                emit(AnalysisProgress.Running(i.coerceAtMost(total), total))
            }

            // White's view: White is to move in even-numbered positions.
            val whiteCps = scores.mapIndexed { i, s -> if ((i % 2 == 0) == replay.whiteMovesFirst) s.toCentipawns() else -s.toCentipawns() }
            val drops = AnalysisMath.moverDrops(whiteCps, replay.whiteMovesFirst)
            val userSide = if (game.color == "white") Side.White else Side.Black
            val rows = ArrayList<MoveAnalysis>(total)
            val newPuzzles = ArrayList<PersonalPuzzle>()
            for (ply in 1..total) {
                val record = replay.records[ply - 1]
                val bestPv = lines[ply - 1]
                val best = bestPv.firstOrNull()
                val cls = AnalysisMath.classify(drops[ply - 1], isBestMove = best != null && record.move.uci == best)
                rows += MoveAnalysis(game.id, ply, whiteCps[ply], best.orEmpty(), cls.stored)
                val userMistake = cls == MoveClass.Mistake || cls == MoveClass.Blunder
                if (record.piece.side == userSide && userMistake && bestPv.isNotEmpty()) {
                    newPuzzles += PersonalPuzzle(
                        gameId = game.id,
                        ply = ply,
                        fen = replay.fens[ply - 1],
                        solutionUci = solutionLine(bestPv),
                    )
                }
            }
            moveAnalysis.insertAll(rows)
            newPuzzles.forEach { puzzles.insert(it) }
            games.markAnalysed(game.id)
            val (white, black) = AnalysisMath.accuracies(drops, replay.whiteMovesFirst)
            emit(AnalysisProgress.Finished(AnalysisSummary(white, black, newPuzzles.size)))
        } finally {
            running.remove(gameId)
        }
    }

    companion object {
        const val DEFAULT_DEPTH = 16

        /** Up to three of the user's moves with the replies in between: user, reply, user, reply, user. */
        fun solutionLine(pv: List<String>): String {
            val userMoves = ((pv.size + 1) / 2).coerceIn(1, 3)
            return pv.take(userMoves * 2 - 1).joinToString(" ")
        }
    }
}
