package app.zug.chess.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** All user settings in one snapshot (handy for screens that show several at once). */
data class Settings(
    val userName: String = SettingsRepository.DEFAULT_USER_NAME,
    val haptics: Boolean = true,
    val sound: Boolean = true,
    val moveConfirmation: Boolean = false,
    val trainingWheels: Boolean = true,
    val dailyReminder: Boolean = false,
    val coachEnabled: Boolean = false,
    val thinkFirst: Boolean = true,
)

/**
 * User settings on DataStore. Each setting is a [Flow] (emitting its default until written) with a suspend
 * setter. The AI coach API key is deliberately not here: it lives only in on-device encrypted storage.
 */
@Singleton
class SettingsRepository @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private object Keys {
        val userName = stringPreferencesKey("user_name")
        val haptics = booleanPreferencesKey("haptics")
        val sound = booleanPreferencesKey("sound")
        val moveConfirmation = booleanPreferencesKey("move_confirmation")
        val trainingWheels = booleanPreferencesKey("training_wheels")
        val dailyReminder = booleanPreferencesKey("daily_reminder")
        val coachEnabled = booleanPreferencesKey("coach_enabled")
        val thinkFirst = booleanPreferencesKey("think_first")
        val sprintBest = intPreferencesKey("sprint_best")
        val cleanGameStreak = intPreferencesKey("clean_game_streak")
        val wheelsOffNoticePending = booleanPreferencesKey("wheels_off_notice_pending")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val dailyGoalMinutes = intPreferencesKey("daily_goal_minutes")
    }

    private val defaults = Settings()

    val userName: Flow<String> = dataStore.data.map { it[Keys.userName] ?: defaults.userName }
    val haptics: Flow<Boolean> = dataStore.data.map { it[Keys.haptics] ?: defaults.haptics }
    val sound: Flow<Boolean> = dataStore.data.map { it[Keys.sound] ?: defaults.sound }
    val moveConfirmation: Flow<Boolean> = dataStore.data.map { it[Keys.moveConfirmation] ?: defaults.moveConfirmation }
    val trainingWheels: Flow<Boolean> = dataStore.data.map { it[Keys.trainingWheels] ?: defaults.trainingWheels }
    val dailyReminder: Flow<Boolean> = dataStore.data.map { it[Keys.dailyReminder] ?: defaults.dailyReminder }
    val coachEnabled: Flow<Boolean> = dataStore.data.map { it[Keys.coachEnabled] ?: defaults.coachEnabled }

    /** Think-first prompts before puzzles (default on). */
    val thinkFirst: Flow<Boolean> = dataStore.data.map { it[Keys.thinkFirst] ?: defaults.thinkFirst }

    /** Personal best of the 3-minute puzzle sprint: puzzles solved (0 until a first sprint). */
    val sprintBest: Flow<Int> = dataStore.data.map { it[Keys.sprintBest] ?: 0 }

    /** Consecutive eligible games without a hung piece (see [TrainingWheelsStreak]). */
    val cleanGameStreak: Flow<Int> = dataStore.data.map { it[Keys.cleanGameStreak] ?: 0 }

    /** True until the one-time "training wheels off" notice has been shown. */
    val wheelsOffNoticePending: Flow<Boolean> = dataStore.data.map { it[Keys.wheelsOffNoticePending] ?: false }

    /** False until the first-launch onboarding has been completed (or skipped through to the end). */
    val onboardingDone: Flow<Boolean> = dataStore.data.map { it[Keys.onboardingDone] ?: false }

    /** Daily goal: [GOAL_FULL_MINUTES] (the default session) or [GOAL_QUICK_MINUTES] (Quick 10). */
    val dailyGoalMinutes: Flow<Int> = dataStore.data.map { it[Keys.dailyGoalMinutes] ?: GOAL_FULL_MINUTES }

    val settings: Flow<Settings> = dataStore.data.map { p ->
        Settings(
            userName = p[Keys.userName] ?: defaults.userName,
            haptics = p[Keys.haptics] ?: defaults.haptics,
            sound = p[Keys.sound] ?: defaults.sound,
            moveConfirmation = p[Keys.moveConfirmation] ?: defaults.moveConfirmation,
            trainingWheels = p[Keys.trainingWheels] ?: defaults.trainingWheels,
            dailyReminder = p[Keys.dailyReminder] ?: defaults.dailyReminder,
            coachEnabled = p[Keys.coachEnabled] ?: defaults.coachEnabled,
            thinkFirst = p[Keys.thinkFirst] ?: defaults.thinkFirst,
        )
    }

    /** Blank names are ignored so the greeting never ends up empty. */
    suspend fun setUserName(name: String) {
        val trimmed = name.trim()
        if (trimmed.isNotEmpty()) dataStore.edit { it[Keys.userName] = trimmed }
    }

    suspend fun setHaptics(enabled: Boolean) { dataStore.edit { it[Keys.haptics] = enabled } }
    suspend fun setSound(enabled: Boolean) { dataStore.edit { it[Keys.sound] = enabled } }
    suspend fun setMoveConfirmation(enabled: Boolean) { dataStore.edit { it[Keys.moveConfirmation] = enabled } }
    suspend fun setTrainingWheels(enabled: Boolean) { dataStore.edit { it[Keys.trainingWheels] = enabled } }
    suspend fun setDailyReminder(enabled: Boolean) { dataStore.edit { it[Keys.dailyReminder] = enabled } }
    suspend fun setCoachEnabled(enabled: Boolean) { dataStore.edit { it[Keys.coachEnabled] = enabled } }
    suspend fun setThinkFirst(enabled: Boolean) { dataStore.edit { it[Keys.thinkFirst] = enabled } }

    /** Stores [solved] as the sprint personal best if it beats the old one; returns true when it did. */
    suspend fun recordSprintScore(solved: Int): Boolean {
        var improved = false
        dataStore.edit { p ->
            if (solved > (p[Keys.sprintBest] ?: 0)) {
                p[Keys.sprintBest] = solved
                improved = true
            }
        }
        return improved
    }

    /**
     * Counts one finished eligible game. Does nothing while the training wheels are already off. Returns true when
     * this game switched them off (and queued the one-time notice).
     */
    suspend fun recordCompletedGame(hungPiece: Boolean): Boolean {
        var turnedOff = false
        dataStore.edit { p ->
            if (!(p[Keys.trainingWheels] ?: defaults.trainingWheels)) return@edit
            val update = TrainingWheelsStreak.next(p[Keys.cleanGameStreak] ?: 0, hungPiece)
            p[Keys.cleanGameStreak] = update.streak
            if (update.turnOff) {
                p[Keys.trainingWheels] = false
                p[Keys.wheelsOffNoticePending] = true
                turnedOff = true
            }
        }
        return turnedOff
    }

    suspend fun setOnboardingDone(done: Boolean) { dataStore.edit { it[Keys.onboardingDone] = done } }

    /** Anything other than [GOAL_QUICK_MINUTES] is stored as [GOAL_FULL_MINUTES]. */
    suspend fun setDailyGoalMinutes(minutes: Int) {
        dataStore.edit { it[Keys.dailyGoalMinutes] = if (minutes == GOAL_QUICK_MINUTES) GOAL_QUICK_MINUTES else GOAL_FULL_MINUTES }
    }

    suspend fun clearWheelsOffNotice() { dataStore.edit { it[Keys.wheelsOffNoticePending] = false } }

    companion object {
        const val DEFAULT_USER_NAME = "Naman"
        const val GOAL_FULL_MINUTES = 30
        const val GOAL_QUICK_MINUTES = 10
    }
}
