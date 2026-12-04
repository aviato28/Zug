package app.zug.chess.core.data.puzzles

import app.zug.chess.core.chess.Side
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreatQuizTest {
    private fun quiz(fen: String, seed: Int = 1) = ThreatQuiz.generate(fen, Random(seed))

    @Test
    fun mateThreatIsTheCorrectAnswer() {
        // Black threatens Ra1# against the unprotected back rank.
        val q = quiz("r5k1/5ppp/8/8/8/8/5PPP/6K1 w - - 0 1")!!
        assertEquals(Side.Black, q.opponent)
        assertTrue(q.correctAnswer, q.correctAnswer.startsWith("Ra1") && q.correctAnswer.endsWith("mate threat"))
        assertShape(q)
        assertTrue(ThreatQuiz.NOTHING in q.options)
    }

    @Test
    fun undefendedPieceWinsOverQuietMoves() {
        // Black's queen attacks the undefended rook on a1.
        val q = quiz("4k3/8/8/8/8/8/q7/R3K3 w - - 0 1")!!
        assertTrue(q.correctAnswer, q.correctAnswer.startsWith("Qxa1") && q.correctAnswer.endsWith("wins the rook"))
        assertShape(q)
    }

    @Test
    fun defendedPieceIsNotAThreatAndIsUsedAsADecoy() {
        // The black queen could take the rook on a1, but the white queen on b2 recaptures.
        val q = quiz("4k3/8/8/8/8/8/qQ6/R3K3 w - - 0 1")!!
        assertNotEquals("Qxa1", q.correctAnswer.take(4))
        assertShape(q)
    }

    @Test
    fun quietPositionAnswersNothingSerious() {
        val q = quiz("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1")!!
        assertEquals(ThreatQuiz.NOTHING, q.correctAnswer)
        assertShape(q)
    }

    @Test
    fun noQuestionWhenTheUserIsInCheckOrFenIsBad() {
        assertNull(quiz("4k3/8/8/8/8/8/4r3/4K3 w - - 0 1"))
        assertNull(quiz("not a fen"))
    }

    @Test
    fun sameSeedGivesSameQuestion() {
        val fen = "r5k1/5ppp/8/8/8/8/5PPP/6K1 w - - 0 1"
        assertEquals(quiz(fen, 7), quiz(fen, 7))
    }

    @Test
    fun flipSideToMoveSwapsTurnAndClearsEnPassant() {
        assertEquals("8/8/8/8/8/8/8/8 b - - 0 1", ThreatQuiz.flipSideToMove("8/8/8/8/8/8/8/8 w - e3 0 1"))
        assertEquals("8/8/8/8/8/8/8/8 w - - 0 1", ThreatQuiz.flipSideToMove("8/8/8/8/8/8/8/8 b - -"))
    }

    @Test
    fun alwaysThreeDistinctOptionsOnRealPuzzlePosition() {
        val p = Puzzle.from(PUZZLE_00008)!!
        val fen = p.startGame()!!.fen
        for (seed in 0 until 10) {
            val q = quiz(fen, seed)
            assertNotNull(q)
            assertShape(q!!)
        }
    }

    private fun assertShape(q: ThreatQuestion) {
        assertEquals(3, q.options.size)
        assertEquals(3, q.options.toSet().size)
        assertTrue(q.correctIndex in 0..2)
    }

    private fun assertNotEquals(a: Any, b: Any) = org.junit.Assert.assertNotEquals(a, b)
}
