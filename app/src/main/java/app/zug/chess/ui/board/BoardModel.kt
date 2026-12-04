package app.zug.chess.ui.board

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import app.zug.chess.R
import app.zug.chess.core.chess.BoardState
import app.zug.chess.core.chess.Piece
import app.zug.chess.core.chess.PieceType
import app.zug.chess.core.chess.Side
import app.zug.chess.core.chess.Square

/** Who may move pieces on the board. */
enum class BoardInteraction {
    /** Both colours (two-player / pass-and-play). */
    Both,
    White,
    Black,

    /** View only: no selection, no drag. */
    None;

    fun allows(side: Side): Boolean = when (this) {
        Both -> true
        White -> side == Side.White
        Black -> side == Side.Black
        None -> false
    }
}

/** An arrow from one square to another. [color] left unspecified uses the theme's lime arrow. */
@Immutable
data class BoardArrow(val from: Square, val to: Square, val color: Color = Color.Unspecified)

@DrawableRes
internal fun pieceDrawable(piece: Piece): Int = when (piece.side) {
    Side.White -> when (piece.type) {
        PieceType.King -> R.drawable.piece_wk
        PieceType.Queen -> R.drawable.piece_wq
        PieceType.Rook -> R.drawable.piece_wr
        PieceType.Bishop -> R.drawable.piece_wb
        PieceType.Knight -> R.drawable.piece_wn
        PieceType.Pawn -> R.drawable.piece_wp
    }
    Side.Black -> when (piece.type) {
        PieceType.King -> R.drawable.piece_bk
        PieceType.Queen -> R.drawable.piece_bq
        PieceType.Rook -> R.drawable.piece_br
        PieceType.Bishop -> R.drawable.piece_bb
        PieceType.Knight -> R.drawable.piece_bn
        PieceType.Pawn -> R.drawable.piece_bp
    }
}

/** Maps squares to pixel positions for a given orientation (the side shown at the bottom). */
internal class BoardGeometry(val boardPx: Float, val orientation: Side) {
    val squarePx: Float = boardPx / 8f

    /** Display column 0..7 from the left. */
    fun column(square: Square): Int = if (orientation == Side.White) square.file else 7 - square.file

    /** Display row 0..7 from the top. */
    fun row(square: Square): Int = if (orientation == Side.White) 7 - square.rank else square.rank

    fun topLeft(square: Square): Offset = Offset(column(square) * squarePx, row(square) * squarePx)

    fun center(square: Square): Offset = topLeft(square) + Offset(squarePx / 2f, squarePx / 2f)

    /** The square under [p], or null when outside the board. */
    fun squareAt(p: Offset): Square? {
        if (squarePx <= 0f || p.x < 0f || p.y < 0f || p.x >= boardPx || p.y >= boardPx) return null
        val col = (p.x / squarePx).toInt().coerceIn(0, 7)
        val row = (p.y / squarePx).toInt().coerceIn(0, 7)
        return if (orientation == Side.White) Square.of(col, 7 - row) else Square.of(7 - col, row)
    }
}

/** A piece drawn on the board. [id] stays the same while the piece moves so it can animate. */
internal data class Sprite(val id: Int, val piece: Piece, val square: Square)

/**
 * Carries sprite identities from [old] over to [state]: pieces that did not move keep their id, the mover is
 * matched through [BoardState.lastMove] (so promotions keep their sprite), and anything else (castling rook,
 * undo) is matched to the nearest unmatched sprite of the same piece. Unmatched old sprites disappear
 * (captures); unmatched new pieces get fresh ids.
 */
internal fun matchSprites(old: List<Sprite>, state: BoardState, nextId: () -> Int): List<Sprite> {
    val oldBySquare = old.associateBy { it.square }
    val used = HashSet<Int>()
    val result = ArrayList<Sprite>(32)
    val unmatched = ArrayList<Square>()
    for (i in 0..63) {
        val piece = state.pieces[i] ?: continue
        val sq = Square(i)
        val o = oldBySquare[sq]
        if (o != null && o.piece == piece) {
            result += o
            used += o.id
        } else {
            unmatched += sq
        }
    }
    val remaining = old.filter { it.id !in used }.toMutableList()
    val lastMove = state.lastMove
    for (sq in unmatched) {
        val piece = state.pieces[sq.index]!!
        var cand: Sprite? = null
        if (lastMove != null && lastMove.to == sq) {
            cand = remaining.firstOrNull { it.square == lastMove.from && it.piece.side == piece.side }
        }
        if (cand == null) {
            cand = remaining.filter { it.piece == piece }.minByOrNull {
                val dx = it.square.file - sq.file
                val dy = it.square.rank - sq.rank
                dx * dx + dy * dy
            }
        }
        if (cand != null) {
            remaining.remove(cand)
            result += Sprite(cand.id, piece, sq)
        } else {
            result += Sprite(nextId(), piece, sq)
        }
    }
    return result
}

/** Keeps sprite identities between successive board states. Idempotent for the same state. */
internal class SpriteTracker(initial: BoardState) {
    private var counter = 0
    private var lastState: BoardState = initial
    private var sprites: List<Sprite> = matchSprites(emptyList(), initial) { counter++ }

    fun update(state: BoardState): List<Sprite> {
        if (state != lastState) {
            sprites = matchSprites(sprites, state) { counter++ }
            lastState = state
        }
        return sprites
    }

    val current: List<Sprite> get() = sprites
}
