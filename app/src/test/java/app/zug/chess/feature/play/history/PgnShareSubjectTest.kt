package app.zug.chess.feature.play.history

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class PgnShareSubjectTest {
    @Test
    fun subjectUsesDateAndBotLevel() {
        // 2026-12-04T12:00:00Z
        val playedAt = 1_796_385_600_000L

        assertEquals("zug-2026-12-04-vs-bot-L3.pgn", pgnShareSubject(3, playedAt, ZoneOffset.UTC))
    }

    @Test
    fun dateFollowsTheGivenZone() {
        // 2026-12-04T23:30:00Z is already 2026-12-05 in UTC+2.
        val playedAt = 1_796_427_000_000L

        assertEquals("zug-2026-12-05-vs-bot-L1.pgn", pgnShareSubject(1, playedAt, ZoneOffset.ofHours(2)))
    }
}
