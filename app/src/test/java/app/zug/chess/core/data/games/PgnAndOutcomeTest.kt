package app.zug.chess.core.data.games

import app.zug.chess.core.data.db.Game
import org.junit.Assert.assertEquals
import org.junit.Test

class PgnAndOutcomeTest {
    private fun game(result: String, color: String) =
        Game(pgn = "", result = result, botLevel = 1, color = color, timeControl = "5+0", playedAt = 0L)

    @Test
    fun outcomeFromPlayersPointOfView() {
        assertEquals(Outcome.Win, game("1-0", "white").outcomeForPlayer())
        assertEquals(Outcome.Loss, game("1-0", "black").outcomeForPlayer())
        assertEquals(Outcome.Win, game("0-1", "black").outcomeForPlayer())
        assertEquals(Outcome.Loss, game("0-1", "white").outcomeForPlayer())
        assertEquals(Outcome.Draw, game("1/2-1/2", "white").outcomeForPlayer())
        assertEquals(Outcome.Unfinished, game("*", "black").outcomeForPlayer())
    }

    @Test
    fun countPliesIgnoresTagsNumbersCommentsVariationsAndResult() {
        val pgn = """
            [Event "Zug vs Bot"]
            [Result "1-0"]

            1. e4 e5 2. Nf3 {develops} Nc6 ( 2... d6 3. d4 ) 3. Bb5 $1 a6 1-0
        """.trimIndent()

        assertEquals(6, countPlies(pgn))
    }

    @Test
    fun countPliesOfEmptyGameIsZero() {
        assertEquals(0, countPlies("[Result \"*\"]\n\n*"))
    }
}
