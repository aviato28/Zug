package app.zug.chess.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** App-wide one-time notices; today only "training wheels switched off". */
@HiltViewModel
class AppNoticeViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    val wheelsOffNotice: StateFlow<Boolean> =
        settings.wheelsOffNoticePending.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Null until the stored value is read, so the app does not flash Today before onboarding. */
    val onboardingDone: StateFlow<Boolean?> =
        settings.onboardingDone.map<Boolean, Boolean?> { it }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun wheelsOffNoticeShown() {
        viewModelScope.launch { settings.clearWheelsOffNotice() }
    }
}
