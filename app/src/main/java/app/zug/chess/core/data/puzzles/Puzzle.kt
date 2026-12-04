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
    /** The opponent's opening move; null for personal puzzles, where the user is to move in [fen] straight away. */
    val setupMove: Move?,
    val solution: List<Move>,
    val rating: Int,
    val rd: Int,
    val popularity: Int,
    val plays: Int,
    val themes: List<String>,
    val opening: String?,
) {
    /** The side the user plays: the side that does NOT move first in [fen] (or the side to move without a setup move). */
    val userSide: Side
        get() {
            val blackToMove = fen.trim().split(' ').getOrNull(1) == "b"
            return if (blackToMove == (setupMove == null)) Side.Black else Side.White
        }

    /** The user's moves, in order (solution indices 0, 2, 4...). */
    val userMoves: List<Move> get() = solution.filterIndexed { i, _ -> i % 2 == 0 }

    val isMate: Boolean get() = themes.any { it == "mate" || it.startsWith("mateIn") }

    /** A fresh game positioned after the setup move, ready for the user. Null if the data is corrupt. */
    fun startGame(): ChessGame? {
        val game = ChessGame.fromFen(fen) ?: return null
        val setup = setupMove ?: return game
        val result = game.move(setup.from, setup.to, setup.promotion)
        return if (result is app.zug.chess.core.chess.MoveResult.Played) game else null
    }

    companion object {
        /**
         * A puzzle from one of the user's own games: [fen] is the position before their mistake (user to move)
         * and [solutionUci] the engine line, space separated, starting and ending with a user move.
         */
        fun personal(id: String, fen: String, solutionUci: String): Puzzle? {
            val moves = solutionUci.trim().split(' ').filter { it.isNotEmpty() }.map { Move.fromUci(it) ?: return null }
            if (moves.isEmpty()) return null
            return Puzzle(id, fen, null, moves, rating = 0, rd = 0, popularity = 0, plays = 0, themes = emptyList(), opening = null)
        }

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
