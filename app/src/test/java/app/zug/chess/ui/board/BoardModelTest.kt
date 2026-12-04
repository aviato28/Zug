package app.zug.chess.ui.board

import androidx.compose.ui.geometry.Offset
import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.PieceType
import app.zug.chess.core.chess.Side
import app.zug.chess.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardModelTest {
    private fun sq(name: String) = Square.fromName(name)!!

    @Test
    fun geometryWhiteAtBottom() {
        val g = BoardGeometry(800f, Side.White)
        assertEquals(Offset(0f, 700f), g.topLeft(sq("a1")))
        assertEquals(Offset(700f, 0f), g.topLeft(sq("h8")))
        assertEquals(sq("e4"), g.squareAt(Offset(450f, 450f)))
        assertNull(g.squareAt(Offset(-1f, 10f)))
        assertNull(g.squareAt(Offset(800f, 10f)))
    }

    @Test
    fun geometryFlipped() {
        val g = BoardGeometry(800f, Side.Black)
        assertEquals(Offset(700f, 0f), g.topLeft(sq("a1")))
        assertEquals(Offset(0f, 700f), g.topLeft(sq("h8")))
        for (i in 0..63) assertEquals(Square(i), g.squareAt(g.center(Square(i))))
    }

    @Test
    fun interactionRules() {
        assertTrue(BoardInteraction.Both.allows(Side.Black))
        assertTrue(BoardInteraction.White.allows(Side.White))
        assertFalse(BoardInteraction.White.allows(Side.Black))
        assertFalse(BoardInteraction.None.allows(Side.White))
    }

    private fun tracker(game: ChessGame) = SpriteTracker(game.state)

    @Test
    fun spritesKeepIdentityAcrossMoves() {
        val game = ChessGame()
        val t = tracker(game)
        val before = t.current
        assertEquals(32, before.size)
        val knight = before.first { it.square == sq("g1") }
        game.move("g1f3")
        val after = t.update(game.state)
        assertEquals(32, after.size)
        assertEquals(sq("f3"), after.first { it.id == knight.id }.square)
        // everything else is untouched
        assertEquals(before.filter { it.id != knight.id }.toSet(), after.filter { it.id != knight.id }.toSet())
    }

    @Test
    fun captureRemovesVictimAndKeepsMover() {
        val game = ChessGame()
        val t = tracker(game)
        game.move("e2e4"); t.update(game.state)
        game.move("d7d5"); t.update(game.state)
        val pawn = t.current.first { it.square == sq("e4") }
        val victim = t.current.first { it.square == sq("d5") }
        game.move("e4d5")
        val after = t.update(game.state)
        assertEquals(31, after.size)
        assertEquals(sq("d5"), after.first { it.id == pawn.id }.square)
        assertTrue(after.none { it.id == victim.id })
    }

    @Test
    fun castlingMovesTheRookSprite() {
        val game = ChessGame.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")!!
        val t = tracker(game)
        val rook = t.current.first { it.square == sq("h1") }
        val king = t.current.first { it.square == sq("e1") }
        game.move("e1g1")
        val after = t.update(game.state)
        assertEquals(sq("f1"), after.first { it.id == rook.id }.square)
        assertEquals(sq("g1"), after.first { it.id == king.id }.square)
    }

    @Test
    fun promotionKeepsSpriteIdAndChangesPiece() {
        val game = ChessGame.fromFen("8/P6k/8/8/8/8/8/K7 w - - 0 1")!!
        val t = tracker(game)
        val pawn = t.current.first { it.square == sq("a7") }
        game.move(sq("a7"), sq("a8"), PieceType.Queen)
        val after = t.update(game.state).first { it.id == pawn.id }
        assertEquals(sq("a8"), after.square)
        assertEquals(PieceType.Queen, after.piece.type)
    }

    @Test
    fun undoMovesSpriteBack() {
        val game = ChessGame()
        val t = tracker(game)
        val knight = t.current.first { it.square == sq("g1") }
        game.move("g1f3"); t.update(game.state)
        game.undo()
        val after = t.update(game.state)
        assertEquals(sq("g1"), after.first { it.id == knight.id }.square)
        assertEquals(32, after.size)
    }

    @Test
    fun updateIsIdempotentForSameState() {
        val game = ChessGame()
        val t = tracker(game)
        game.move("e2e4")
        assertEquals(t.update(game.state), t.update(game.state))
    }
}
