package app.zug.chess.core.analysis

import app.zug.chess.core.data.db.Game
import app.zug.chess.core.data.db.GameDao
import app.zug.chess.core.data.db.MoveAnalysis
import app.zug.chess.core.data.db.MoveAnalysisDao
import app.zug.chess.core.data.db.PersonalPuzzle
import app.zug.chess.core.data.db.PersonalPuzzleDao
import app.zug.chess.core.data.games.GameRepository
import app.zug.chess.core.engine.PvLine
import app.zug.chess.core.engine.Score
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeGameDao(var game: Game) : GameDao {
    override suspend fun insert(game: Game): Long = game.id
    override suspend fun update(game: Game) { this.game = game }
    override suspend fun get(id: Long): Game? = game.takeIf { it.id == id }
    override fun observeAll(): Flow<List<Game>> = emptyFlow()
    override suspend fun markAnalysed(id: Long) { game = game.copy(analysed = true) }
    override suspend fun delete(id: Long) = Unit
}

private class FakeMoveDao : MoveAnalysisDao {
    var rows: List<MoveAnalysis> = emptyList()
    override suspend fun insertAll(moves: List<MoveAnalysis>) { rows = moves }
    override suspend fun forGame(gameId: Long) = rows
    override fun observeForGame(gameId: Long): Flow<List<MoveAnalysis>> = emptyFlow()
}

private class FakePuzzleDao : PersonalPuzzleDao {
    val items = mutableListOf<PersonalPuzzle>()
    override suspend fun insert(puzzle: PersonalPuzzle): Long { items += puzzle; return items.size.toLong() }
    override suspend fun get(id: Long): PersonalPuzzle? = items.getOrNull(id.toInt() - 1)
    override fun observeAll(): Flow<List<PersonalPuzzle>> = emptyFlow()
}

/** Answers from a script keyed by FEN; the side to move's score and best line. */
private class FakeEvaluator(
    private val script: Map<String, PvLine>,
    override val isAvailable: Boolean = true,
) : PositionEvaluator {
    var calls = 0
    override suspend fun analyse(fen: String, depth: Int, multiPv: Int): List<PvLine> {
        calls++
        return script[fen]?.let { listOf(it) } ?: emptyList()
    }
}

class GameAnalyzerTest {
    // 1. e4 e5 2. Qh5 Nc6 with the user playing White.
    private val pgn = "1. e4 e5 2. Qh5 Nc6 *"
    private val replay = GameReplay.fromPgn(pgn)!!

    private fun line(score: Score, vararg pv: String) = PvLine(1, 16, score, pv.toList())

    private fun script(): Map<String, PvLine> = mapOf(
        replay.fens[0] to line(Score.Cp(20), "e2e4"),
        // Black to move, equal-ish; e5 is not best, and it is a real blunder for the bot.
        replay.fens[1] to line(Score.Cp(20), "c7c5"),
        // White to move and winning big; the best move is Nf3, the user plays Qh5.
        replay.fens[2] to line(Score.Cp(600), "g1f3", "b8c6", "f1c4"),
        // Black to move after Qh5: Black is now slightly better.
        replay.fens[3] to line(Score.Cp(100), "b8c6"),
        // White to move after Nc6: -100 for White.
        replay.fens[4] to line(Score.Cp(-100), "h5f7"),
    )

    private fun setup(evaluator: PositionEvaluator, analysed: Boolean = false): Triple<GameAnalyzer, FakeMoveDao, FakePuzzleDao> {
        val gameDao = FakeGameDao(Game(1, pgn, "*", 3, "white", "15+10", 0L, analysed))
        val moves = FakeMoveDao()
        val puzzles = FakePuzzleDao()
        return Triple(GameAnalyzer(GameRepository(gameDao), moves, puzzles, evaluator), moves, puzzles)
    }

    @Test
    fun classifiesMovesAndStoresWhitePerspectiveEvals() = runTest {
        val (analyzer, moves, _) = setup(FakeEvaluator(script()))
        val events = analyzer.analyse(1).toList()

        assertTrue(events.last() is AnalysisProgress.Finished)
        val rows = moves.rows
        assertEquals(4, rows.size)
        assertEquals(listOf("best", "blunder", "blunder", "best"), rows.map { it.classification })
        assertEquals("e2e4", rows[0].bestMoveUci)
        assertEquals("g1f3", rows[2].bestMoveUci)
        // After ply 1 Black is to move with +20 -> White's view is -20.
        assertEquals(-20, rows[0].evalCp)
        // After ply 2 White to move with +600.
        assertEquals(600, rows[1].evalCp)
        // After ply 3 Black to move with +100 -> White's view is -100.
        assertEquals(-100, rows[2].evalCp)
    }

