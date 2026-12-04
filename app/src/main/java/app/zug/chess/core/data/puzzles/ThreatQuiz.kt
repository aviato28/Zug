package app.zug.chess.core.data.puzzles

import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.GameEnd
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.MoveResult
import app.zug.chess.core.chess.PieceType
import app.zug.chess.core.chess.Side
import kotlin.random.Random

/** A "what does the opponent threaten?" question. [options] are shown in order; [correctIndex] is the right one. */
data class ThreatQuestion(val opponent: Side, val options: List<String>, val correctIndex: Int) {
    val correctAnswer: String get() = options[correctIndex]
}

/**
 * Builds the Think-first (CCT) question for a puzzle position, as three answer options.
 *
 * The position is the one after the opponent's setup move, with the user to move. The opponent's most forcing
 * threat is found by pretending it were their move (the side to move in the FEN is flipped) and ranking their
 * legal moves: a checkmate first, then captures that win material (an undefended piece, or a trade up in value),
 * then a safe check. If nothing qualifies the right answer is [NOTHING]. Distractors are plausible but wrong:
 * captures that lose to a recapture, "Nothing serious" when there is a threat, or a made-up claim (mate threat, winning a pawn)
 * that has been checked to be false.
 */
object ThreatQuiz {
    const val NOTHING = "Nothing serious"

    private const val MATE = 1000
    private const val WIN_BASE = 100
    private const val UNDEFENDED_BONUS = 5
    private const val SAFE_CHECK = 20

    private data class Candidate(val move: Move, val san: String, val score: Int, val text: String)
    private data class DecoyPool(val losingCaptures: List<Candidate>, val quiet: List<Move>)

    /** Null when no sensible question exists (user in check, invalid FEN, too few plausible distractors). */
    fun generate(fenAfterSetup: String, random: Random = Random.Default): ThreatQuestion? {
        val userGame = ChessGame.fromFen(fenAfterSetup) ?: return null
        if (userGame.isOver || userGame.isCheck) return null
        val opponent = userGame.sideToMove.opposite
        val flipped = ChessGame.fromFen(flipSideToMove(fenAfterSetup)) ?: return null

        val threats = ArrayList<Candidate>()
        val decoys = ArrayList<Candidate>()
        val quiet = ArrayList<Move>()
        for (move in flipped.legalMoves()) {
            val c = evaluate(flipped, move)
            when {
                c == null -> quiet += move
                c.score > 0 -> threats += c
                else -> decoys += c
            }
        }
        val best = threats.maxByOrNull { it.score }
        val correct = best?.text ?: NOTHING

        val distractors = ArrayList<String>()
        fun add(text: String) {
            if (text != correct && text !in distractors && distractors.size < 2) distractors += text
        }
        if (best != null) add(NOTHING)
        decoys.filter { it.text.isNotEmpty() }.shuffled(random).forEach { add(it.text) }
        if (distractors.size < 2) {
            quiet.shuffled(random).take(MAX_QUIET_TRIES).forEach { move ->
                if (distractors.size < 2) fakeThreats(flipped, move).forEach(::add)
            }
        }
        if (distractors.size < 2) return null

        val options = (listOf(correct) + distractors).shuffled(random)
        return ThreatQuestion(opponent, options, options.indexOf(correct))
    }

    /** Returns [fen] with the other side to move (en passant cleared). */
    internal fun flipSideToMove(fen: String): String {
        val f = fen.trim().split(' ').toMutableList()
        while (f.size < 6) f += listOf("w", "-", "-", "0", "1")[f.size - 1]
        f[1] = if (f[1] == "w") "b" else "w"
        f[3] = "-"
        return f.joinToString(" ")
    }

    /** Scores [move] (played by the side to move in [game]); null for a quiet, non-forcing move. */
    private fun evaluate(game: ChessGame, move: Move): Candidate? {
        val played = game.move(move.from, move.to, move.promotion) as? MoveResult.Played ?: return null
        val san = played.record.san
        val mate = played.result?.reason == GameEnd.Checkmate
        val check = game.isCheck
        val recapture = game.legalMoves().any { it.to == move.to }
        game.undo()

        val captured = played.record.captured
        val mover = played.record.piece.type
        if (mate) return Candidate(move, san, MATE, "$san — mate threat")
        if (captured != null) {
            val net = captured.type.points - if (recapture) mover.points else 0
            val claim = "$san — wins the ${name(captured.type)}"
            return when {
                net > 0 && !recapture ->
                    Candidate(move, san, WIN_BASE + net * 10 + UNDEFENDED_BONUS, claim)
                net > 0 -> Candidate(move, san, WIN_BASE + net * 10, "$san — wins material")
                else -> Candidate(move, san, 0, claim)
            }
        }
        if (check) {
            return if (recapture) Candidate(move, san, 0, "") else Candidate(move, san, SAFE_CHECK, "$san — check")
        }
        return null
    }

    /**
     * Made-up claims about a quiet [move] that are verified false: "mate threat" when the opponent has no mate in one
     * after it (were it their move again), "wins a pawn" when they have no capture at all.
     */
    private fun fakeThreats(game: ChessGame, move: Move): List<String> {
        val played = game.move(move.from, move.to, move.promotion) as? MoveResult.Played ?: return emptyList()
        val san = played.record.san
        val followUp = ChessGame.fromFen(flipSideToMove(game.fen))
        game.undo()
        followUp ?: return emptyList()
        var mates = false
        var captures = false
        for (m in followUp.legalMoves()) {
            if (followUp.state.pieceAt(m.to) != null) captures = true
            val r = followUp.move(m.from, m.to, m.promotion) as? MoveResult.Played ?: continue
            if (r.result?.reason == GameEnd.Checkmate) mates = true
            followUp.undo()
        }
        return buildList {
            if (!mates) add("$san — mate threat")
            if (!captures) add("$san — wins a pawn")
        }
    }

    private fun name(type: PieceType) = when (type) {
        PieceType.King -> "king"
        PieceType.Queen -> "queen"
        PieceType.Rook -> "rook"
        PieceType.Bishop -> "bishop"
        PieceType.Knight -> "knight"
        PieceType.Pawn -> "pawn"
    }

    private const val MAX_QUIET_TRIES = 8
}
