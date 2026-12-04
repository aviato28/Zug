package app.zug.chess.feature.me

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.data.settings.Settings
import app.zug.chess.core.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Settings toggles shown on the Me screen. */
@HiltViewModel
class MeSettingsViewModel @Inject constructor(private val repository: SettingsRepository) : ViewModel() {
    val settings: StateFlow<Settings> =
        repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings())

    fun setTrainingWheels(enabled: Boolean) {
        viewModelScope.launch { repository.setTrainingWheels(enabled) }
    }

    fun setThinkFirst(enabled: Boolean) {
        viewModelScope.launch { repository.setThinkFirst(enabled) }
    }

    fun setMoveConfirmation(enabled: Boolean) {
        viewModelScope.launch { repository.setMoveConfirmation(enabled) }
    }
}
