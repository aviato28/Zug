package app.zug.chess.core.chess

import androidx.compose.runtime.Immutable

/** Our own chess vocabulary. UI and feature code depend only on these, never on chesslib types. */

enum class Side {
    White, Black;

    val opposite: Side get() = if (this == White) Black else White
}

enum class PieceType(val symbol: Char, val points: Int) {
    King('K', 0), Queen('Q', 9), Rook('R', 5), Bishop('B', 3), Knight('N', 3), Pawn('P', 1);

    companion object {
        fun fromUciChar(c: Char): PieceType? = when (c.lowercaseChar()) {
            'q' -> Queen
            'r' -> Rook
            'b' -> Bishop
            'n' -> Knight
            else -> null
        }
    }
}

@Immutable
data class Piece(val type: PieceType, val side: Side) {
    /** FEN letter: upper case for white, lower case for black. */
    val fenChar: Char get() = if (side == Side.White) type.symbol else type.symbol.lowercaseChar()
}

/** A square as an index 0..63 with a1 = 0, b1 = 1, ... h1 = 7, a2 = 8, ... h8 = 63. */
@JvmInline
value class Square(val index: Int) {
    init {
        require(index in 0..63) { "Square index out of range: $index" }
    }

    /** 0 = file a ... 7 = file h. */
    val file: Int get() = index and 7

    /** 0 = rank 1 ... 7 = rank 8. */
    val rank: Int get() = index shr 3

    val name: String get() = "${'a' + file}${'1' + rank}"

    override fun toString(): String = name

    companion object {
        fun of(file: Int, rank: Int): Square = Square(rank * 8 + file)

        fun fromName(name: String): Square? {
            if (name.length != 2) return null
            val f = name[0] - 'a'
            val r = name[1] - '1'
            return if (f in 0..7 && r in 0..7) of(f, r) else null
        }
    }
}

@Immutable
data class Move(val from: Square, val to: Square, val promotion: PieceType? = null) {
    val uci: String get() = from.name + to.name + (promotion?.symbol?.lowercaseChar()?.toString() ?: "")

    companion object {
        fun fromUci(uci: String): Move? {
            if (uci.length !in 4..5) return null
            val from = Square.fromName(uci.substring(0, 2)) ?: return null
            val to = Square.fromName(uci.substring(2, 4)) ?: return null
            val promo = if (uci.length == 5) PieceType.fromUciChar(uci[4]) ?: return null else null
            return Move(from, to, promo)
        }
    }
}

/** Immutable snapshot of a position for rendering. */
@Immutable
data class BoardState(
    /** 64 entries indexed by [Square.index]; null = empty. */
    val pieces: List<Piece?>,
    val sideToMove: Side,
    val lastMove: Move?,
    /** Square of the king of the side to move when it is in check. */
    val checkSquare: Square?,
) {
    init {
        require(pieces.size == 64) { "BoardState needs 64 squares" }
    }

    fun pieceAt(square: Square): Piece? = pieces[square.index]

    companion object {
        val Empty = BoardState(List(64) { null }, Side.White, null, null)
    }
}

enum class GameEnd { Checkmate, Stalemate, Repetition, FiftyMoves, InsufficientMaterial }

/** Final result of a finished game. [winner] is null for draws. */
@Immutable
data class GameResult(val winner: Side?, val reason: GameEnd) {
    val isDraw: Boolean get() = winner == null

    /** PGN result token. */
    val pgn: String
        get() = when (winner) {
            Side.White -> "1-0"
            Side.Black -> "0-1"
            null -> "1/2-1/2"
        }
}

/** What happened when a move was played. */
@Immutable
data class MoveRecord(
    val move: Move,
    val san: String,
    val piece: Piece,
    val captured: Piece?,
    val isEnPassant: Boolean,
    val isCastle: Boolean,
)

sealed interface MoveResult {
    data class Played(val record: MoveRecord, val result: GameResult?) : MoveResult

    /** Not a legal move in the current position (including a promotion move with no piece chosen). */
    data object Illegal : MoveResult
}

/** Captured pieces per side and material difference (feeds the Play screen). */
@Immutable
data class MaterialBalance(
    /** Black pieces captured by white, in capture order. */
    val capturedByWhite: List<PieceType>,
    /** White pieces captured by black, in capture order. */
    val capturedByBlack: List<PieceType>,
    /** On-board material points of white minus black (so promotions count). Positive = white ahead. */
    val difference: Int,
)
