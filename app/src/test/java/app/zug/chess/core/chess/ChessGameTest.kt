package app.zug.chess.core.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessGameTest {
    private fun sq(name: String) = Square.fromName(name)!!

    private fun ChessGame.play(vararg ucis: String): ChessGame {
        for (u in ucis) assertTrue("Illegal move $u in ${fen}", move(u) is MoveResult.Played)
        return this
    }

    private fun fen(fen: String) = ChessGame.fromFen(fen)!!

    @Test
    fun startPosition() {
        val g = ChessGame()
        assertEquals(Side.White, g.sideToMove)
        assertEquals(20, g.legalMoves().size)
        assertEquals(setOf(sq("e3"), sq("e4")), g.legalTargets(sq("e2")).toSet())
        assertEquals(Piece(PieceType.King, Side.White), g.state.pieceAt(sq("e1")))
        assertEquals(Piece(PieceType.Queen, Side.Black), g.state.pieceAt(sq("d8")))
        assertNull(g.state.pieceAt(sq("e4")))
        assertNull(g.result)
        assertFalse(g.canUndo)
    }

    @Test
    fun squareIndexing() {
        assertEquals(0, sq("a1").index)
        assertEquals(63, sq("h8").index)
        assertEquals("e4", Square.of(4, 3).name)
    }

    @Test
    fun illegalMoveRejected() {
        val g = ChessGame()
        assertEquals(MoveResult.Illegal, g.move("e2e5"))
        assertEquals(MoveResult.Illegal, g.move("zz"))
        assertEquals(MoveResult.Illegal, g.move("e7e5")) // not black's turn
        assertEquals(Side.White, g.sideToMove)
    }

    @Test
    fun castleKingside() {
        val g = fen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val r = g.move("e1g1") as MoveResult.Played
        assertEquals("O-O", r.record.san)
        assertTrue(r.record.isCastle)
        assertEquals(Piece(PieceType.King, Side.White), g.state.pieceAt(sq("g1")))
        assertEquals(Piece(PieceType.Rook, Side.White), g.state.pieceAt(sq("f1")))
        assertNull(g.state.pieceAt(sq("h1")))
    }

    @Test
    fun castleQueenside() {
        val g = fen("r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1")
        val r = g.move("e8c8") as MoveResult.Played
        assertEquals("O-O-O", r.record.san)
        assertEquals(Piece(PieceType.King, Side.Black), g.state.pieceAt(sq("c8")))
        assertEquals(Piece(PieceType.Rook, Side.Black), g.state.pieceAt(sq("d8")))
        assertNull(g.state.pieceAt(sq("a8")))
    }

    @Test
    fun cannotCastleThroughCheck() {
        val g = fen("4k3/8/8/8/8/5r2/8/4K2R w K - 0 1")
        assertEquals(MoveResult.Illegal, g.move("e1g1"))
    }

    @Test
    fun enPassant() {
        val g = ChessGame().play("e2e4", "a7a6", "e4e5", "d7d5")
        assertTrue(sq("d6") in g.legalTargets(sq("e5")))
        val r = g.move("e5d6") as MoveResult.Played
        assertTrue(r.record.isEnPassant)
        assertEquals("exd6", r.record.san)
        assertEquals(Piece(PieceType.Pawn, Side.Black), r.record.captured)
        assertNull(g.state.pieceAt(sq("d5")))
        assertEquals(Piece(PieceType.Pawn, Side.White), g.state.pieceAt(sq("d6")))
        // and it can be undone
        assertTrue(g.undo())
        assertEquals(Piece(PieceType.Pawn, Side.Black), g.state.pieceAt(sq("d5")))
    }

    @Test
    fun promotionAndUnderpromotion() {
        val g = fen("8/P6k/8/8/8/8/8/K7 w - - 0 1")
        assertTrue(g.isPromotion(sq("a7"), sq("a8")))
        assertEquals(4, g.legalMoves(sq("a7")).size)
        // promotion piece required
        assertEquals(MoveResult.Illegal, g.move(sq("a7"), sq("a8"), null))

        val queen = (fen("8/P6k/8/8/8/8/8/K7 w - - 0 1").move("a7a8q") as MoveResult.Played).record
        assertEquals("a8=Q", queen.san)

        val knight = g.move(sq("a7"), sq("a8"), PieceType.Knight) as MoveResult.Played
        assertEquals("a8=N", knight.record.san)
        assertEquals(Piece(PieceType.Knight, Side.White), g.state.pieceAt(sq("a8")))
        assertNull(g.state.pieceAt(sq("a7")))
    }

    @Test
    fun blackPromotionKeepsColour() {
        val h = fen("7k/8/8/8/8/8/p7/4K3 b - - 0 1")
        val r = h.move("a2a1r") as MoveResult.Played
        assertEquals("a1=R+", r.record.san)
        assertEquals(Piece(PieceType.Rook, Side.Black), h.state.pieceAt(sq("a1")))
    }

    @Test
    fun foolsMate() {
        val g = ChessGame().play("f2f3", "e7e5", "g2g4")
        val last = g.move("d8h4") as MoveResult.Played
        assertEquals("Qh4#", last.record.san)
        assertTrue(g.isCheck)
        assertTrue(g.isCheckmate)
        assertEquals(GameResult(Side.Black, GameEnd.Checkmate), g.result)
        assertEquals(last.result, g.result)
        assertEquals(sq("e1"), g.state.checkSquare)
        assertEquals(Move(sq("d8"), sq("h4")), g.state.lastMove)
        assertTrue(g.legalMoves().isEmpty())
        assertEquals("0-1", g.result!!.pgn)
    }

    @Test
    fun stalemate() {
        val g = fen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertTrue(g.isStalemate)
        assertFalse(g.isCheck)
        assertEquals(GameResult(null, GameEnd.Stalemate), g.result)
        // reach it by a move
        val h = fen("7k/8/5QK1/8/8/8/8/8 w - - 0 1")
        h.play("f6f7")
        assertEquals(GameEnd.Stalemate, h.result!!.reason)
    }

    @Test
    fun insufficientMaterial() {
        assertEquals(GameEnd.InsufficientMaterial, fen("8/8/4k3/8/8/3K4/8/8 w - - 0 1").result!!.reason)
        assertEquals(GameEnd.InsufficientMaterial, fen("8/8/4k3/8/8/3KN3/8/8 w - - 0 1").result!!.reason)
        assertNull(fen("8/8/4k3/8/8/3KR3/8/8 w - - 0 1").result)
    }

    @Test
    fun fiftyMoveRule() {
        val g = fen("8/8/4k3/8/8/3KR3/8/8 w - - 99 80")
        assertNull(g.result)
        g.play("e3e4")
        assertEquals(GameEnd.FiftyMoves, g.result!!.reason)
    }

    @Test
    fun threefoldRepetition() {
        val g = ChessGame()
        g.play("g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1")
        assertNull(g.result)
        g.play("f6g8")
        assertEquals(GameResult(null, GameEnd.Repetition), g.result)
        g.undo()
        assertNull(g.result)
    }

    @Test
    fun sanDisambiguation() {
        // Two rooks can reach d1 -> file letter; knights from rank -> rank digit.
        val g = fen("4k3/8/8/8/8/8/K7/R6R w - - 0 1")
        val san = (g.move("a1d1") as MoveResult.Played).record.san
        assertEquals("Rad1", san)

        val k = fen("4k3/8/2N5/8/2N5/8/8/4K3 w - - 0 1")
        assertEquals("N6e5", (k.move("c6e5") as MoveResult.Played).record.san)
    }

    @Test
    fun sanCaptureAndCheck() {
        val g = ChessGame().play("e2e4", "d7d5")
        val cap = g.move("e4d5") as MoveResult.Played
        assertEquals("exd5", cap.record.san)
        g.play("d8d5")
        val san = (g.move("b1c3") as MoveResult.Played).record.san
        assertEquals("Nc3", san)
        assertEquals(listOf("e4", "d5", "exd5", "Qxd5", "Nc3"), g.sanHistory)
    }

    @Test
    fun checkSuffix() {
        val g = fen("4k3/8/8/8/8/8/8/R3K3 w - - 0 1")
        assertEquals("Ra8+", (g.move("a1a8") as MoveResult.Played).record.san)
    }

    @Test
    fun undoRestoresEverything() {
        val g = ChessGame()
        val startFen = g.fen
        g.play("e2e4", "e7e5")
        assertTrue(g.undo())
        assertTrue(g.undo())
        assertFalse(g.undo())
        assertEquals(startFen, g.fen)
        assertTrue(g.sanHistory.isEmpty())
        assertNull(g.lastMove)
    }

    @Test
    fun invalidFen() {
        assertNull(ChessGame.fromFen("not a fen"))
        assertNull(ChessGame.fromFen("8/8/8/8/8/8/8/8 w - - 0 1"))
    }

    @Test
    fun pgnOutputAndRoundTrip() {
        val g = ChessGame().play("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6")
        val pgn = g.toPgn(mapOf("White" to "Naman", "Black" to "Bot", "Event" to "Casual"))
        assertTrue(pgn.contains("[White \"Naman\"]"))
        assertTrue(pgn.contains("[Result \"*\"]"))
        assertTrue(pgn.trimEnd().endsWith("1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 *"))

        val back = ChessGame.fromPgn(pgn)
        assertNotNull(back)
        assertEquals(g.fen, back!!.fen)
        assertEquals(g.sanHistory, back.sanHistory)
        assertEquals("Naman", back.headers["White"])
        assertEquals(pgn, back.toPgn())
    }

    @Test
    fun pgnRoundTripWithMateSpecialMovesAndNoise() {
        val g = ChessGame().play("f2f3", "e7e5", "g2g4", "d8h4")
        val pgn = g.toPgn()
        assertTrue(pgn.contains("[Result \"0-1\"]"))
        assertTrue(pgn.trimEnd().endsWith("1. f3 e5 2. g4 Qh4# 0-1"))
        assertEquals(g.fen, ChessGame.fromPgn(pgn)!!.fen)

        val messy = """
            [Event "x"]

            1. e4 {best by test} e5 $1 (1... c5 2. Nf3) 2. Nf3 ; comment
            Nc6 3. Bb5 1-0
        """.trimIndent()
        val parsed = ChessGame.fromPgn(messy)!!
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6", "Bb5"), parsed.sanHistory)

        assertNull(ChessGame.fromPgn("1. e4 e4"))
    }

    @Test
    fun pgnFromCustomFenAndCastling() {
        val g = fen("r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 7").play("e8g8", "e1c1")
        val pgn = g.toPgn()
        assertTrue(pgn.contains("[SetUp \"1\"]"))
        assertTrue(pgn.contains("7... O-O 8. O-O-O"))
        assertEquals(g.fen, ChessGame.fromPgn(pgn)!!.fen)
    }

    @Test
    fun materialBalance() {
        val start = ChessGame().materialBalance()
        assertEquals(0, start.difference)
        assertTrue(start.capturedByWhite.isEmpty())

        val g = ChessGame().play("e2e4", "d7d5", "e4d5", "d8d5", "b1c3", "d5a5")
        val m = g.materialBalance()
        assertEquals(listOf(PieceType.Pawn), m.capturedByWhite)
        assertEquals(listOf(PieceType.Pawn), m.capturedByBlack)
        assertEquals(0, m.difference)

        val i = ChessGame().play("e2e4", "d7d5", "e4d5", "d8d5", "b1c3", "d5g2")
        assertEquals(-1, i.materialBalance().difference)
        i.play("c3b5", "g2h1")
        val im = i.materialBalance()
        assertEquals(listOf(PieceType.Pawn), im.capturedByWhite)
        assertEquals(listOf(PieceType.Pawn, PieceType.Pawn, PieceType.Rook), im.capturedByBlack)
        assertEquals(-6, im.difference)
    }

    @Test
    fun materialBalanceCountsPromotion() {
        val g = fen("7k/P7/8/8/8/8/8/K7 w - - 0 1")
        assertEquals(1, g.materialBalance().difference)
        g.move(sq("a7"), sq("a8"), PieceType.Queen)
        assertEquals(9, g.materialBalance().difference)
    }
}
