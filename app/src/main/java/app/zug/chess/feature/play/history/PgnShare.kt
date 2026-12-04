package app.zug.chess.feature.play.history

import android.content.Intent
import app.zug.chess.core.data.db.Game
import java.time.Instant
import java.time.ZoneId

/** File-like subject for a shared PGN: `zug-<yyyy-MM-dd>-vs-bot-L<level>.pgn`, date from [playedAt] in [zone]. */
fun pgnShareSubject(botLevel: Int, playedAt: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val date = Instant.ofEpochMilli(playedAt).atZone(zone).toLocalDate()
    return "zug-$date-vs-bot-L$botLevel.pgn"
}

/** Plain-text share intent carrying the game's PGN. Wrap in a chooser before starting it. */
fun pgnShareIntent(game: Game): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, pgnShareSubject(game.botLevel, game.playedAt))
        putExtra(Intent.EXTRA_TEXT, game.pgn)
    }
