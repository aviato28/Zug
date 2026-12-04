package app.zug.chess.core.data.games

import app.zug.chess.core.data.db.Game

/** The result of a saved game from the player's point of view. */
enum class Outcome { Win, Loss, Draw, Unfinished }

/** Maps the stored PGN result token (and the side the player had) to a [Outcome]. */
fun Game.outcomeForPlayer(): Outcome = when (result) {
    "1-0" -> if (color == "white") Outcome.Win else Outcome.Loss
    "0-1" -> if (color == "black") Outcome.Win else Outcome.Loss
    "1/2-1/2" -> Outcome.Draw
    else -> Outcome.Unfinished
}

/**
 * Counts the half-moves (plies) in the movetext of a PGN string. Skips tag pairs, brace comments,
 * recursive variations, NAGs, move numbers and the result token.
 */
fun countPlies(pgn: String): Int {
    val noTags = pgn.lines().filterNot { it.trimStart().startsWith("[") }.joinToString(" ")
    val noComments = noTags.replace(Regex("\\{[^}]*\\}"), " ")
    var previous = noComments
    var stripped = noComments
    // Drop nested variations, innermost first, until none are left.
    do {
        previous = stripped
        stripped = stripped.replace(Regex("\\([^()]*\\)"), " ")
    } while (stripped != previous)
    return stripped
        .split(Regex("\\s+"))
        .count { token ->
            token.isNotBlank() &&
                !token.startsWith("$") &&
                !Regex("\\d+\\.+").matches(token) &&
                token !in RESULT_TOKENS
        }
}

private val RESULT_TOKENS = setOf("1-0", "0-1", "1/2-1/2", "*")
