package app.zug.chess.feature.today.session

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.data.daily.DailyLogRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the session runner goes next. */
sealed interface SessionDest {
    /** Run [block]. */
    data class Run(val block: SessionBlock) : SessionDest

    /** "[finished] done, next: [next]" with a Continue button. */
    data class Between(val finished: BlockKind, val next: SessionBlock) : SessionDest

    /** The session is over; the streak is already updated. */
    data object Complete : SessionDest

    /** The plan has no blocks; leave the session. */
    data object Nothing : SessionDest
}

@Immutable
data class SessionUiState(
    val plan: SessionPlan = SessionPlan(quick = false, blocks = emptyList()),
    /** Index of the current block in [SessionPlan.blocks]. */
    val index: Int = 0,
    val dest: SessionDest = SessionDest.Nothing,
    /** Streak after the finished session. */
    val streak: Int = 0,
    val minutes: Int = 0,
)

/**
 * Holds the session plan and the current block index; the screens navigate through the callbacks given to
 * [start], [blockDone] and [continueNext]. Scoped to the session navigation graph, so it lives exactly as long
 * as one session. Elapsed foreground time in the session screens ([resumed] / [paused]) is logged as minutes.
 */
@HiltViewModel
class SessionViewModel internal constructor(
    private val planner: SessionPlanProvider,
    private val log: DailyLogRepository,
    private val clock: () -> Long,
    private val today: () -> LocalDate,
) : ViewModel() {

    @Inject
    constructor(planner: SessionPlanProvider, log: DailyLogRepository) :
        this(planner, log, System::currentTimeMillis, LocalDate::now)

    private val _state = MutableStateFlow(SessionUiState())
    val state: StateFlow<SessionUiState> = _state.asStateFlow()

    private var resumedAt: Long? = null
    private var unflushedMs = 0L
    private var started = false

    /** Builds a fresh plan and goes to its first block. Does nothing when already started (screen recreation). */
    fun start(quick: Boolean, navigate: (SessionDest) -> Unit) {
        if (started) {
            navigate(_state.value.dest)
            return
        }
        started = true
        viewModelScope.launch {
            val plan = planner.plan(quick)
            val dest = plan.blocks.firstOrNull()?.let { SessionDest.Run(it) } ?: SessionDest.Nothing
            _state.value = SessionUiState(plan = plan, index = 0, dest = dest)
            navigate(dest)
        }
    }

    /** The current block is finished: on to the interstitial, or complete the session after the last one. */
    fun blockDone(navigate: (SessionDest) -> Unit) {
        val s = _state.value
        val next = s.plan.blocks.getOrNull(s.index + 1)
        viewModelScope.launch {
            flushMinutes()
            val dest = if (next != null) {
                SessionDest.Between(s.plan.blocks[s.index].kind, next)
            } else {
                finish()
                SessionDest.Complete
            }
            _state.update { it.copy(dest = dest) }
            navigate(dest)
        }
    }

    /** Interstitial Continue: runs the next block. */
    fun continueNext(navigate: (SessionDest) -> Unit) {
        val s = _state.value
        val index = s.index + 1
        val block = s.plan.blocks.getOrNull(index)
        val dest = if (block != null) SessionDest.Run(block) else SessionDest.Complete
        _state.update { it.copy(index = index, dest = dest) }
        navigate(dest)
    }

    /** A session screen came to the foreground. */
    fun resumed() {
        if (resumedAt == null) resumedAt = clock()
    }

    /** A session screen left the foreground (or was closed); the time is logged at the next block end. */
    fun paused() {
        val at = resumedAt ?: return
        resumedAt = null
        unflushedMs += (clock() - at).coerceAtLeast(0)
        viewModelScope.launch { flushMinutes() }
    }

    private suspend fun flushMinutes() {
        val running = resumedAt?.let { (clock() - it).coerceAtLeast(0) } ?: 0L
        if (running > 0) resumedAt = clock()
        unflushedMs += running
        val whole = (unflushedMs / MS_PER_MINUTE).toInt()
        if (whole > 0) {
            unflushedMs -= whole * MS_PER_MINUTE
            log.addMinutes(today(), whole)
            _state.update { it.copy(minutes = it.minutes + whole) }
        }
    }

    private suspend fun finish() {
        // Count the leftover seconds as a minute so a short session still shows some time.
        if (unflushedMs >= HALF_MINUTE_MS) {
            unflushedMs = 0
            log.addMinutes(today(), 1)
            _state.update { it.copy(minutes = it.minutes + 1) }
        }
        val date = today()
        log.completeSession(date, _state.value.plan.blocks.size)
        val days = log.completedDays().first() + date
        _state.update { it.copy(streak = Streak.current(days, date)) }
    }

    private companion object {
        const val MS_PER_MINUTE = 60_000L
        const val HALF_MINUTE_MS = 30_000L
    }
}
