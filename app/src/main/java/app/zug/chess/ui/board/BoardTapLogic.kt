package app.zug.chess.ui.board

import app.zug.chess.core.chess.BoardState
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.Square

/** What a tap on the board should do. */
internal sealed interface TapAction {
    /** Nothing changes (tap outside the board, or input is disabled and nothing is selected). */
    data object Ignore : TapAction

    /** Show the legal-move dots for the piece on [square]. */
    data class Select(val square: Square) : TapAction

    /** Clear the selection. */
    data object Deselect : TapAction

    /** Play [move] now. */
    data class Play(val move: Move) : TapAction

    /** [from] -> [to] is a promotion: open the picker; the chosen piece completes the move. */
    data class Promote(val from: Square, val to: Square) : TapAction
}

/**
 * The tap-to-move rules, kept free of Compose so they can be tested exhaustively.
 *
 * - With a piece selected, tapping one of its legal destinations plays the move (a capture when an opponent
 *   piece stands there, castling when it is the king's destination, a promotion picker for pawn promotions).
 * - Tapping another piece of the side to move reselects; tapping the selected piece again deselects.
 * - Anything else clears the selection.
 * - When [interaction] does not allow the side whose piece is selected (input was switched off while a
 *   selection was showing) the tap only clears the selection and never plays a move.
 */
internal object BoardTapLogic {
    fun resolve(
        state: BoardState,
        interaction: BoardInteraction,
        selected: Square?,
        tapped: Square,
        legalMoves: (Square) -> List<Move>,
    ): TapAction {
        if (selected != null) {
            val selectedPiece = state.pieceAt(selected)
            val stillMine = selectedPiece != null &&
                selectedPiece.side == state.sideToMove &&
                interaction.allows(selectedPiece.side)
            // A stale selection (the position changed or input was switched off) never plays a move; the tap
            // is then treated like a first tap.
            val candidates = if (stillMine) legalMoves(selected).filter { it.to == tapped } else emptyList()
            if (candidates.isNotEmpty()) {
                return if (candidates.any { it.promotion != null }) {
                    TapAction.Promote(selected, tapped)
                } else {
                    TapAction.Play(candidates.first())
                }
            }
        }
        val piece = state.pieceAt(tapped)
        val pickable = piece != null && piece.side == state.sideToMove && interaction.allows(piece.side)
        return when {
            pickable && tapped != selected -> TapAction.Select(tapped)
            selected != null -> TapAction.Deselect
            else -> TapAction.Ignore
        }
    }
}
