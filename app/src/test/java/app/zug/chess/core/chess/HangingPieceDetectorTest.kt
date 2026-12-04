package app.zug.chess.core.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HangingPieceDetectorTest {
    private fun hanging(fen: String, side: Side) =
        HangingPieceDetector.hangingPieces(ChessGame.fromFen(fen)!!.state, side)

    @Test
    fun startPositionHasNothingHanging() {
        val state = ChessGame().state
        assertTrue(HangingPieceDetector.hangingPieces(state, Side.White).isEmpty())
        assertTrue(HangingPieceDetector.hangingPieces(state, Side.Black).isEmpty())
    }

    @Test
    fun undefendedKnightAttackedByBishop() {
        // Black bishop h5 hits the white knight f3 along the diagonal.
        val h = hanging("4k3/8/8/7b/8/5N2/8/4K3 w - - 0 1", Side.White)
        assertEquals(1, h.size)
        assertEquals(Square.fromName("f3"), h[0].square)
        assertEquals(PieceType.Knight, h[0].piece.type)
        assertEquals(false, h[0].defended)
    }

    @Test
    fun defendedEqualTradeIsNotHanging() {
        // Knight f3 attacked by bishop h5, defended by pawn g2.
        assertTrue(hanging("4k3/8/8/7b/8/5N2/6P1/4K3 w - - 0 1", Side.White).isEmpty())
    }

    @Test
    fun defendedPieceAttackedByLowerValuePieceIsHanging() {
        // Rook d4 is defended by the king on c3 but attacked by the black pawn e5.
        val h = hanging("4k3/8/8/4p3/3R4/2K5/8/8 w - - 0 1", Side.White)
        assertEquals(1, h.size)
        assertEquals(PieceType.Rook, h[0].piece.type)
        assertTrue(h[0].defended)
    }

    @Test
    fun attackedMoreTimesThanDefended() {
        // Pawn d4 attacked by queen d7 backed by rook d8 (battery), defended once by the pawn c3.
        val h = hanging("3rk3/3q4/8/8/3P4/2P5/8/4K3 w - - 0 1", Side.White)
        assertEquals(listOf(Square.fromName("d4")), h.map { it.square })
    }

    @Test
    fun defendedOnceAttackedOnceByEqualValueIsFine() {
        // White rook d4 defended by king e3, attacked once by rook d8.
        assertTrue(hanging("3rk3/8/8/8/3R4/4K3/8/8 w - - 0 1", Side.White).isEmpty())
    }

    @Test
    fun kingDoesNotCountAsAttackerOfDefendedPiece() {
        // Black king e5 touches white pawn d4, which is defended by pawn c3: not hanging.
        assertTrue(hanging("8/8/8/4k3/3P4/2P5/8/4K3 w - - 0 1", Side.White).isEmpty())
    }

    @Test
    fun kingAttacksUndefendedPiece() {
        val h = hanging("8/8/8/4k3/3N4/8/8/4K3 w - - 0 1", Side.White)
        assertEquals(1, h.size)
        assertEquals(Square.fromName("d4"), h[0].square)
    }

    @Test
    fun movedPieceItselfEnPrise() {
        val g = ChessGame()
        g.move("e2e4"); g.move("e7e5")
        g.move("d1h5") // queen out, attacked by nothing yet
        assertNull(HangingPieceDetector.worstHanging(g.state, Side.White))
        g.move("g7g6") // attacks the queen with a pawn
        val worst = HangingPieceDetector.worstHanging(g.state, Side.White)
        assertEquals(PieceType.Queen, worst?.piece?.type)
    }

    @Test
    fun worstIsMostValuable() {
        // Black pawn e5 attacks both white queen d4 and white knight f4, nothing defended.
        val h = hanging("4k3/8/8/4p3/3Q1N2/8/8/4K3 w - - 0 1", Side.White)
        assertEquals(PieceType.Queen, h.first().piece.type)
        assertEquals(2, h.size)
    }

    @Test
    fun blackSidePawnDirection() {
        // White pawn e4 attacks black knight d5 (undefended).
        val h = hanging("4k3/8/8/3n4/4P3/8/8/4K3 b - - 0 1", Side.Black)
        assertEquals(listOf(Square.fromName("d5")), h.map { it.square })
    }
}
