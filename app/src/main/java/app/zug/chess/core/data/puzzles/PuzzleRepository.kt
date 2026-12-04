package app.zug.chess.core.data.puzzles

import app.zug.chess.core.data.db.PuzzleAttempt
import app.zug.chess.core.data.db.PuzzleAttemptDao
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/**
 * Puzzle access over the prepackaged Lichess database. Puzzles follow Lichess semantics: see [Puzzle]
 * (FEN is BEFORE the opponent's setup move; the first UCI move is that setup move; the rest alternate
 * solution / reply).
 *
 * When no puzzles.db is packaged (local dev) [isAvailable] is false and every query returns null / empty.
 */
@Singleton
class PuzzleRepository @Inject constructor(
    private val source: PuzzleSource,
    private val attempts: PuzzleAttemptDao,
) {
    val isAvailable: Boolean get() = source.isAvailable

    suspend fun byId(id: String): Puzzle? = source.byId(id)?.let(Puzzle::from)

    suspend fun count(): Int = source.count()

    /** Stores one finished attempt ([solved] = solved without help); recent attempts are skipped by [next]. */
    suspend fun recordAttempt(puzzleId: String, solved: Boolean, timeMs: Long, at: Long) {
        attempts.insert(PuzzleAttempt(puzzleId = puzzleId, solved = solved, timeMs = timeMs, at = at))
    }

    /** Attempts since [since] (newest first, at most [limit]) with the Lichess themes of each puzzle (empty if unknown). */
    suspend fun attemptsSince(since: Long, limit: Int = RECAP_ATTEMPTS): List<AttemptWithThemes> {
        val themesById = HashMap<String, List<String>>()
        return attempts.since(since, limit).map { a ->
            val themes = themesById.getOrPut(a.puzzleId) { source.byId(a.puzzleId)?.let(Puzzle::from)?.themes.orEmpty() }
            AttemptWithThemes(a.at, a.solved, themes)
        }
    }

    /** Number of attempts since [since]; emits again whenever an attempt is recorded. */
    fun observeAttemptCountSince(since: Long): Flow<Int> = attempts.observeCountSince(since)

    /** Puzzles solved cleanly since [since]. */
    fun observeSolvedSince(since: Long): Flow<Int> = attempts.observeSolvedSince(since)

    /** All themes with friendly names and puzzle counts, most common first. */
    suspend fun themes(): List<ThemeCount> =
        source.themeCounts().map { (key, n) -> ThemeCount(key, ThemeNames.nameOf(key), n) }

    /**
     * A random puzzle near [targetRating] (within +-[BASE_RANGE], widened step by step when nothing is found),
     * optionally restricted to [theme] (a Lichess key). Puzzles in [excludeIds] and the last
     * [RECENT_ATTEMPTS] attempted puzzles are skipped; if that leaves nothing at all the exclusion is dropped so
     * a small theme never runs dry. Returns null only when unavailable or the theme has no puzzles.
     */
    suspend fun next(targetRating: Int, theme: String? = null, excludeIds: Set<String> = emptySet()): Puzzle? {
        if (!source.isAvailable) return null
        val excluded = excludeIds + attempts.recentPuzzleIds(RECENT_ATTEMPTS)
        return pick(targetRating, theme, excluded) ?: pick(targetRating, theme, emptySet())
    }

    private suspend fun pick(target: Int, theme: String?, exclude: Set<String>): Puzzle? {
        for (range in WIDENING) {
            val row = source.random(target - range, target + range, theme, exclude) ?: continue
            Puzzle.from(row)?.let { return it }
        }
        return null
    }

    companion object {
        const val BASE_RANGE = 100
        const val RECENT_ATTEMPTS = 300
        const val RECAP_ATTEMPTS = 600
        internal val WIDENING = listOf(BASE_RANGE, 200, 400, 800, 3000)
    }
}

/** One recorded puzzle attempt with its puzzle's themes. */
data class AttemptWithThemes(val at: Long, val solved: Boolean, val themes: List<String>)
