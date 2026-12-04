package app.zug.chess.core.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.Move as LibMove
import com.github.bhlangonijr.chesslib.Piece as LibPiece
import com.github.bhlangonijr.chesslib.PieceType as LibPieceType
import com.github.bhlangonijr.chesslib.Side as LibSide
import com.github.bhlangonijr.chesslib.Square as LibSquare

/**
 * Mutable game model over chesslib. Not thread safe: use from one thread (the UI thread / a ViewModel).
 * Callers observe [state] snapshots; no chesslib type leaks out of this class.
 */
class ChessGame private constructor(
    /** FEN of the position the game started from. */
    val startFen: String,
    /** PGN tag pairs read by [fromPgn]; merged under the headers passed to [toPgn]. */
    val headers: Map<String, String> = emptyMap(),
) {
    private val board = Board().apply { loadFromFen(startFen) }
    private val records = ArrayList<MoveRecord>()

    /** Fullmove number of the starting position (for PGN numbering of games set up from a FEN). */
    private val startFullMove: Int = startFen.trim().split(' ').getOrNull(5)?.toIntOrNull() ?: 1

    constructor() : this(START_FEN)

    val fen: String get() = board.fen

    val sideToMove: Side get() = board.sideToMove.toOurs()

    /** SAN of every move played, in order. */
    val sanHistory: List<String> get() = records.map { it.san }

    val history: List<MoveRecord> get() = records.toList()

    val lastMove: Move? get() = records.lastOrNull()?.move

    val isCheck: Boolean get() = board.isKingAttacked

    val isCheckmate: Boolean get() = board.isMated

    val isStalemate: Boolean get() = board.isStaleMate

    val isDrawByRepetition: Boolean get() = board.isRepetition(3)

    val isDrawByFiftyMoves: Boolean get() = board.halfMoveCounter >= 100

    val isInsufficientMaterial: Boolean get() = board.isInsufficientMaterial

    /** Null while the game is still going. */
    val result: GameResult?
        get() = when {
            isCheckmate -> GameResult(winner = sideToMove.opposite, reason = GameEnd.Checkmate)
            isStalemate -> GameResult(null, GameEnd.Stalemate)
            isInsufficientMaterial -> GameResult(null, GameEnd.InsufficientMaterial)
            isDrawByRepetition -> GameResult(null, GameEnd.Repetition)
            isDrawByFiftyMoves -> GameResult(null, GameEnd.FiftyMoves)
            else -> null
        }

    val isOver: Boolean get() = result != null

    val canUndo: Boolean get() = records.isNotEmpty()

    /** Immutable snapshot for rendering. */
    val state: BoardState
        get() {
            val pieces = List(64) { board.getPiece(LibSquare.squareAt(it)).toOurs() }
            val check = if (board.isKingAttacked) {
                val king = Piece(PieceType.King, sideToMove)
                pieces.indexOf(king).takeIf { it >= 0 }?.let { Square(it) }
            } else {
                null
            }
            return BoardState(pieces, sideToMove, lastMove, check)
        }

    /** All legal moves, as our own [Move]s (a promotion appears once per promotion piece). */
    fun legalMoves(): List<Move> = board.legalMoves().map { it.toOurs() }

    /** Legal moves for the piece on [from] (empty when the square is empty or not the mover's). */
    fun legalMoves(from: Square): List<Move> = legalMoves().filter { it.from == from }

    /** Destination squares for the piece on [from], deduplicated (promotions collapse to one square). */
    fun legalTargets(from: Square): List<Square> = legalMoves(from).map { it.to }.distinct()

    /** True when moving [from] to [to] is a legal pawn move that needs a promotion piece chosen. */
    fun isPromotion(from: Square, to: Square): Boolean =
        legalMoves(from).any { it.to == to && it.promotion != null }

    fun move(uci: String): MoveResult {
        val move = Move.fromUci(uci) ?: return MoveResult.Illegal
        return move(move.from, move.to, move.promotion)
    }

    fun move(from: Square, to: Square, promotion: PieceType? = null): MoveResult {
        val legal = legalMoves(from).firstOrNull { it.to == to && it.promotion == promotion }
            ?: return MoveResult.Illegal
        return play(legal)
    }

    private fun play(move: Move): MoveResult.Played {
        val piece = board.getPiece(move.from.toLib()).toOurs()!!
        val target = board.getPiece(move.to.toLib()).toOurs()
        val isCastle = piece.type == PieceType.King && kotlin.math.abs(move.to.file - move.from.file) == 2
        val isEnPassant = piece.type == PieceType.Pawn && target == null && move.from.file != move.to.file
        val captured = when {
            isEnPassant -> Piece(PieceType.Pawn, piece.side.opposite)
            else -> target
        }
        val sanPrefix = sanPrefix(move, piece, captured != null || isEnPassant, isCastle)

        board.doMove(move.toLib())

        val suffix = when {
            board.isMated -> "#"
            board.isKingAttacked -> "+"
            else -> ""
        }
        val record = MoveRecord(move, sanPrefix + suffix, piece, captured, isEnPassant, isCastle)
        records += record
        return MoveResult.Played(record, result)
    }

    private fun sanPrefix(move: Move, piece: Piece, isCapture: Boolean, isCastle: Boolean): String {
        if (isCastle) return if (move.to.file > move.from.file) "O-O" else "O-O-O"
        val sb = StringBuilder()
        val promo = move.promotion?.let { "=${it.symbol}" } ?: ""
        if (piece.type == PieceType.Pawn) {
            if (isCapture) sb.append('a' + move.from.file).append('x')
            sb.append(move.to.name).append(promo)
            return sb.toString()
        }
        sb.append(piece.type.symbol)
        val rivals = legalMoves().filter {
            it.to == move.to && it.from != move.from && board.getPiece(it.from.toLib()).toOurs()?.type == piece.type
        }
        if (rivals.isNotEmpty()) {
            val sameFile = rivals.any { it.from.file == move.from.file }
            val sameRank = rivals.any { it.from.rank == move.from.rank }
            when {
                !sameFile -> sb.append('a' + move.from.file)
                !sameRank -> sb.append('1' + move.from.rank)
                else -> sb.append(move.from.name)
            }
        }
        if (isCapture) sb.append('x')
        sb.append(move.to.name)
        return sb.toString()
    }

    /** Takes back the last move. Returns false when there is nothing to undo. */
    fun undo(): Boolean {
        if (records.isEmpty()) return false
        board.undoMove()
        records.removeAt(records.lastIndex)
        return true
    }

    /** Captured pieces per side (from the move history) and the on-board material difference. */
    fun materialBalance(): MaterialBalance {
        val byWhite = ArrayList<PieceType>()
        val byBlack = ArrayList<PieceType>()
        for (r in records) {
            val c = r.captured ?: continue
            if (c.side == Side.Black) byWhite += c.type else byBlack += c.type
        }
        var diff = 0
        for (p in state.pieces) {
            p ?: continue
            diff += if (p.side == Side.White) p.type.points else -p.type.points
        }
        return MaterialBalance(byWhite, byBlack, diff)
    }

    /**
     * Writes the game as PGN. [extraHeaders] override any [headers] read earlier. Missing Seven Tag Roster
     * entries get PGN's "unknown" placeholders; Result always reflects the current state.
     */
    fun toPgn(extraHeaders: Map<String, String> = emptyMap()): String {
        val resultToken = result?.pgn ?: "*"
        val tags = LinkedHashMap<String, String>()
        tags["Event"] = "?"
        tags["Site"] = "?"
        tags["Date"] = "????.??.??"
        tags["Round"] = "?"
        tags["White"] = "?"
        tags["Black"] = "?"
        tags.putAll(headers)
        tags.putAll(extraHeaders)
        tags["Result"] = resultToken
        if (startFen != START_FEN) {
            tags["SetUp"] = "1"
            tags["FEN"] = startFen
        } else {
            tags.remove("SetUp")
            tags.remove("FEN")
        }
        val sb = StringBuilder()
        for ((k, v) in tags) sb.append("[$k \"${v.replace("\\", "\\\\").replace("\"", "\\\"")}\"]\n")
        sb.append('\n')

        val moveText = StringBuilder()
        var number = startFullMove
        var whiteToMove = startFen.trim().split(' ').getOrNull(1) != "b"
        records.forEachIndexed { i, r ->
            if (whiteToMove) moveText.append("$number. ") else if (i == 0) moveText.append("$number... ")
            moveText.append(r.san).append(' ')
            if (!whiteToMove) number++
            whiteToMove = !whiteToMove
        }
        moveText.append(resultToken)
        sb.append(moveText).append('\n')
        return sb.toString()
    }

    companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        /** Starts a game from [fen]; returns null when the FEN is not valid. */
        fun fromFen(fen: String): ChessGame? = try {
            val game = ChessGame(fen.trim())
            // A parsable FEN with no king for a side would crash move generation later; reject it now.
            game.state.pieces.let { p ->
                if (p.none { it == Piece(PieceType.King, Side.White) } || p.none { it == Piece(PieceType.King, Side.Black) }) {
                    null
                } else {
                    game.legalMoves()
                    game
                }
            }
        } catch (_: Exception) {
            null
        }

        /** Replays a PGN (first game only). Returns null if the text can't be parsed or has an illegal move. */
        fun fromPgn(pgn: String): ChessGame? {
            val headers = LinkedHashMap<String, String>()
            val tagRegex = Regex("""^\s*\[(\w+)\s+"((?:[^"\\]|\\.)*)"]\s*$""")
            val moveLines = StringBuilder()
            var seenMoves = false
            for (line in pgn.lines()) {
                val m = tagRegex.matchEntire(line)
                if (m != null && !seenMoves) {
                    headers[m.groupValues[1]] = m.groupValues[2].replace("\\\"", "\"").replace("\\\\", "\\")
                } else if (line.isNotBlank()) {
                    seenMoves = true
                    moveLines.append(line).append('\n')
                }
            }
            val fen = headers["FEN"]?.takeIf { headers["SetUp"] != "0" } ?: START_FEN
            val game = fromFen(fen) ?: return null
            val shownHeaders = headers.filterKeys { it != "FEN" && it != "SetUp" && it != "Result" }
            val parsed = ChessGame(game.startFen, shownHeaders)

            for (token in tokenizeMoveText(moveLines.toString())) {
                val legal = parsed.legalMoves()
                val move = legal.firstOrNull { cand ->
                    parsed.sanPrefix(
                        cand,
                        parsed.board.getPiece(cand.from.toLib()).toOurs()!!,
                        isCaptureMove(parsed, cand),
                        isCastleMove(parsed, cand),
                    ) == token
                } ?: return null
                parsed.play(move)
            }
            return parsed
        }

        private fun isCaptureMove(g: ChessGame, m: Move): Boolean {
            val piece = g.board.getPiece(m.from.toLib()).toOurs()!!
            return g.board.getPiece(m.to.toLib()).toOurs() != null ||
                (piece.type == PieceType.Pawn && m.from.file != m.to.file)
        }

        private fun isCastleMove(g: ChessGame, m: Move): Boolean {
            val piece = g.board.getPiece(m.from.toLib()).toOurs()!!
            return piece.type == PieceType.King && kotlin.math.abs(m.to.file - m.from.file) == 2
        }

        /** Strips comments, variations, NAGs, move numbers and results; drops check/annotation suffixes. */
        private fun tokenizeMoveText(text: String): List<String> {
            val sb = StringBuilder()
            var depth = 0
            var inBrace = false
            var inLineComment = false
            for (c in text) {
                when {
                    inLineComment -> if (c == '\n') inLineComment = false
                    inBrace -> if (c == '}') inBrace = false
                    c == '{' -> inBrace = true
                    c == ';' -> inLineComment = true
                    c == '(' -> depth++
                    c == ')' -> if (depth > 0) depth--
                    depth > 0 -> Unit
                    else -> sb.append(c)
                }
            }
            return sb.toString().split(Regex("\\s+"))
                .map { it.replace(Regex("^\\d+\\.+"), "") }
                .filter { it.isNotEmpty() && !it.startsWith("$") && it !in RESULT_TOKENS }
                .map { it.trimEnd('+', '#', '!', '?') }
                .map { it.replace("0-0-0", "O-O-O").replace("0-0", "O-O") }
        }

        private val RESULT_TOKENS = setOf("1-0", "0-1", "1/2-1/2", "*")
    }
}

