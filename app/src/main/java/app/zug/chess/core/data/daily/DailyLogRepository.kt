package app.zug.chess.core.data.daily

import app.zug.chess.core.data.db.DailyLog
import app.zug.chess.core.data.db.DailyLogDao
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Practice per day. A day counts for the streak once a session was completed on it, which is recorded as
 * `blocksDone > 0` ([completeSession]); minutes are added as they are spent, even for sessions left unfinished.
 */
@Singleton
class DailyLogRepository @Inject constructor(private val dao: DailyLogDao) {

    /** Days with a completed session (a Quick 10 counts), from the most recent [MAX_DAYS] logged days. */
    fun completedDays(): Flow<Set<LocalDate>> = dao.observeRecent(MAX_DAYS).map { rows ->
        rows.filter { it.blocksDone > 0 }.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.toSet()
    }

    suspend fun addMinutes(date: LocalDate, minutes: Int) {
        if (minutes <= 0) return
        val old = dao.get(date.toString()) ?: DailyLog(date.toString())
        dao.upsert(old.copy(minutes = old.minutes + minutes))
    }

    /** Marks the day as having a finished session of [blocks] blocks (adds to any earlier session that day). */
    suspend fun completeSession(date: LocalDate, blocks: Int) {
        val old = dao.get(date.toString()) ?: DailyLog(date.toString())
        dao.upsert(old.copy(blocksDone = old.blocksDone + maxOf(blocks, 1)))
    }

    companion object {
        const val MAX_DAYS = 400
    }
}
