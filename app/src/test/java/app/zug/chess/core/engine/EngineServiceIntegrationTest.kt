package app.zug.chess.core.engine

import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Runs against a local Stockfish (e.g. `apt install stockfish`); skipped when none is found. */
class EngineServiceIntegrationTest {
    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    private fun binary(): File? {
        val candidates = listOfNotNull(System.getenv("ZUG_STOCKFISH"), "/usr/games/stockfish", "/usr/bin/stockfish", "/usr/local/bin/stockfish")
        return candidates.map { File(it) }.firstOrNull { it.canExecute() }
    }

    private fun engine(): EngineService {
        val bin = binary()
        assumeTrue("no local stockfish binary", bin != null)
        return EngineService(binary = { bin }, dispatcher = Dispatchers.IO)
    }

    @Test
    fun missingBinaryIsUnavailableNotACrash() = runBlocking {
        val e = EngineService(binary = { File("/nonexistent/stockfish") }, dispatcher = Dispatchers.IO)
        assertFalse(e.isAvailable)
        assertTrue(e.analyse(start, 5).isEmpty())
        val failed = runCatching { e.bestMove(start, SearchLimits.depth(5)) }.exceptionOrNull()
        assertTrue(failed is EngineUnavailableException)
    }

    @Test
    fun analysesWithMultiPv() = runBlocking {
        val e = engine()
        try {
            val lines = e.analyse(start, depth = 8, multiPv = 3)
            assertEquals(3, lines.size)
            assertEquals(listOf(1, 2, 3), lines.map { it.multiPv })
            assertTrue(lines.all { it.pv.isNotEmpty() && it.depth >= 8 })
            assertTrue(uciPvToSan(start, lines[0].pv).isNotEmpty())
        } finally {
            e.shutdown()
        }
    }

    @Test
    fun findsMateInOne() = runBlocking {
        val e = engine()
        try {
            // Back-rank mate: Ra8#
            val fen = "6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1"
            assertEquals("a1a8", e.bestMove(fen, SearchLimits.depth(6)).uci)
            assertEquals(Score.Mate(1), e.analyse(fen, 6).first().score)
        } finally {
            e.shutdown()
        }
    }

    @Test
    fun cancellationStopsSearchAndEngineStaysUsable() = runBlocking {
        val e = engine()
        try {
            val job = async { e.analyse(start, SearchLimits.movetime(60_000)) }
            delay(300)
            job.cancelAndJoin()
            val m = e.bestMove(start, SearchLimits.depth(4))
            assertTrue(m.uci.length >= 4)
        } finally {
            e.shutdown()
        }
    }

    @Test
    fun restartsAfterProcessDies() = runBlocking {
        val e = engine()
        try {
            e.analyse(start, 3)
            e.shutdown()
            assertEquals(1, e.analyse(start, 3).size)
        } finally {
            e.shutdown()
        }
    }

    @Test
    fun botPlaysLegalMovesAtEveryLevel() = runBlocking {
        val e = engine()
        try {
            val bot = Bot(e, Random(1), { 0L }, { })
            for (level in BotLevel.entries) {
                val move = bot.chooseMove(start, level)
                assertTrue("level ${level.level}", move != null && move.uci in legalUci())
            }
            // Switching modes back and forth keeps working.
            assertTrue(bot.chooseMove(start, BotLevel.L1) != null)
        } finally {
            e.shutdown()
        }
    }

    private fun legalUci(): Set<String> =
        app.zug.chess.core.chess.ChessGame.fromFen(start)!!.legalMoves().map { it.uci }.toSet()
}
