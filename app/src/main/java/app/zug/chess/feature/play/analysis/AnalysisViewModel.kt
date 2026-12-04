package app.zug.chess.feature.play.analysis

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.chess.BoardState
import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.GameResult
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.MoveResult
import app.zug.chess.core.chess.Side
import app.zug.chess.core.chess.Square
import app.zug.chess.core.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@Immutable
data class AnalysisUiState(
    val board: BoardState,
    val sanMoves: List<String>,
    val orientation: Side,
    val canUndo: Boolean,
    val result: GameResult?,
    /** The result sheet is shown while true; dismissing it leaves the finished game on the board. */
    val showResult: Boolean,
)

/** v0.1.0 demo: two players on one device. Rules live in [ChessGame]; this only adapts it for the UI. */
@HiltViewModel
class AnalysisViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {
    val haptics: StateFlow<Boolean> = settings.haptics.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private var game = ChessGame()
    private val _state = MutableStateFlow(snapshot(showResult = false, orientation = Side.White))
    val state: StateFlow<AnalysisUiState> = _state.asStateFlow()

    fun legalMoves(from: Square): List<Move> = game.legalMoves(from)

    fun onMove(move: Move) {
        val played = game.move(move.from, move.to, move.promotion) as? MoveResult.Played ?: return
        _state.update { snapshot(showResult = played.result != null, orientation = it.orientation) }
    }

    fun undo() {
        if (game.undo()) _state.update { snapshot(showResult = false, orientation = it.orientation) }
    }

    fun flip() {
        _state.update { it.copy(orientation = it.orientation.opposite) }
    }

    fun newGame() {
        game = ChessGame()
        _state.update { snapshot(showResult = false, orientation = it.orientation) }
    }

    fun dismissResult() {
        _state.update { it.copy(showResult = false) }
    }

    private fun snapshot(showResult: Boolean, orientation: Side) = AnalysisUiState(
        board = game.state,
        sanMoves = game.sanHistory,
        orientation = orientation,
        canUndo = game.canUndo,
        result = game.result,
        showResult = showResult,
    )
}
