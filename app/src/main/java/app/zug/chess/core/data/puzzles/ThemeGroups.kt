package app.zug.chess.core.data.puzzles

/** Browser sections, in display order. */
enum class ThemeGroupKind { Tactics, Mates, Endgames, Phases, Other }

data class ThemeGroup(val kind: ThemeGroupKind, val themes: List<ThemeCount>)

/** Sorts puzzle themes into the browser sections. Within a section the incoming order (most common first) is kept. */
object ThemeGroups {
    private val tactics = setOf(
        "fork", "pin", "skewer", "discoveredAttack", "discoveredCheck", "doubleCheck", "deflection", "attraction",
        "sacrifice", "capturingDefender", "clearance", "interference", "intermezzo", "quietMove", "xRayAttack",
        "trappedPiece", "hangingPiece", "zugzwang", "exposedKing", "defensiveMove", "coercion", "advancedPawn",
        "promotion", "underPromotion", "enPassant", "castling", "attackingF2F7", "kingsideAttack",
        "queensideAttack", "collinearMove",
    )
    private val phases = setOf("opening", "middlegame", "endgame")

    fun kindOf(key: String): ThemeGroupKind = when {
        key in phases -> ThemeGroupKind.Phases
        key == "mate" || key.startsWith("mateIn") || key.endsWith("Mate") -> ThemeGroupKind.Mates
        key.endsWith("Endgame") -> ThemeGroupKind.Endgames
        key in tactics -> ThemeGroupKind.Tactics
        else -> ThemeGroupKind.Other
    }

    /** Non-empty groups only, in [ThemeGroupKind] order. Themes without puzzles are dropped. */
    fun group(themes: List<ThemeCount>): List<ThemeGroup> {
        val byKind = themes.filter { it.count > 0 }.groupBy { kindOf(it.key) }
        return ThemeGroupKind.entries.mapNotNull { k -> byKind[k]?.let { ThemeGroup(k, it) } }
    }
}
