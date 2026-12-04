package app.zug.chess.core.data.review

import app.zug.chess.core.data.db.PersonalPuzzle
import app.zug.chess.core.data.db.PersonalPuzzleDao
import app.zug.chess.core.data.db.ReviewItem
import app.zug.chess.core.data.db.ReviewItemDao
import app.zug.chess.core.data.puzzles.PuzzleOutcome
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach

/** Values of [ReviewItem.type]. */
object ReviewType {
    const val PUZZLE = "puzzle"
    const val PERSONAL_PUZZLE = "personal_puzzle"
    const val OPENING_LINE = "opening_line"
    const val LESSON_CHECKPOINT = "lesson_checkpoint"
}

/**
 * The spaced-repetition queue. Items: a Lichess puzzle (`refId` = puzzle id, item id `puzzle:<id>`) or one of
 * the user's own mistakes (`refId` = PersonalPuzzle id, item id `personal:<id>`).
 *
 * Personal puzzles are created by the game analyser; they get their review item lazily: [dueItems] and
 * [dueCount] first create items (due immediately) for any [PersonalPuzzle] that has none yet.
 */
@Singleton
class ReviewRepository internal constructor(
    private val dao: ReviewItemDao,
    private val personalPuzzles: PersonalPuzzleDao,
    private val clock: () -> Long,
) {
    @Inject
    constructor(dao: ReviewItemDao, personalPuzzles: PersonalPuzzleDao) : this(dao, personalPuzzles, System::currentTimeMillis)

    /** Items due at [now], earliest first. */
    suspend fun dueItems(now: Long = clock(), limit: Int = 20): List<ReviewItem> {
        syncPersonalPuzzles(now)
        return dao.due(now, limit)
    }

    /** Live number of due items (re-evaluated every minute and whenever personal puzzles change). */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun dueCount(): Flow<Int> = personalPuzzles.observeAll()
        .onEach { syncPersonalPuzzles(clock(), it) }
        .flatMapLatest {
            flow {
                while (true) {
                    emit(clock())
                    delay(TICK_MS)
                }
            }.flatMapLatest { now -> dao.observeDueCount(now) }
        }

    /**
     * Puts a failed puzzle into the queue (due again in 10 minutes). If it is already queued this counts as
     * a lapse instead.
     */
    suspend fun addPuzzleForReview(puzzleId: String, now: Long = clock()): ReviewItem {
        val id = puzzleItemId(puzzleId)
        val existing = dao.get(id)
        if (existing != null) return grade(id, Sm2.Grade.Again, now) ?: existing
        return ReviewItem(id, ReviewType.PUZZLE, puzzleId, Sm2.DEFAULT_EASE, 0, now + Sm2.RELEARN_DELAY_MS, 0)
            .also { dao.upsert(it) }
    }

    /** Queues a PersonalPuzzle from game analysis (due now). No-op when it already has an item. */
    suspend fun addPersonalPuzzle(personalPuzzleId: Long, now: Long = clock()): ReviewItem {
        val id = personalItemId(personalPuzzleId)
        dao.get(id)?.let { return it }
        return ReviewItem(id, ReviewType.PERSONAL_PUZZLE, personalPuzzleId.toString(), Sm2.DEFAULT_EASE, 0, now, 0)
            .also { dao.upsert(it) }
    }

    /** The user's own mistake behind a `personal:` item, or null if it no longer exists. */
    suspend fun personalPuzzle(id: Long): PersonalPuzzle? = personalPuzzles.get(id)

    /** Reschedules [itemId] by [grade]; returns the updated item, or null for an unknown id. */
    suspend fun grade(itemId: String, grade: Sm2.Grade, now: Long = clock()): ReviewItem? {
        val item = dao.get(itemId) ?: return null
        val next = Sm2.schedule(Sm2.Card(item.ease, item.intervalDays, item.lapses), grade, now)
        return item.copy(ease = next.ease, intervalDays = next.intervalDays, lapses = next.lapses, dueAt = next.dueAt)
            .also { dao.upsert(it) }
    }

    /** Grades from a solver [outcome] and the [timeMs] taken. */
    suspend fun grade(itemId: String, outcome: PuzzleOutcome, timeMs: Long, now: Long = clock()): ReviewItem? =
        grade(itemId, Sm2.gradeFor(outcome, timeMs), now)

    private suspend fun syncPersonalPuzzles(now: Long, all: List<PersonalPuzzle>? = null) {
        val puzzles = all ?: personalPuzzles.observeAll().first()
        if (puzzles.isEmpty()) return
        val known = dao.refIds(ReviewType.PERSONAL_PUZZLE).toSet()
        puzzles.filter { it.id.toString() !in known }.forEach { addPersonalPuzzle(it.id, now) }
    }

    companion object {
        private const val TICK_MS = 60_000L

        fun puzzleItemId(puzzleId: String) = "puzzle:$puzzleId"

        fun personalItemId(personalPuzzleId: Long) = "personal:$personalPuzzleId"
    }
}
