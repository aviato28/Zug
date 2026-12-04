package app.zug.chess.core.data.ratings

import app.zug.chess.core.data.db.RatingState
import app.zug.chess.core.data.db.RatingStateDao
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Keys of the [RatingState] rows. */
object RatingKind {
    /** Glicko-2 rating against Lichess puzzle ratings. */
    const val PUZZLE = "puzzle"

    /** Elo-like estimate of playing strength against the bots. */
    const val PLAY = "play"
}

/**
 * The user's ratings, stored in [RatingState]. Puzzle rating uses [Glicko2] (one game per puzzle); the play
 * rating is an Elo update against the bot's nominal rating whose K-factor shrinks as [RatingState.rd] falls
 * with each game (big steps early, steady later). Both start at 800 with RD 350.
 */
@Singleton
class RatingRepository @Inject constructor(private val dao: RatingStateDao) {
    private val lock = Mutex()

    /** Current rating of [kind] (the starting rating until a first game is recorded). */
    fun observe(kind: String): Flow<RatingState> = dao.observe(kind).map { it ?: initial(kind) }

    suspend fun current(kind: String): RatingState = dao.get(kind) ?: initial(kind)

    /** Records a puzzle result against a puzzle of [puzzleRating] / [puzzleRd]; returns the new rating. */
    suspend fun recordPuzzle(puzzleRating: Int, puzzleRd: Int, solved: Boolean): RatingState = lock.withLock {
        val old = current(RatingKind.PUZZLE)
        val next = Glicko2.update(
            Glicko2Rating(old.rating, old.rd, old.vol),
            puzzleRating.toDouble(),
            puzzleRd.toDouble(),
            if (solved) 1.0 else 0.0,
        )
        RatingState(RatingKind.PUZZLE, next.rating.coerceIn(MIN_RATING, MAX_RATING), next.rd, next.vol).also { dao.upsert(it) }
    }

    /** Records a game against a bot of nominal [botRating]; [score] is 1 (win), 0.5 (draw) or 0 (loss). */
    suspend fun recordGame(botRating: Int, score: Double): RatingState = lock.withLock {
        require(score in 0.0..1.0) { "score must be between 0 and 1" }
        val old = current(RatingKind.PLAY)
        val expected = Glicko2.eloExpected(old.rating, botRating.toDouble())
        val k = playK(old.rd)
        val rating = (old.rating + k * (score - expected)).coerceIn(MIN_RATING, MAX_RATING)
        val rd = maxOf(PLAY_MIN_RD, old.rd * PLAY_RD_DECAY)
        RatingState(RatingKind.PLAY, rating, rd, old.vol).also { dao.upsert(it) }
    }

    companion object {
        const val START_RATING = 800.0
        const val START_RD = 350.0
        const val START_VOL = 0.06
        const val MIN_RATING = 100.0
        const val MAX_RATING = 3000.0
        private const val PLAY_MIN_RD = 60.0
        private const val PLAY_RD_DECAY = 0.92
        private const val K_MAX = 40.0
        private const val K_MIN = 16.0

        fun initial(kind: String) = RatingState(kind, START_RATING, START_RD, START_VOL)

        /** K from 40 (RD 350, new player) down to 16 (RD at its floor). */
        internal fun playK(rd: Double): Double {
            val t = ((rd - PLAY_MIN_RD) / (START_RD - PLAY_MIN_RD)).coerceIn(0.0, 1.0)
            return K_MIN + (K_MAX - K_MIN) * t
        }
    }
}