// --- chesslib <-> our types -------------------------------------------------------------------

private fun LibSide.toOurs(): Side = if (this == LibSide.WHITE) Side.White else Side.Black

private fun LibSquare.toOurs(): Square = Square(ordinal)

private fun Square.toLib(): LibSquare = LibSquare.squareAt(index)

private fun LibPiece.toOurs(): Piece? {
    if (this == LibPiece.NONE) return null
    val type = when (pieceType) {
        LibPieceType.KING -> PieceType.King
        LibPieceType.QUEEN -> PieceType.Queen
        LibPieceType.ROOK -> PieceType.Rook
        LibPieceType.BISHOP -> PieceType.Bishop
        LibPieceType.KNIGHT -> PieceType.Knight
        LibPieceType.PAWN -> PieceType.Pawn
        else -> return null
    }
    return Piece(type, pieceSide.toOurs())
}

private fun LibMove.toOurs(): Move {
    val promo = if (promotion == LibPiece.NONE) null else promotion.toOurs()?.type
    return Move(from.toOurs(), to.toOurs(), promo)
}

private fun Move.toLib(): LibMove {
    // Promotion piece colour must match the mover; derive it from the destination rank.
    val promo = promotion?.let { type ->
        val side = if (to.rank == 7) LibSide.WHITE else LibSide.BLACK
        LibPiece.make(side, type.toLib())
    }
    return if (promo != null) LibMove(from.toLib(), to.toLib(), promo) else LibMove(from.toLib(), to.toLib())
}

private fun PieceType.toLib(): LibPieceType = when (this) {
    PieceType.King -> LibPieceType.KING
    PieceType.Queen -> LibPieceType.QUEEN
    PieceType.Rook -> LibPieceType.ROOK
    PieceType.Bishop -> LibPieceType.BISHOP
    PieceType.Knight -> LibPieceType.KNIGHT
    PieceType.Pawn -> LibPieceType.PAWN
}
