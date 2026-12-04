package app.zug.chess.core.data.puzzles

import app.zug.chess.core.chess.BoardState
import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.MoveRecord
import app.zug.chess.core.chess.MoveResult
import app.zug.chess.core.chess.Side
import app.zug.chess.core.chess.Square

/** How a puzzle attempt ended. Only [SolvedClean] should count as a solve for rating purposes. */
enum class PuzzleOutcome { SolvedClean, SolvedWithHelp, Failed }

/** What happened to a move offered to [PuzzleSession.submit]. */
sealed interface PuzzleMoveResult {
    /** Not a legal move here (nothing changes, not a mistake). */
    data object Illegal : PuzzleMoveResult

    /** The session is already over; nothing changes. */
    data object Finished : PuzzleMoveResult

    /**
     * Legal but not the solution: the board is unchanged. [mistakes] is the running count; when [failed] the
     * session ended because [PuzzleSession.maxMistakes] was reached.
     */
    data class Wrong(val mistakes: Int, val failed: Boolean) : PuzzleMoveResult

    /**
     * The user's move was right. [reply] is the opponent's answer, already played on the board (null when the
     * puzzle is [solved]). [outcome] is set when this move completed the puzzle.
     */
    data class Correct(val played: MoveRecord, val reply: MoveRecord?, val solved: Boolean, val outcome: PuzzleOutcome?) :
        PuzzleMoveResult
}

/** The final tally of a finished session. */
data class PuzzleResult(val outcome: PuzzleOutcome, val timeMs: Long, val mistakes: Int, val hintUsed: Boolean)

/**
 * Pure state machine for solving one puzzle (no Android, no clock: callers pass the time in).
 *
 * Lichess semantics (see [Puzzle]): the session starts by applying the opponent's setup move, so the board
 * is then in front of the user, who plays [Puzzle.userSide]. [submit] validates each user move against the
 * solution and auto-plays the opponent's reply. In mate puzzles any move giving checkmate is accepted.
 * A wrong move leaves the board untouched and counts a mistake; after [maxMistakes] mistakes the puzzle is
 * failed, as it is when the user [giveUp]s. Using [hint] marks help. Finished sessions ignore further input.
 */
class PuzzleSession private constructor(
    val puzzle: Puzzle,
    private val game: ChessGame,
    val maxMistakes: Int,
) {
    /** Index into [Puzzle.solution] of the next move the user must play. */
    var solutionIndex: Int = 0
        private set

    var mistakes: Int = 0
        private set

    var hintUsed: Boolean = false
        private set

    /** Null while in progress. */
    var outcome: PuzzleOutcome? = null
        private set

    private var startedAt: Long? = null
    private var finishedAt: Long? = null

    val isFinished: Boolean get() = outcome != null

    val userSide: Side get() = puzzle.userSide

    val fen: String get() = game.fen

    /** Immutable board snapshot (last move highlights the most recent move played, setup move included). */
    val board: BoardState get() = game.state

    /** True when from -> to is a legal pawn move that still needs a promotion piece chosen. */
    fun isPromotion(from: Square, to: Square): Boolean = game.isPromotion(from, to)

    fun legalTargets(from: Square): List<Square> = game.legalTargets(from)

    /** The move the user is expected to play next (null once finished). */
    val expectedMove: Move? get() = if (isFinished) null else puzzle.solution.getOrNull(solutionIndex)

    /** Starts the clock; also started implicitly by the first [submit] / [hint]. Idempotent. */
    fun start(nowMs: Long) {
        if (startedAt == null) startedAt = nowMs
    }

    /** Milliseconds since [start] (frozen once finished). */
    fun elapsedMs(nowMs: Long): Long {
        val s = startedAt ?: return 0L
        return (finishedAt ?: nowMs) - s
    }

    /** Offers a user move. See [PuzzleMoveResult]. */
    fun submit(move: Move, nowMs: Long): PuzzleMoveResult {
        if (isFinished) return PuzzleMoveResult.Finished
        start(nowMs)
        if (move !in game.legalMoves()) return PuzzleMoveResult.Illegal

        val expected = puzzle.solution[solutionIndex]
        val isLast = solutionIndex >= puzzle.solution.lastIndex
        val matches = move == expected
        val played = game.move(move.from, move.to, move.promotion) as MoveResult.Played
        val matesInstead = !matches && puzzle.isMate && played.result?.winner == userSide

        if (!matches && !matesInstead) {
            game.undo()
            mistakes++
            if (mistakes >= maxMistakes) finish(PuzzleOutcome.Failed, nowMs)
            return PuzzleMoveResult.Wrong(mistakes, failed = isFinished)
        }

        if (isLast || matesInstead) {
            finish(cleanOrHelped(), nowMs)
            return PuzzleMoveResult.Correct(played.record, null, solved = true, outcome = outcome)
        }

        val replyMove = puzzle.solution[solutionIndex + 1]
        val reply = game.move(replyMove.from, replyMove.to, replyMove.promotion)
        solutionIndex += 2
        if (reply !is MoveResult.Played) {
            // Corrupt data: the reply is illegal. Treat the puzzle as solved rather than trap the user.
            finish(cleanOrHelped(), nowMs)
            return PuzzleMoveResult.Correct(played.record, null, solved = true, outcome = outcome)
        }
        if (solutionIndex > puzzle.solution.lastIndex) {
            // Solution ended on an opponent reply (not expected from Lichess data).
            finish(cleanOrHelped(), nowMs)
            return PuzzleMoveResult.Correct(played.record, reply.record, solved = true, outcome = outcome)
        }
        return PuzzleMoveResult.Correct(played.record, reply.record, solved = false, outcome = null)
    }

    /** Marks help used and returns the square of the piece to move next (null once finished). */
    fun hint(nowMs: Long): Square? {
        if (isFinished) return null
        start(nowMs)
        hintUsed = true
        return expectedMove?.from
    }

    /**
     * Ends the attempt as failed and returns the moves still to be shown (the rest of the solution, starting
     * with the user's next move). The board is not changed; the UI plays them back.
     */
    fun giveUp(nowMs: Long): List<Move> {
        if (isFinished) return emptyList()
        start(nowMs)
        val rest = puzzle.solution.drop(solutionIndex)
        finish(PuzzleOutcome.Failed, nowMs)
        return rest
    }

    /** The final tally; null while the puzzle is still in progress. */
    fun result(): PuzzleResult? {
        val o = outcome ?: return null
        return PuzzleResult(o, elapsedMs(finishedAt ?: 0L), mistakes, hintUsed)
    }

    private fun cleanOrHelped() =
        if (mistakes == 0 && !hintUsed) PuzzleOutcome.SolvedClean else PuzzleOutcome.SolvedWithHelp

    private fun finish(o: PuzzleOutcome, nowMs: Long) {
        outcome = o
        finishedAt = nowMs
    }

    companion object {
        const val DEFAULT_MAX_MISTAKES = 3

        /** Starts a session (setup move already applied); null if the puzzle data is corrupt. */
        fun create(puzzle: Puzzle, maxMistakes: Int = DEFAULT_MAX_MISTAKES): PuzzleSession? {
            if (puzzle.solution.isEmpty()) return null
            val game = puzzle.startGame() ?: return null
            return PuzzleSession(puzzle, game, maxMistakes)
        }
    }
}
