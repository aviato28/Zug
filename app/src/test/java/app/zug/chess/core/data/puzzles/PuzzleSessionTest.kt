package app.zug.chess.core.data.puzzles

import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.Side
import app.zug.chess.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PuzzleSessionTest {
    private fun mv(uci: String) = Move.fromUci(uci)!!

    private fun session(row: PuzzleRow = PUZZLE_00008, maxMistakes: Int = 3) =
        PuzzleSession.create(Puzzle.from(row)!!, maxMistakes)!!

    /** Two rooks vs back rank: Ra8# and Rb8# both mate. User is white after black's setup move c7c6. */
    private val backRank = PUZZLE_00008.copy(
        id = "br",
        fen = "6k1/2p2ppp/8/8/8/8/8/RR4K1 b - - 0 1",
        moves = "c7c6 a1a8",
        themes = "mate mateIn1 oneMove",
    )

    @Test
    fun setupMoveIsAppliedAndUserToMove() {
        val s = session()
        assertEquals(Side.White, s.userSide)
        assertEquals(Side.White, s.board.sideToMove)
        assertEquals("f2g3", s.board.lastMove!!.uci)
        assertEquals(mv("e6e7"), s.expectedMove)
        assertFalse(s.isFinished)
        assertNull(s.result())
    }

    @Test
    fun solvesCleanWithAutoPlayedReplies() {
        val s = session()
        val r1 = s.submit(mv("e6e7"), 1000) as PuzzleMoveResult.Correct
        assertFalse(r1.solved)
        assertEquals("b2b1", r1.reply!!.move.uci)
        assertEquals(Side.White, s.board.sideToMove)
        assertEquals(mv("b3c1"), s.expectedMove)

        val r2 = s.submit(mv("b3c1"), 2000) as PuzzleMoveResult.Correct
        assertEquals("b1c1", r2.reply!!.move.uci)
        assertFalse(r2.solved)

        val r3 = s.submit(mv("h6c1"), 5000) as PuzzleMoveResult.Correct
        assertTrue(r3.solved)
        assertNull(r3.reply)
        assertEquals(PuzzleOutcome.SolvedClean, r3.outcome)
        assertEquals(PuzzleResult(PuzzleOutcome.SolvedClean, 4000, 0, false), s.result())
        assertNull(s.expectedMove)
    }

    @Test
    fun wrongMoveLeavesBoardAndCountsMistake() {
        val s = session()
        val fenBefore = s.fen
        val r = s.submit(mv("h6h7"), 0) as PuzzleMoveResult.Wrong
        assertEquals(1, r.mistakes)
        assertFalse(r.failed)
        assertEquals(fenBefore, s.fen)
        assertEquals(1, s.mistakes)
        assertEquals(mv("e6e7"), s.expectedMove)
    }

    @Test
    fun solvingAfterAMistakeIsSolvedWithHelp() {
        val s = session()
        s.submit(mv("h6h7"), 0)
        s.submit(mv("e6e7"), 1)
        s.submit(mv("b3c1"), 2)
        val last = s.submit(mv("h6c1"), 3) as PuzzleMoveResult.Correct
        assertEquals(PuzzleOutcome.SolvedWithHelp, last.outcome)
        assertEquals(1, s.result()!!.mistakes)
    }

    @Test
    fun hintMarksHelpAndPointsAtThePieceToMove() {
        val s = session()
        assertEquals(Square.fromName("e6"), s.hint(0))
        assertTrue(s.hintUsed)
        s.submit(mv("e6e7"), 1)
        s.submit(mv("b3c1"), 2)
        s.submit(mv("h6c1"), 3)
        assertEquals(PuzzleOutcome.SolvedWithHelp, s.outcome)
        assertTrue(s.result()!!.hintUsed)
    }

    @Test
    fun tooManyMistakesFailsThePuzzle() {
        val s = session(maxMistakes = 2)
        s.submit(mv("h6h7"), 0)
        val r = s.submit(mv("e6e5"), 10) as PuzzleMoveResult.Wrong
        assertTrue(r.failed)
        assertEquals(PuzzleOutcome.Failed, s.outcome)
        assertEquals(PuzzleMoveResult.Finished, s.submit(mv("e6e7"), 20))
    }

    @Test
    fun illegalMovesAreNotMistakes() {
        val s = session()
        assertEquals(PuzzleMoveResult.Illegal, s.submit(mv("a1a8"), 0))
        assertEquals(PuzzleMoveResult.Illegal, s.submit(mv("e6a2"), 0))
        assertEquals(0, s.mistakes)
    }

    @Test
    fun giveUpFailsAndReturnsTheRemainingSolution() {
        val s = session()
        s.submit(mv("e6e7"), 0)
        val rest = s.giveUp(500)
        assertEquals(listOf("b3c1", "b1c1", "h6c1"), rest.map { it.uci })
        assertEquals(PuzzleOutcome.Failed, s.outcome)
        assertEquals(500, s.result()!!.timeMs)
        assertTrue(s.giveUp(900).isEmpty())
        assertEquals(PuzzleMoveResult.Finished, s.submit(mv("b3c1"), 1000))
        assertNull(s.hint(1000))
    }

    @Test
    fun anyMatingMoveIsAcceptedInMatePuzzles() {
        val s = session(backRank)
        val r = s.submit(mv("b1b8"), 0) as PuzzleMoveResult.Correct
        assertTrue(r.solved)
        assertEquals(PuzzleOutcome.SolvedClean, r.outcome)
        assertTrue(r.played.san.endsWith("#"))
    }

    @Test
    fun theListedMateStillWorks() {
        val r = session(backRank).submit(mv("a1a8"), 0) as PuzzleMoveResult.Correct
        assertTrue(r.solved)
    }

    @Test
    fun nonMatingAlternativesAreWrongInMatePuzzles() {
        val s = session(backRank)
        assertTrue(s.submit(mv("b1b7"), 0) is PuzzleMoveResult.Wrong)
        assertFalse(s.isFinished)
    }

    @Test
    fun alternativeMateIsNotAcceptedWhenThePuzzleIsNotAMatePuzzle() {
        val s = session(backRank.copy(themes = "short"))
        assertTrue(s.submit(mv("b1b8"), 0) is PuzzleMoveResult.Wrong)
        assertTrue(s.submit(mv("a1a8"), 0) is PuzzleMoveResult.Correct)
    }

    @Test
    fun elapsedTimeRunsFromFirstActionAndFreezesAtTheEnd() {
        val s = session(backRank)
        assertEquals(0, s.elapsedMs(5000))
        s.start(1000)
        s.start(9999) // idempotent
        assertEquals(500, s.elapsedMs(1500))
        s.submit(mv("a1a8"), 3000)
        assertEquals(2000, s.elapsedMs(99_999))
        assertEquals(2000, s.result()!!.timeMs)
    }

    @Test
    fun timeStartsAtTheFirstSubmitWhenNotStartedExplicitly() {
        val s = session(backRank)
        s.submit(mv("b1b7"), 100)
        s.submit(mv("a1a8"), 600)
        assertEquals(500, s.result()!!.timeMs)
    }

    @Test
    fun corruptPuzzleDataGivesNoSession() {
        assertNull(PuzzleSession.create(Puzzle.from(PUZZLE_00008.copy(moves = "a8a1 e6e7"))!!))
        assertNotNull(PuzzleSession.create(Puzzle.from(PUZZLE_00008)!!))
    }

    @Test
    fun promotionsNeedAPieceToBeChosen() {
        // Black's setup move h8g8, then White promotes a7a8q.
        val row = PUZZLE_00008.copy(
            fen = "7k/P7/8/8/8/8/8/K7 b - - 0 1",
            moves = "h8g8 a7a8q",
            themes = "promotion short",
        )
        val s = session(row)
        assertTrue(s.isPromotion(Square.fromName("a7")!!, Square.fromName("a8")!!))
        assertEquals(PuzzleMoveResult.Illegal, s.submit(mv("a7a8"), 0))
        assertTrue(s.submit(mv("a7a8n"), 0) is PuzzleMoveResult.Wrong)
        assertTrue(s.submit(mv("a7a8q"), 1) is PuzzleMoveResult.Correct)
    }

    /** White's pawn on e7 promotes on e8: Queen and Rook both give mate, Knight does not. Solution lists the queen. */
    private val promoMate = PUZZLE_00008.copy(
        id = "pm",
        fen = "7k/p3P1pp/8/8/8/8/8/R5K1 b - - 0 1",
        moves = "a7a6 e7e8q",
        themes = "mate mateIn1 promotion oneMove",
    )

    @Test
    fun mateInOneAcceptsAnyMatingPromotion() {
        val queen = session(promoMate).submit(mv("e7e8q"), 0)
        assertTrue(queen is PuzzleMoveResult.Correct)
        val rook = session(promoMate).submit(mv("e7e8r"), 0)
        assertTrue("rook mate must be accepted in a mate puzzle: $rook", rook is PuzzleMoveResult.Correct)
        val knight = session(promoMate).submit(mv("e7e8n"), 0)
        assertTrue(knight is PuzzleMoveResult.Wrong)
    }

    @Test
    fun solutionPromotionIsMatchedByThePieceChosen() {
        val row = PUZZLE_00008.copy(
            id = "bp",
            fen = "4k3/8/8/8/8/8/p7/K7 w - - 0 1", // white setup move, then black promotes
            moves = "a1b2 a2a1q",
            themes = "promotion short",
        )
        val s = session(row)
        assertEquals(Side.Black, s.userSide)
        assertTrue(s.isPromotion(Square.fromName("a2")!!, Square.fromName("a1")!!))
        assertTrue(s.submit(mv("a2a1r"), 0) is PuzzleMoveResult.Wrong)
        assertEquals(0, s.solutionIndex)
        val ok = s.submit(mv("a2a1q"), 1) as PuzzleMoveResult.Correct
        assertTrue(ok.solved)
    }

    @Test
    fun wrongMoveNeverLeavesTheSessionUnableToAcceptTheRightOne() {
        val s = session()
        repeat(2) { assertTrue(s.submit(mv("h6h7"), 0) is PuzzleMoveResult.Wrong) }
        assertFalse(s.isFinished)
        assertTrue(s.submit(mv("e6e7"), 1) is PuzzleMoveResult.Correct)
    }
}
