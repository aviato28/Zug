package app.zug.chess.core.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Move generation checked through our own ChessGame API (legalMoves + move + undo). */
class PerftTest {
    private fun perft(g: ChessGame, depth: Int): Long {
        val moves = g.legalMoves()
        if (depth == 1) return moves.size.toLong()
        var n = 0L
        for (m in moves) {
            val r = g.move(m.from, m.to, m.promotion)
            assertTrue("legal move rejected: $m in ${g.fen}", r is MoveResult.Played)
            n += perft(g, depth - 1)
            assertTrue(g.undo())
        }
        return n
    }

    private fun check(fen: String, vararg expected: Long) {
        val g = ChessGame.fromFen(fen)!!
        expected.forEachIndexed { i, e ->
            val before = g.fen
            assertEquals("perft ${i + 1} of $fen", e, perft(g, i + 1))
            assertEquals(before, g.fen)
        }
    }

    @Test fun startpos() = check(ChessGame().fen, 20, 400, 8902, 197281)

    @Test fun kiwipete() =
        check("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", 48, 2039, 97862)

    @Test fun position3() = check("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", 14, 191, 2812, 43238)

    @Test fun position4() =
        check("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", 6, 264, 9467)

    @Test fun position5() = check("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 44, 1486, 62379)

    private val tricky = listOf(
        "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
        "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1",
        "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8",
        "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1",
        "r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1",
    )

    @Test fun moveUndoRestoresFenEverywhere() {
        for (f in tricky) {
            val g = ChessGame.fromFen(f)!!
            val start = g.fen
            for (m in g.legalMoves()) {
                g.move(m.from, m.to, m.promotion)
                g.undo()
                assertEquals("$m from $f", start, g.fen)
            }
        }
    }

    @Test fun sanAndUciRoundTrip() {
        for (f in tricky) {
            val g = ChessGame.fromFen(f)!!
            for (m in g.legalMoves()) {
                val uci = m.uci
                val g2 = ChessGame.fromFen(f)!!
                assertTrue("uci $uci in $f", g2.move(uci) is MoveResult.Played)
                val san = g2.sanHistory.single()
                val pgn = "[SetUp \"1\"]\n[FEN \"$f\"]\n\n1. $san *\n"
                val g3 = ChessGame.fromPgn(pgn)
                assertNotNull("san $san in $f", g3)
                assertEquals("san $san in $f", g2.fen, g3!!.fen)
            }
        }
    }

    @Test fun results() {
        assertEquals(GameEnd.Checkmate, ChessGame.fromFen("7k/6Q1/6K1/8/8/8/8/8 b - - 0 1")!!.result!!.reason)
        assertEquals(GameEnd.Stalemate, ChessGame.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")!!.result!!.reason)
        assertEquals(GameEnd.InsufficientMaterial, ChessGame.fromFen("8/8/4k3/8/8/3K4/8/8 w - - 0 1")!!.result!!.reason)
        assertEquals(GameEnd.FiftyMoves, ChessGame.fromFen("8/8/4k3/8/8/3KR3/8/8 w - - 100 80")!!.result!!.reason)
    }
}
