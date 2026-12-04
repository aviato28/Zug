package app.zug.chess.core.engine

import app.zug.chess.core.engine.UciParser.Bound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UciParserTest {
    @Test
    fun parsesFullInfoLine() {
        val i = UciParser.parseInfo(
            "info depth 12 seldepth 16 multipv 2 score cp 34 nodes 123456 nps 800000 hashfull 12 tbhits 0 time 154 pv e2e4 e7e5 g1f3",
        )!!
        assertEquals(12, i.depth)
        assertEquals(2, i.multiPv)
        assertEquals(Score.Cp(34), i.score)
        assertEquals(Bound.Exact, i.bound)
        assertEquals(123456L, i.nodes)
        assertEquals(800000L, i.nps)
        assertEquals(154L, i.timeMs)
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), i.pv)
    }

    @Test
    fun multipvDefaultsToOne() {
        assertEquals(1, UciParser.parseInfo("info depth 1 score cp 0 pv e2e4")!!.multiPv)
    }

    @Test
    fun parsesNegativeCp() {
        assertEquals(Score.Cp(-250), UciParser.parseInfo("info depth 5 score cp -250 pv a7a6")!!.score)
    }

    @Test
    fun parsesMateScores() {
        assertEquals(Score.Mate(3), UciParser.parseInfo("info depth 9 score mate 3 pv d1h5")!!.score)
        assertEquals(Score.Mate(-2), UciParser.parseInfo("info depth 9 score mate -2 pv d8h4")!!.score)
    }

    @Test
    fun parsesBounds() {
        assertEquals(Bound.Lower, UciParser.parseInfo("info depth 4 score cp 50 lowerbound nodes 10 pv e2e4")!!.bound)
        assertEquals(Bound.Upper, UciParser.parseInfo("info depth 4 score cp 50 upperbound nodes 10 pv e2e4")!!.bound)
    }

    @Test
    fun skipsWdl() {
        val i = UciParser.parseInfo("info depth 10 score cp 20 wdl 400 500 100 nodes 99 pv e2e4")!!
        assertEquals(99L, i.nodes)
        assertEquals(listOf("e2e4"), i.pv)
    }

    @Test
    fun parsesPromotionInPv() {
        assertEquals(listOf("a7a8q", "e8d7"), UciParser.parseInfo("info depth 3 score cp 900 pv a7a8q e8d7")!!.pv)
    }

    @Test
    fun infoWithoutPvHasEmptyPv() {
        assertTrue(UciParser.parseInfo("info depth 1 score cp 10")!!.pv.isEmpty())
    }

    @Test
    fun ignoresNonScoreInfoLines() {
        assertNull(UciParser.parseInfo("info string NNUE evaluation using nn-1234.nnue"))
        assertNull(UciParser.parseInfo("info depth 5 currmove e2e4 currmovenumber 1"))
        assertNull(UciParser.parseInfo("info nodes 100 nps 1000"))
        assertNull(UciParser.parseInfo("bestmove e2e4"))
        assertNull(UciParser.parseInfo(""))
        assertNull(UciParser.parseInfo("info depth 3 score foo 3 pv e2e4"))
        assertNull(UciParser.parseInfo("info depth 3 score cp pv e2e4"))
    }

    @Test
    fun toleratesExtraWhitespace() {
        val i = UciParser.parseInfo("  info  depth  3  score  cp  7  pv  e2e4  ")!!
        assertEquals(3, i.depth)
        assertEquals(listOf("e2e4"), i.pv)
    }

    @Test
    fun parsesBestMove() {
        assertEquals(UciParser.BestMove("e2e4", "e7e5"), UciParser.parseBestMove("bestmove e2e4 ponder e7e5"))
        assertEquals(UciParser.BestMove("e2e4", null), UciParser.parseBestMove("bestmove e2e4"))
        assertEquals(UciParser.BestMove("e7e8q", null), UciParser.parseBestMove("bestmove e7e8q"))
    }

    @Test
    fun bestMoveNoneHasNullUci() {
        assertNotNull(UciParser.parseBestMove("bestmove (none)"))
        assertNull(UciParser.parseBestMove("bestmove (none)")!!.uci)
    }

    @Test
    fun bestMoveRejectsOtherLines() {
        assertNull(UciParser.parseBestMove("bestmove"))
        assertNull(UciParser.parseBestMove("readyok"))
    }

    @Test
    fun handshakeLines() {
        assertTrue(UciParser.isUciOk("uciok"))
        assertTrue(UciParser.isUciOk("uciok\r"))
        assertTrue(UciParser.isReadyOk("readyok"))
        assertTrue(!UciParser.isReadyOk("uciok"))
    }

    @Test
    fun buildsCommands() {
        assertEquals("position fen 8/8/8/8/8/8/8/K6k w - - 0 1", UciParser.positionCommand("8/8/8/8/8/8/8/K6k w - - 0 1"))
        assertEquals("position startpos moves e2e4 e7e5", UciParser.positionCommand("startpos", listOf("e2e4", "e7e5")))
        assertEquals("go depth 12", UciParser.goCommand(SearchLimits.depth(12)))
        assertEquals("go movetime 500", UciParser.goCommand(SearchLimits.movetime(500)))
        assertEquals("go nodes 10000", UciParser.goCommand(SearchLimits.nodes(10000)))
        assertEquals("go depth 8 movetime 1000", UciParser.goCommand(SearchLimits(depth = 8, movetimeMs = 1000)))
        assertEquals("setoption name MultiPV value 3", UciParser.setOptionCommand("MultiPV", "3"))
        assertEquals("setoption name Clear Hash", UciParser.setOptionCommand("Clear Hash", null))
    }

    @Test
    fun scoreToCentipawns() {
        assertEquals(120, Score.Cp(120).toCentipawns())
        assertTrue(Score.Mate(2).toCentipawns() > Score.Mate(5).toCentipawns())
        assertTrue(Score.Mate(5).toCentipawns() > 50_000)
        assertTrue(Score.Mate(-2).toCentipawns() < Score.Mate(-5).toCentipawns())
        assertTrue(Score.Mate(-5).toCentipawns() < -50_000)
    }

    @Test
    fun pvToSan() {
        val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        assertEquals(listOf("e4", "e5", "Nf3"), uciPvToSan(start, listOf("e2e4", "e7e5", "g1f3")))
        // stops at the first illegal move
        assertEquals(listOf("e4"), uciPvToSan(start, listOf("e2e4", "e2e4", "g1f3")))
        assertTrue(uciPvToSan("not a fen", listOf("e2e4")).isEmpty())
        assertEquals(listOf("e4"), PvLine(1, 1, Score.Cp(0), listOf("e2e4")).toSan(start))
    }
}
