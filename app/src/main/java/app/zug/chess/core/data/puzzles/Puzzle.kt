package app.zug.chess.core.data.puzzles

import androidx.compose.runtime.Immutable
import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.Side

/** A puzzle row exactly as stored in puzzles.db. See [Puzzle] for the Lichess move semantics. */
@Immutable
data class PuzzleRow(
    val id: String,
    val fen: String,
    /** Space separated UCI: setup move, then solution / reply alternating. */
    val moves: String,
    val rating: Int,
    val rd: Int,
    val popularity: Int,
    val plays: Int,
    /** Space separated Lichess theme keys. */
    val themes: String,
    /** Lichess opening tags, may be empty. */
    val opening: String,
)

/**
 * A Lichess puzzle, parsed.
 *
 * LICHESS SEMANTICS: [fen] is the position BEFORE the opponent's move. [setupMove] is the opponent's move
 * (the first UCI move in the database) and must be played first; the user then plays the other side
 * ([userSide]). [solution] holds the remaining moves alternating user / opponent reply, starting and ending
 * with a user move: indices 0, 2, 4... are the user's moves, 1, 3, 5... are the replies to auto-play.
 * In mate puzzles ([isMate]) any move that delivers checkmate is accepted instead of the last solution move.
 */
@Immutable
data class Puzzle(
    val id: String,
    val fen: String,
    val setupMove: Move,
    val solution: List<Move>,
    val rating: Int,
    val rd: Int,
    val popularity: Int,
    val plays: Int,
    val themes: List<String>,
    val opening: String?,
) {
    /** The side the user plays: the side that does NOT move first in [fen]. */
    val userSide: Side
        get() = if (fen.trim().split(' ').getOrNull(1) == "b") Side.White else Side.Black

    /** The user's moves, in order (solution indices 0, 2, 4...). */
    val userMoves: List<Move> get() = solution.filterIndexed { i, _ -> i % 2 == 0 }

    val isMate: Boolean get() = themes.any { it == "mate" || it.startsWith("mateIn") }

    /** A fresh game positioned after the setup move, ready for the user. Null if the data is corrupt. */
    fun startGame(): ChessGame? {
        val game = ChessGame.fromFen(fen) ?: return null
        val result = game.move(setupMove.from, setupMove.to, setupMove.promotion)
        return if (result is app.zug.chess.core.chess.MoveResult.Played) game else null
    }

    companion object {
        /** Parses a stored row; null when the moves are malformed or there is no solution. */
        fun from(row: PuzzleRow): Puzzle? {
            val moves = row.moves.trim().split(' ').filter { it.isNotEmpty() }.map { Move.fromUci(it) ?: return null }
            if (moves.size < 2) return null
            return Puzzle(
                id = row.id,
                fen = row.fen,
                setupMove = moves.first(),
                solution = moves.drop(1),
                rating = row.rating,
                rd = row.rd,
                popularity = row.popularity,
                plays = row.plays,
                themes = row.themes.split(' ').filter { it.isNotEmpty() },
                opening = row.opening.takeIf { it.isNotBlank() },
            )
        }
    }
}

/** One theme with its Lichess key, friendly name and number of puzzles. */
@Immutable
data class ThemeCount(val key: String, val name: String, val count: Int)
