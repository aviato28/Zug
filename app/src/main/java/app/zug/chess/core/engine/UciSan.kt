package app.zug.chess.core.engine

import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.MoveResult

/**
 * Converts a UCI principal variation to SAN by playing it from [fen] on a [ChessGame].
 * Stops at the first illegal move; returns an empty list for an invalid FEN.
 */
fun uciPvToSan(fen: String, pv: List<String>): List<String> {
    val game = ChessGame.fromFen(fen) ?: return emptyList()
    val out = ArrayList<String>(pv.size)
    for (uci in pv) {
        val r = game.move(uci)
        if (r !is MoveResult.Played) break
        out += r.record.san
    }
    return out
}

fun PvLine.toSan(fen: String): List<String> = uciPvToSan(fen, pv)
