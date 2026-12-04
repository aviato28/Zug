package app.zug.chess.core.learn

import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.MoveResult
import app.zug.chess.core.chess.Square

/** Checks the content rules of `docs/lesson-format.md`. Returns human-readable problems (empty = valid). */
object LessonValidator {
    private val mateClaim = Regex("""\b(check)?mate\b""", RegexOption.IGNORE_CASE)

    fun validateUnit(unit: LearnUnit, seenLessonIds: MutableSet<String>): List<String> {
        val errors = ArrayList<String>()
        for (lesson in unit.lessons) {
            val where = "${unit.id}/${lesson.id}"
            if (!seenLessonIds.add(lesson.id)) errors += "$where: duplicate lesson id"
            if (lesson.steps.count { it is MoveStep } < 2) errors += "$where: needs at least two move steps"
            lesson.steps.forEachIndexed { i, step -> errors += validateStep(step, "$where step ${i + 1}") }
        }
        return errors
    }

    fun validateStep(step: Step, where: String): List<String> {
        val errors = ArrayList<String>()
        if (step.orientation != null && step.orientation !in setOf("white", "black")) {
            errors += "$where: orientation must be white or black"
        }
        when (step) {
            is TextStep -> Unit
            is DemoStep -> {
                val game = game(step.fen, where, errors)
                if (game != null) playAll(game, step.moves, where, "moves", errors)
                step.arrows.forEach { a ->
                    if (a.size != 2 || a.any { Square.fromName(it) == null }) errors += "$where: bad arrow $a"
                }
                step.highlights.filter { Square.fromName(it) == null }.forEach { errors += "$where: bad highlight '$it'" }
            }
            is MoveStep -> {
                if (step.line.isEmpty()) {
                    errors += "$where: line is empty"
                    return errors
                }
                val game = game(step.fen, where, errors) ?: return errors
                playAll(game, step.line, where, "line", errors)
                step.accept.forEach { alt ->
                    val g = ChessGame.fromFen(step.fen)
                    if (g?.move(alt) !is MoveResult.Played) errors += "$where: accept move '$alt' is not legal"
                }
                val claimsMate = mateClaim.containsMatchIn(step.success) || mateClaim.containsMatchIn(step.text)
                if (claimsMate && errors.isEmpty() && !game.isCheckmate) {
                    errors += "$where: text claims mate but the line does not end in checkmate"
                }
            }
            is QuizStep -> {
                step.fen?.let { game(it, where, errors) }
                if (step.options.size !in 2..4) errors += "$where: quiz needs 2-4 options"
                if (step.answer !in step.options.indices) errors += "$where: quiz answer index out of range"
            }
        }
        return errors
    }

    private fun game(fen: String, where: String, errors: MutableList<String>): ChessGame? {
        if (fen.trim().split(' ').size != 6) errors += "$where: FEN must have 6 fields: '$fen'"
        val game = ChessGame.fromFen(fen)
        if (game == null) errors += "$where: invalid FEN '$fen'"
        return game
    }

    private fun playAll(game: ChessGame, moves: List<String>, where: String, field: String, errors: MutableList<String>) {
        for (m in moves) {
            if (game.move(m) !is MoveResult.Played) {
                errors += "$where: illegal move '$m' in $field (position ${game.fen})"
                return
            }
        }
    }
}
