package app.zug.chess.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.zug.chess.R

/** Bottom-bar tabs. Me and the design-system screen are reached from the avatar, not the bar. */
enum class ZugTab(val route: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    Today("today", R.string.tab_today, R.drawable.ic_nav_today),
    Learn("learn", R.string.tab_learn, R.drawable.ic_nav_learn),
    Train("train", R.string.tab_train, R.drawable.ic_nav_train),
    Play("play", R.string.tab_play, R.drawable.ic_nav_play),
}

object ZugRoutes {
    const val ME = "me"
    const val DESIGN_SYSTEM = "me/design-system"
    const val PLAY_HISTORY = "play/history"
    const val PLAY_ANALYSIS = "play/analysis"
    const val REVIEW_ARG = "gameId"
    const val REVIEW = "review/{$REVIEW_ARG}"

    /** Game vs bot; args are filled by [game]. */
    const val GAME = "play/game/{level}/{color}/{tc}/{rated}"

    fun review(gameId: Long) = "review/$gameId"

    fun game(level: Int, color: String, timeControl: String, rated: Boolean) =
        "play/game/$level/$color/$timeControl/$rated"
}
