package app.zug.chess.feature.train

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zug.chess.core.data.puzzles.PuzzleRepository
import app.zug.chess.core.data.ratings.RatingKind
import app.zug.chess.core.data.ratings.RatingRepository
import app.zug.chess.core.data.review.ReviewRepository
import app.zug.chess.core.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@Immutable
data class TrainUiState(
    val puzzleRating: Int = RatingRepository.START_RATING.roundToInt(),
    val dueCount: Int = 0,
    val sprintBest: Int = 0,
    val puzzlesAvailable: Boolean = true,
    val userInitial: String = "N",
)

@HiltViewModel
class TrainViewModel @Inject constructor(
    private val puzzles: PuzzleRepository,
    ratings: RatingRepository,
    reviews: ReviewRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val state: StateFlow<TrainUiState> = combine(
        ratings.observe(RatingKind.PUZZLE),
        reviews.dueCount(),
        settings.sprintBest,
        settings.userName,
    ) { rating, due, best, name ->
        TrainUiState(
            puzzleRating = rating.rating.roundToInt(),
            dueCount = due,
            sprintBest = best,
            puzzlesAvailable = puzzles.isAvailable,
            userInitial = name.firstOrNull()?.uppercase() ?: "N",
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrainUiState(puzzlesAvailable = puzzles.isAvailable))
}
