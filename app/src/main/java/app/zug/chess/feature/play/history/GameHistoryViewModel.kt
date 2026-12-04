package app.zug.chess.feature.play.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.data.db.Game
import app.zug.chess.core.data.games.GameRepository
import app.zug.chess.core.data.games.Outcome
import app.zug.chess.core.data.games.countPlies
import app.zug.chess.core.data.games.outcomeForPlayer
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One history row, already formatted for display. [game] is kept so share and delete can act on it. */
@Immutable
data class GameRow(
    val game: Game,
    val outcome: Outcome,
    val dateText: String,
    /** Full moves (a move is two plies; a trailing half-move counts as one). */
    val moveCount: Int,
)

@HiltViewModel
class GameHistoryViewModel @Inject constructor(
    private val repository: GameRepository,
) : ViewModel() {

    /** Newest first, as the repository emits them. */
    val rows: StateFlow<List<GameRow>> = repository.observeGames()
        .map { games -> games.map { it.toRow() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun deleteGame(id: Long) {
        viewModelScope.launch { repository.deleteGame(id) }
    }

    private fun Game.toRow(): GameRow = GameRow(
        game = this,
        outcome = outcomeForPlayer(),
        dateText = DATE_FORMAT.format(Instant.ofEpochMilli(playedAt).atZone(ZoneId.systemDefault())),
        moveCount = (countPlies(pgn) + 1) / 2,
    )

    private companion object {
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    }
}
