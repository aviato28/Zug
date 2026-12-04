package app.zug.chess.core.analysis

import app.zug.chess.core.chess.BoardState
import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.MoveRecord
import app.zug.chess.core.chess.MoveResult
import app.zug.chess.core.engine.Score

/** A saved game replayed position by position. Index 0 is the start position; index n is after ply n. */
class GameReplay private constructor(
    val records: List<MoveRecord>,
    val fens: List<String>,
    val states: List<BoardState>,
    /** Result of the final position when it is over (mate or draw), from the side to move's view; else null. */
    val terminalScore: Score?,
    /** True when White moves first (ply 1); false for games set up from a FEN with Black to move. */
    val whiteMovesFirst: Boolean = true,
    /** False for games set up from a FEN header. */
    val standardStart: Boolean = true,
) {
    val plyCount: Int get() = records.size

    companion object {
        /** Null when the PGN cannot be parsed. Honours SetUp/FEN headers. */
        fun fromPgn(pgn: String): GameReplay? {
            val parsed = ChessGame.fromPgn(pgn) ?: return null
            val game = ChessGame.fromFen(parsed.startFen) ?: return null
            val fens = arrayListOf(game.fen)
            val states = arrayListOf(game.state)
            val records = ArrayList<MoveRecord>()
            for (m in parsed.history) {
                val r = game.move(m.move.uci) as? MoveResult.Played ?: return null
                records += r.record
                fens += game.fen
                states += game.state
            }
            val terminal = when {
                game.isCheckmate -> Score.Mate(0)
                game.legalMoves().isEmpty() || game.isInsufficientMaterial -> Score.Cp(0)
                else -> null
            }
            return GameReplay(
                records, fens, states, terminal,
                whiteMovesFirst = fens[0].split(' ').getOrNull(1) != "b",
                standardStart = parsed.startFen == ChessGame.START_FEN,
            )
        }
    }
}
