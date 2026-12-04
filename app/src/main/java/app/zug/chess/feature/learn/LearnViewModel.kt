package app.zug.chess.feature.learn

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.learn.CurriculumRepository
import app.zug.chess.core.learn.LessonState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@Immutable
data class LearnUiState(
    val loading: Boolean = true,
    val stages: List<StageRow> = emptyList(),
    /** Stages the user opened or closed; the current stage is open unless closed here. */
    val toggledStages: Set<Int> = emptySet(),
    val expandedUnits: Set<String> = emptySet(),
    /** Locked unit whose "Finish X first" message is showing. */
    val lockedMessageUnit: String? = null,
) {
    val currentStage: Int? get() = stages.firstOrNull { it.state == NodeState.Current }?.stage

    fun isStageExpanded(stage: StageRow): Boolean {
        val defaultOpen = stage.state == NodeState.Current
        return if (stage.stage in toggledStages) !defaultOpen else defaultOpen
    }
}

@HiltViewModel
class LearnViewModel @Inject constructor(private val repo: CurriculumRepository) : ViewModel() {
    private val ui = MutableStateFlow(LearnUiState())

    private val map = flow { emit(repo.curriculum()) }
        .flowOn(Dispatchers.IO)
        .combine(repo.observeProgress()) { curriculum, progress: Map<String, LessonState> -> buildLearnMap(curriculum, progress) }

    val state: StateFlow<LearnUiState> = combine(map, ui) { stages, local ->
        local.copy(loading = false, stages = stages)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LearnUiState())

    fun toggleStage(stage: Int) = ui.update {
        it.copy(toggledStages = if (stage in it.toggledStages) it.toggledStages - stage else it.toggledStages + stage)
    }

    fun toggleUnit(unitId: String) = ui.update {
        it.copy(expandedUnits = if (unitId in it.expandedUnits) it.expandedUnits - unitId else it.expandedUnits + unitId)
    }

    fun showLockedMessage(unitId: String) = ui.update {
        it.copy(lockedMessageUnit = if (it.lockedMessageUnit == unitId) null else unitId)
    }
}
