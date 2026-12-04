package app.zug.chess.core.chess

import androidx.compose.runtime.Immutable

/** A piece that can be won by the opponent. [defended] is false when nothing of its own side guards it. */
@Immutable
data class HangingPiece(val square: Square, val piece: Piece, val defended: Boolean)

/**
 * Pure "is anything en prise" check for training wheels.
 *
 * A piece (never the king) is en prise when the opponent attacks it and either the cheapest attacker is
 * worth less than the piece, or it is attacked more times than it is defended. A king only counts as an
 * attacker when the piece is undefended. Pins are ignored on purpose (batteries of same-line sliders do count): this is a beginner's
 * safety net, not a search.
 */
object HangingPieceDetector {
    private val KNIGHT_STEPS = listOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)
    private val KING_STEPS = listOf(1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1)
    private val DIAGONALS = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
    private val ORTHOGONALS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

    private fun value(type: PieceType): Int = if (type == PieceType.King) 1000 else type.points

    /** Every hanging piece of [side] in [state], most valuable first. Ignores whose turn it is. */
    fun hangingPieces(state: BoardState, side: Side): List<HangingPiece> {
        val result = ArrayList<HangingPiece>()
        for (i in 0..63) {
            val piece = state.pieces[i] ?: continue
            if (piece.side != side || piece.type == PieceType.King) continue
            val sq = Square(i)
            val attackers = attackersOf(state, sq, side.opposite)
            if (attackers.isEmpty()) continue
            val defenders = attackersOf(state, sq, side)
            val defended = defenders.isNotEmpty()
            val usable = if (defended) attackers.filter { it != PieceType.King } else attackers
            if (usable.isEmpty()) continue
            val cheapest = usable.minOf { value(it) }
            if (cheapest < value(piece.type) || usable.size > defenders.size) {
                result += HangingPiece(sq, piece, defended)
            }
        }
        return result.sortedByDescending { value(it.piece.type) }
    }

    /** The most valuable hanging piece of [side], or null. */
    fun worstHanging(state: BoardState, side: Side): HangingPiece? = hangingPieces(state, side).firstOrNull()

    /** Piece types of [by] that attack [target] (a piece defends a friendly piece the same way). */
    fun attackersOf(state: BoardState, target: Square, by: Side): List<PieceType> {
        val out = ArrayList<PieceType>()
        fun at(f: Int, r: Int): Piece? = if (f in 0..7 && r in 0..7) state.pieces[r * 8 + f] else null

        // Pawns attack diagonally forward: a white pawn on (f±1, r-1) hits (f, r).
        val pawnRank = target.rank + if (by == Side.White) -1 else 1
        for (df in intArrayOf(-1, 1)) {
            if (at(target.file + df, pawnRank) == Piece(PieceType.Pawn, by)) out += PieceType.Pawn
        }
        for ((df, dr) in KNIGHT_STEPS) {
            if (at(target.file + df, target.rank + dr) == Piece(PieceType.Knight, by)) out += PieceType.Knight
        }
        for ((df, dr) in KING_STEPS) {
            if (at(target.file + df, target.rank + dr) == Piece(PieceType.King, by)) out += PieceType.King
        }
        fun slide(dirs: List<Pair<Int, Int>>, vararg types: PieceType) {
            for ((df, dr) in dirs) {
                var f = target.file + df
                var r = target.rank + dr
                while (f in 0..7 && r in 0..7) {
                    val p = state.pieces[r * 8 + f]
                    if (p != null) {
                        if (p.side == by && p.type in types) out += p.type else break // same-line sliders form a battery
                    }
                    f += df
                    r += dr
                }
            }
        }
        slide(DIAGONALS, PieceType.Bishop, PieceType.Queen)
        slide(ORTHOGONALS, PieceType.Rook, PieceType.Queen)
        return out
    }
}