    @Test
    fun createsPuzzlesOnlyForTheUsersSide() = runTest {
        val (analyzer, _, puzzles) = setup(FakeEvaluator(script()))
        analyzer.analyse(1).toList()

        // Ply 2 (the bot's e5) is a blunder too but gets no puzzle.
        assertEquals(1, puzzles.items.size)
        val puzzle = puzzles.items.single()
        assertEquals(3, puzzle.ply)
        assertEquals(replay.fens[2], puzzle.fen)
        assertEquals("g1f3 b8c6 f1c4", puzzle.solutionUci)
    }

    @Test
    fun marksTheGameAnalysedAndSkipsASecondRun() = runTest {
        val evaluator = FakeEvaluator(script())
        val (analyzer, _, _) = setup(evaluator)
        analyzer.analyse(1).toList()
        val callsAfterFirst = evaluator.calls

        val second = analyzer.analyse(1).toList()
        assertEquals(listOf<AnalysisProgress>(AnalysisProgress.Skipped), second)
        assertEquals(callsAfterFirst, evaluator.calls)
    }

    @Test
    fun reportsProgressThroughEveryPosition() = runTest {
        val (analyzer, _, _) = setup(FakeEvaluator(script()))
        val running = analyzer.analyse(1).toList().filterIsInstance<AnalysisProgress.Running>()
        assertEquals(0, running.first().done)
        assertEquals(4, running.last().done)
        assertTrue(running.all { it.total == 4 })
    }

    @Test
    fun engineUnavailableStoresNothing() = runTest {
        val (analyzer, moves, puzzles) = setup(FakeEvaluator(emptyMap(), isAvailable = false))
        val events = analyzer.analyse(1).toList()
        assertEquals(listOf<AnalysisProgress>(AnalysisProgress.EngineUnavailable), events)
        assertTrue(moves.rows.isEmpty())
        assertTrue(puzzles.items.isEmpty())
    }

    @Test
    fun engineDroppingMidGameStoresNothing() = runTest {
        val partial = script().filterKeys { it != replay.fens[3] }
        val (analyzer, moves, _) = setup(FakeEvaluator(partial))
        val events = analyzer.analyse(1).toList()
        assertEquals(AnalysisProgress.EngineUnavailable, events.last())
        assertTrue(moves.rows.isEmpty())
    }

    @Test
    fun solutionLineKeepsUpToThreeUserMoves() {
        assertEquals("a", GameAnalyzer.solutionLine(listOf("a")))
        assertEquals("a b c", GameAnalyzer.solutionLine(listOf("a", "b", "c")))
        assertEquals("a b c d e", GameAnalyzer.solutionLine(listOf("a", "b", "c", "d", "e", "f", "g", "h")))
    }

    @Test
    fun analysesAGameThatStartsFromAFenHeader() = runTest {
        val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        val fenPgn = "[SetUp \"1\"]\n[FEN \"$fen\"]\n\n1... e5 2. Nf3 *"
        val fenReplay = GameReplay.fromPgn(fenPgn)!!
        assertEquals(fen, fenReplay.fens[0])
        assertEquals(2, fenReplay.plyCount)
        assertEquals(false, fenReplay.whiteMovesFirst)

        val evaluator = FakeEvaluator(
            mapOf(
                fenReplay.fens[0] to line(Score.Cp(30), "e7e5"),
                fenReplay.fens[1] to line(Score.Cp(-30), "g1f3"),
                fenReplay.fens[2] to line(Score.Cp(30), "b8c6"),
            ),
        )
        val gameDao = FakeGameDao(Game(1, fenPgn, "*", 3, "black", "none", 0L, false))
        val moves = FakeMoveDao()
        val analyzer = GameAnalyzer(GameRepository(gameDao), moves, FakePuzzleDao(), evaluator)

        val events = analyzer.analyse(1).toList()

        assertTrue(events.last() is AnalysisProgress.Finished)
        assertEquals(3, evaluator.calls)
        // Black to move first: +30 for Black is -30 for White; after e5 White to move at -30 is -30 for White.
        assertEquals(listOf(-30, -30), moves.rows.map { it.evalCp })
        assertEquals(listOf("best", "best"), moves.rows.map { it.classification })
    }
}
