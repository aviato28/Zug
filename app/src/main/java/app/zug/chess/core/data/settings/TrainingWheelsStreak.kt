package app.zug.chess.core.data.settings

/** Result of counting one finished game towards switching the training wheels off. */
data class WheelsStreakUpdate(val streak: Int, val turnOff: Boolean)

/**
 * Counter for the auto-off rule: [REQUIRED_CLEAN_GAMES] consecutive eligible games with no hung piece turn the
 * training wheels off. A game in which a piece was hung resets the streak.
 */
object TrainingWheelsStreak {
    const val REQUIRED_CLEAN_GAMES = 10
    const val MIN_LEVEL = 4

    /** Only unrated games from the standard start position at [MIN_LEVEL] or higher count. */
    fun isEligible(level: Int, rated: Boolean, fromSetupPosition: Boolean): Boolean =
        !rated && !fromSetupPosition && level >= MIN_LEVEL

    fun next(streak: Int, hungPiece: Boolean): WheelsStreakUpdate {
        if (hungPiece) return WheelsStreakUpdate(0, false)
        val n = streak + 1
        return if (n >= REQUIRED_CLEAN_GAMES) WheelsStreakUpdate(0, true) else WheelsStreakUpdate(n, false)
    }
}
