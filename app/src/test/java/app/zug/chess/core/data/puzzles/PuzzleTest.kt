package app.zug.chess.core.data.puzzles

import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lichess puzzle 00008 (rating 1866). */
internal val PUZZLE_00008 = PuzzleRow(
    id = "00008",
    fen = "r6k/pp2r2p/4Rp1Q/3p4/8/1N1P2R1/PqP2bPP/7K b - - 0 24",
    moves = "f2g3 e6e7 b2b1 b3c1 b1c1 h6c1",
    rating = 1866, rd = 74, popularity = 95, plays = 5000,
    themes = "crushing hangingPiece long middlegame",
    opening = "",
)

class PuzzleTest {
    @Test
    fun parsesSetupMoveAndSolution() {
        val p = Puzzle.from(PUZZLE_00008)!!
        assertEquals("f2g3", p.setupMove!!.uci)
        assertEquals(listOf("e6e7", "b2b1", "b3c1", "b1c1", "h6c1"), p.solution.map { it.uci })
        assertEquals(listOf("e6e7", "b3c1", "h6c1"), p.userMoves.map { it.uci })
        assertEquals(listOf("crushing", "hangingPiece", "long", "middlegame"), p.themes)
        assertNull(p.opening)
        assertFalse(p.isMate)
    }

    @Test
    fun userPlaysTheSideOppositeToTheFenSideToMove() {
        // FEN has black to move (the opponent's setup move), so the user is white.
        assertEquals(Side.White, Puzzle.from(PUZZLE_00008)!!.userSide)
        val white = PUZZLE_00008.copy(fen = "6k1/p4ppp/8/8/8/8/8/RR4K1 w - - 0 1", moves = "a1a2 a7a6")
        assertEquals(Side.Black, Puzzle.from(white)!!.userSide)
    }

    @Test
    fun startGameAppliesTheSetupMove() {
        val game = Puzzle.from(PUZZLE_00008)!!.startGame()!!
        assertEquals(Side.White, game.sideToMove)
        assertEquals("f2g3", game.lastMove!!.uci)
    }

    @Test
    fun startGameIsNullWhenSetupMoveIsIllegal() {
        assertNull(Puzzle.from(PUZZLE_00008.copy(moves = "a8a1 e6e7"))!!.startGame())
    }

    @Test
    fun malformedMovesAreRejected() {
        assertNull(Puzzle.from(PUZZLE_00008.copy(moves = "f2g3")))
        assertNull(Puzzle.from(PUZZLE_00008.copy(moves = "f2g3 zz")))
        assertNull(Puzzle.from(PUZZLE_00008.copy(moves = "")))
    }

    @Test
    fun mateThemeDetection() {
        assertTrue(Puzzle.from(PUZZLE_00008.copy(themes = "mate mateIn2 short"))!!.isMate)
        assertTrue(Puzzle.from(PUZZLE_00008.copy(themes = "mateIn3"))!!.isMate)
    }

    @Test
    fun openingTagsArePassedThrough() {
        assertNotNull(Puzzle.from(PUZZLE_00008.copy(opening = "Sicilian_Defense"))!!.opening)
        assertEquals(Move.fromUci("e6e7"), Puzzle.from(PUZZLE_00008)!!.solution[0])
    }
}
