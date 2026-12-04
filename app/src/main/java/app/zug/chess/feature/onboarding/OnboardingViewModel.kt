package app.zug.chess.feature.onboarding

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.data.secure.SecureKeyStore
import app.zug.chess.core.data.settings.SettingsRepository
import app.zug.chess.core.learn.CheckinQuestion
import app.zug.chess.core.learn.CurriculumRepository
import app.zug.chess.core.learn.Lesson
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class OnboardingStep { Welcome, Checkin, Coach, Goal }

@Immutable
data class CheckinResultUi(val passed: List<String>, val missed: List<String>)

@Immutable
data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.Welcome,
    val name: String = SettingsRepository.DEFAULT_USER_NAME,
    /** The check-in as a lesson for the lesson step composables; null until loaded. */
    val checkinLesson: Lesson? = null,
    /** Shown after the last question. */
    val checkinResult: CheckinResultUi? = null,
    val savingKey: Boolean = false,
    val keySaved: Boolean = false,
    val goalMinutes: Int = SettingsRepository.GOAL_FULL_MINUTES,
)

/** First-launch flow: Welcome, check-in quiz, AI coach key, daily goal. */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val curriculum: CurriculumRepository,
    private val keyStore: SecureKeyStore,
) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    private var questions: List<CheckinQuestion> = emptyList()

    fun setName(name: String) = _state.update { it.copy(name = name) }

    /** Welcome Continue: saves the name, then the check-in (skipped silently when there are no questions). */
    fun continueFromWelcome() {
        viewModelScope.launch {
            settings.setUserName(_state.value.name)
            val loaded = withContext(Dispatchers.IO) { curriculum.checkin()?.questions.orEmpty() }
            questions = loaded
            if (loaded.isEmpty()) {
                _state.update { it.copy(step = OnboardingStep.Coach) }
            } else {
                val lesson = Lesson(CHECKIN_ID, "Check-in", minutes = 5, steps = loaded.map { q -> q.step })
                _state.update { it.copy(step = OnboardingStep.Checkin, checkinLesson = lesson) }
            }
        }
    }

    /** The last question was answered: marks the passed units done and shows the results. */
    fun finishCheckin(scored: Set<Int>, helped: Set<Int>) {
        if (_state.value.checkinResult != null) return
        viewModelScope.launch {
            val passed = CheckinScoring.passedUnits(questions, scored, helped)
            passed.forEach { curriculum.markUnitDone(it) }
            val titles = { ids: List<String> -> ids.map { curriculum.unit(it)?.title ?: it } }
            val missed = CheckinScoring.missedUnits(questions, passed)
            _state.update { it.copy(checkinResult = CheckinResultUi(titles(passed), titles(missed))) }
        }
    }

    fun skipCheckin() = _state.update { it.copy(step = OnboardingStep.Coach) }

    fun continueFromCheckin() = _state.update { it.copy(step = OnboardingStep.Coach) }

    /** Encrypts and stores [apiKey], enables the coach and moves on. A blank key just moves on. */
    fun saveKey(apiKey: String) {
        if (apiKey.isBlank()) {
            skipCoach()
            return
        }
        _state.update { it.copy(savingKey = true) }
        viewModelScope.launch {
            val saved = runCatching {
                keyStore.saveCoachKey(apiKey)
                settings.setCoachEnabled(true)
            }.isSuccess
            _state.update { it.copy(savingKey = false, keySaved = saved, step = OnboardingStep.Goal) }
        }
    }

    fun skipCoach() = _state.update { it.copy(step = OnboardingStep.Goal) }

    fun setGoal(minutes: Int) = _state.update { it.copy(goalMinutes = minutes) }

    /** Saves the goal and marks onboarding done; [onFinished] then opens Today. */
    fun finish(onFinished: () -> Unit) {
        viewModelScope.launch {
            settings.setDailyGoalMinutes(_state.value.goalMinutes)
            settings.setOnboardingDone(true)
            onFinished()
        }
    }

    private companion object {
        const val CHECKIN_ID = "checkin"
    }
}
