package app.zug.chess.feature.today

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.data.daily.DailyLogRepository
import app.zug.chess.core.data.games.GameRepository
import app.zug.chess.core.data.puzzles.PuzzleRepository
import app.zug.chess.core.data.ratings.RatingKind
import app.zug.chess.core.data.ratings.RatingRepository
import app.zug.chess.core.data.review.ReviewRepository
import app.zug.chess.core.data.settings.SettingsRepository
import app.zug.chess.core.learn.CurriculumRepository
import app.zug.chess.feature.today.session.PlannedLesson
import app.zug.chess.feature.today.session.SessionPlan
import app.zug.chess.feature.today.session.SessionPlanProvider
import app.zug.chess.feature.today.session.Streak
import app.zug.chess.feature.today.session.WeeklyRecap
import app.zug.chess.feature.today.session.WeeklyRecapCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class TodayUiState(
    val name: String = SettingsRepository.DEFAULT_USER_NAME,
    val streak: Int = 0,
    val puzzleRating: Int = RatingRepository.START_RATING.roundToInt(),
    val plan: SessionPlan = SessionPlan(quick = false, blocks = emptyList()),
    val next: PlannedLesson? = null,
    val dueCount: Int = 0,
    /** Puzzles attempted today, for the drill block's progress. */
    val puzzlesToday: Int = 0,
    val gamesThisWeek: Int = 0,
    val recap: WeeklyRecap? = null,
    /** Display name of the weakest theme. */
    val weakestTheme: String? = null,
    val weakestAccuracyPercent: Int? = null,
    /** Unit title used for next week's focus when there is no weak theme. */
    val focusUnit: String? = null,
) {
    val quick: Boolean get() = plan.quick
}

/** Today: greeting, streak, the session card (built by [SessionPlanProvider]), the weekly game goal and the recap. */
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val settings: SettingsRepository,
    reviews: ReviewRepository,
    ratings: RatingRepository,
    games: GameRepository,
    dailyLog: DailyLogRepository,
    curriculum: CurriculumRepository,
    private val puzzles: PuzzleRepository,
    private val planner: SessionPlanProvider,
) : ViewModel() {

    private val zone = ZoneId.systemDefault()

    private data class PlanPart(val plan: SessionPlan, val next: PlannedLesson?, val due: Int)

    private val planPart = combine(reviews.dueCount(), curriculum.observeProgress(), settings.dailyGoalMinutes) { due, _, goal ->
        due to (goal == SettingsRepository.GOAL_QUICK_MINUTES)
    }.mapLatest { (due, quick) ->
        val next = planner.nextLesson()
        PlanPart(planner.build(quick, due, next), next, due)
    }.flowOn(Dispatchers.Default)

    private val gamesWeek = games.observeGames().map { list ->
        val since = System.currentTimeMillis() - WEEK_MS
        list.count { it.playedAt >= since }
    }

    private val recapPart = puzzles.observeAttemptCountSince(0L).distinctUntilChanged().mapLatest {
        val today = LocalDate.now(zone)
        val since = today.minusDays((WeeklyRecapCalculator.THEME_WINDOW_DAYS - 1).toLong())
            .atStartOfDay(zone).toInstant().toEpochMilli()
        val attempts = puzzles.attemptsSince(since)
        val recap = WeeklyRecapCalculator.compute(attempts, today, zone)
        val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        recap to attempts.count { it.at >= todayStart }
    }.flowOn(Dispatchers.IO)

    private val profile = combine(
        settings.userName,
        ratings.observe(RatingKind.PUZZLE).map { it.rating.roundToInt() },
        dailyLog.completedDays().map { Streak.current(it, LocalDate.now(zone)) },
    ) { name, rating, streak -> Triple(name, rating, streak) }

    val state: StateFlow<TodayUiState> = combine(profile, planPart, gamesWeek, recapPart) { (name, rating, streak), plan, games, recapAndToday ->
        val (recap, today) = recapAndToday
        val weak = recap.weakest
        TodayUiState(
            name = name,
            streak = streak,
            puzzleRating = rating,
            plan = plan.plan,
            next = plan.next,
            dueCount = plan.due,
            puzzlesToday = today,
            gamesThisWeek = games,
            recap = recap,
            weakestTheme = weak?.key?.let(app.zug.chess.core.data.puzzles.ThemeNames::nameOf),
            weakestAccuracyPercent = weak?.let { (it.accuracy * PERCENT).roundToInt() },
            focusUnit = plan.next?.unitTitle,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), TodayUiState())

    /** Switches between the 30-minute session and Quick 10 (the daily goal setting). */
    fun toggleQuick() {
        viewModelScope.launch {
            val quick = state.value.quick
            settings.setDailyGoalMinutes(if (quick) SettingsRepository.GOAL_FULL_MINUTES else SettingsRepository.GOAL_QUICK_MINUTES)
        }
    }

    private companion object {
        const val WEEK_MS = 7L * 24 * 60 * 60 * 1000
        const val PERCENT = 100
        const val STOP_MS = 5_000L
    }
}
