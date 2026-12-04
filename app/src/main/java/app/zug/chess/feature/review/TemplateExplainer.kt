package app.zug.chess.feature.review

import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.MoveResult
import app.zug.chess.core.chess.PieceType
import app.zug.chess.core.chess.Side
import app.zug.chess.core.engine.Score
import java.util.Locale

/** The opponent's best reply took a piece. */
data class HungPiece(val piece: PieceType, val square: String)

/** Material facts about what happens after a played move, from the mover's point of view. */
data class ReplyFacts(
    /** Set when the first reply captures a piece and the mover does not get it back. */
    val hung: HungPiece?,
    /** Points of material the mover is down after the reply line compared with before the move (0 if none). */
    val materialLoss: Int,
)

/** Everything [TemplateExplainer] needs. Scores are from the mover's point of view. */
data class ExplainInput(
    val playedSan: String,
    val bestSan: String?,
    /** Evaluation before the move (what the best move keeps). */
    val bestScore: Score?,
    /** Evaluation after the played move. */
    val playedScore: Score?,
    val reply: ReplyFacts? = null,
)

/**
 * Offline explanation of a mistake built from engine facts. The AI coach replaces this later; keep it
 * pure so it is easy to test.
 */
object TemplateExplainer {
    fun explain(input: ExplainInput): String {
        val best = input.bestSan
        val betterWas = if (best != null) " Better was $best." else ""
        val bestScore = input.bestScore
        val played = input.playedScore

        if (bestScore is Score.Mate && bestScore.moves > 0 && !(played is Score.Mate && played.moves > 0)) {
            return "Missed mate in ${bestScore.moves}.${if (best != null) " $best would have won." else ""}"
        }
        if (played is Score.Mate && played.moves < 0) {
            return "${input.playedSan} allows mate in ${-played.moves}.$betterWas"
        }
        val hung = input.reply?.hung
        if (hung != null) {
            return "${input.playedSan} hangs the ${hung.piece.displayName()} on ${hung.square}.$betterWas"
        }
        val loss = input.reply?.materialLoss ?: 0
        if (loss > 0) {
            return "${input.playedSan} loses $loss ${if (loss == 1) "point" else "points"} of material.$betterWas"
        }
        return if (best != null) {
            "Better was $best${bestScore?.let { " (${formatScore(it)})" }.orEmpty()}."
        } else {
            "${input.playedSan} was not the best move."
        }
    }

    /** "+0.8", "-1.5", "#3" or "#-2". */
    fun formatScore(score: Score): String = when (score) {
        is Score.Mate -> "#${score.moves}"
        is Score.Cp -> String.format(Locale.US, "%+.1f", score.cp / 100.0)
    }

    private fun PieceType.displayName(): String = name.lowercase()
}

/** Computes [ReplyFacts] by playing [playedUci] and the engine's reply line from [fenBefore]. */
object ReplyFactsCalculator {
    private const val MAX_REPLY_PLIES = 4

    fun compute(fenBefore: String, playedUci: String, replyPv: List<String>): ReplyFacts? {
        val game = ChessGame.fromFen(fenBefore) ?: return null
        val mover = game.sideToMove
        val before = relativeMaterial(game, mover)
        if (game.move(playedUci) !is MoveResult.Played) return null
        var hung: HungPiece? = null
        for ((i, uci) in replyPv.take(MAX_REPLY_PLIES).withIndex()) {
            val result = game.move(uci) as? MoveResult.Played ?: break
            if (i == 0) {
                val captured = result.record.captured
                if (captured != null && captured.side == mover && captured.type != PieceType.King) {
                    hung = HungPiece(captured.type, result.record.move.to.name)
                }
            }
        }
        val loss = (before - relativeMaterial(game, mover)).coerceAtLeast(0)
        // A capture only counts as "hanging" when the mover is clearly down, not in a fair trade.
        val confirmedHung = hung?.takeIf { loss >= (it.piece.points - 1).coerceAtLeast(1) }
        return ReplyFacts(confirmedHung, loss)
    }

    private fun relativeMaterial(game: ChessGame, side: Side): Int {
        val diff = game.materialBalance().difference
        return if (side == Side.White) diff else -diff
    }
}
