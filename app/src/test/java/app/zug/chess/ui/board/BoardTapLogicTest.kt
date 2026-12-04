package app.zug.chess.ui.board

import androidx.compose.ui.geometry.Offset
import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.PieceType
import app.zug.chess.core.chess.Side
import app.zug.chess.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardTapLogicTest {
    private fun sq(name: String) = Square.fromName(name)!!

    private fun resolve(
        game: ChessGame,
        selected: String?,
        tapped: String,
        interaction: BoardInteraction = BoardInteraction.Both,
    ) = BoardTapLogic.resolve(game.state, interaction, selected?.let(::sq), sq(tapped)) { game.legalMoves(it) }

    private val tricky = listOf(
        "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
        "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b KQkq - 0 1",
        "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
        "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 b kq - 0 1",
        "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1",
        "r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1",
    )

    @Test
    fun everySelectedAndTappedSquareFollowsTheRules() {
        for (fen in tricky) {
            val g = ChessGame.fromFen(fen)!!
            val st = g.state
            for (from in 0..63) for (to in 0..63) {
                val selected = Square(from)
                val tapped = Square(to)
                val action = BoardTapLogic.resolve(st, BoardInteraction.Both, selected, tapped) { g.legalMoves(it) }
                val legal = g.legalMoves(selected).filter { it.to == tapped }
                val ctx = "$fen $selected->$tapped"
                when {
                    legal.any { it.promotion != null } -> assertEquals(ctx, TapAction.Promote(selected, tapped), action)
                    legal.isNotEmpty() -> assertEquals(ctx, TapAction.Play(legal.first()), action)
                    else -> {
                        val piece = st.pieceAt(tapped)
                        val own = piece != null && piece.side == st.sideToMove
                        when {
                            own && tapped != selected -> assertEquals(ctx, TapAction.Select(tapped), action)
                            else -> assertEquals(ctx, TapAction.Deselect, action)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun tappingAnEmptyBoardWithNothingSelectedDoesNothing() {
        val g = ChessGame()
        assertEquals(TapAction.Ignore, resolve(g, null, "e4"))
        assertEquals(TapAction.Ignore, resolve(g, null, "e7")) // opponent piece
    }

    @Test
    fun selectThenMoveToADot() {
        val g = ChessGame()
        assertEquals(TapAction.Select(sq("e2")), resolve(g, null, "e2"))
        assertEquals(TapAction.Play(Move(sq("e2"), sq("e4"))), resolve(g, "e2", "e4"))
    }

    @Test
    fun tappingADotOnAnOpponentPieceCaptures() {
        val g = ChessGame.fromFen("rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2")!!
        assertEquals(TapAction.Play(Move(sq("e4"), sq("d5"))), resolve(g, "e4", "d5"))
    }

    @Test
    fun tappingAnotherOwnPieceReselects() {
        val g = ChessGame()
        assertEquals(TapAction.Select(sq("g1")), resolve(g, "e2", "g1"))
    }

    @Test
    fun tappingTheSelectedPieceDeselects() {
        val g = ChessGame()
        assertEquals(TapAction.Deselect, resolve(g, "e2", "e2"))
    }

    @Test
    fun tappingAnIllegalSquareOrOpponentPieceDeselects() {
        val g = ChessGame()
        assertEquals(TapAction.Deselect, resolve(g, "e2", "e5"))
        assertEquals(TapAction.Deselect, resolve(g, "e2", "e7"))
    }

    @Test
    fun castlingIsPlayedByTappingTheKingsDestination() {
        val g = ChessGame.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")!!
        assertEquals(TapAction.Play(Move(sq("e1"), sq("g1"))), resolve(g, "e1", "g1"))
        assertEquals(TapAction.Play(Move(sq("e1"), sq("c1"))), resolve(g, "e1", "c1"))
    }

    @Test
    fun promotionOpensThePickerForBothColours() {
        val w = ChessGame.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")!!
        assertEquals(TapAction.Promote(sq("a7"), sq("a8")), resolve(w, "a7", "a8"))
        val b = ChessGame.fromFen("4k3/8/8/8/8/8/p7/4K3 b - - 0 1")!!
        assertEquals(TapAction.Promote(sq("a2"), sq("a1")), resolve(b, "a2", "a1"))
        // a promotion capture too
        val c = ChessGame.fromFen("1n2k3/P7/8/8/8/8/8/4K3 w - - 0 1")!!
        assertEquals(TapAction.Promote(sq("a7"), sq("b8")), resolve(c, "a7", "b8"))
        // the choice completes into a legal move
        assertTrue(c.legalMoves(sq("a7")).contains(Move(sq("a7"), sq("b8"), PieceType.Knight)))
    }

    @Test
    fun blackPlayerCanSelectAndMove() {
        val g = ChessGame.fromFen("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1")!!
        assertEquals(TapAction.Select(sq("e7")), resolve(g, null, "e7", BoardInteraction.Black))
        assertEquals(TapAction.Ignore, resolve(g, null, "e2", BoardInteraction.Black))
        assertEquals(TapAction.Play(Move(sq("e7"), sq("e5"))), resolve(g, "e7", "e5", BoardInteraction.Black))
    }

    @Test
    fun disabledInputNeverSelectsOrMoves() {
        val g = ChessGame()
        assertEquals(TapAction.Ignore, resolve(g, null, "e2", BoardInteraction.None))
        // wrong colour for the interaction
        assertEquals(TapAction.Ignore, resolve(g, null, "e2", BoardInteraction.Black))
    }

    @Test
    fun selectionLeftOverWhenInputWasSwitchedOffNeverPlaysAMove() {
        val g = ChessGame()
        assertEquals(TapAction.Deselect, resolve(g, "e2", "e4", BoardInteraction.None))
        assertEquals(TapAction.Deselect, resolve(g, "e2", "e4", BoardInteraction.Black))
    }

    @Test
    fun staleSelectionAfterAnExternalMoveIsDropped() {
        // e2 was selected, then the position changed (undo, new puzzle): the square is empty or the other side's.
        val g = ChessGame.fromFen("4k3/8/8/8/8/8/8/4K3 w - - 0 1")!!
        assertEquals(TapAction.Deselect, resolve(g, "e2", "e4"))
        assertEquals(TapAction.Deselect, resolve(g, "e8", "e7")) // selected piece belongs to the side not to move
    }

    @Test
    fun blackOrientationMapsTapsToTheRightSquares() {
        val white = BoardGeometry(800f, Side.White)
        val black = BoardGeometry(800f, Side.Black)
        // top-left pixel: a8 for White, h1 for Black
        assertEquals(sq("a8"), white.squareAt(Offset(1f, 1f)))
        assertEquals(sq("h1"), black.squareAt(Offset(1f, 1f)))
        // bottom-right: h1 for White, a8 for Black
        assertEquals(sq("h1"), white.squareAt(Offset(799f, 799f)))
        assertEquals(sq("a8"), black.squareAt(Offset(799f, 799f)))
        for (i in 0..63) {
            val s = Square(i)
            assertEquals(s, white.squareAt(white.center(s)))
            assertEquals(s, black.squareAt(black.center(s)))
        }
        assertEquals(null, black.squareAt(Offset(-1f, 10f)))
        assertEquals(null, black.squareAt(Offset(800f, 10f)))
    }
}
