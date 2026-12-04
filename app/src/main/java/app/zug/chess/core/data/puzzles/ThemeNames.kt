package app.zug.chess.core.data.puzzles

/** Friendly names for Lichess puzzle theme keys. Unknown keys fall back to a split camelCase title. */
object ThemeNames {
    /** Themes that say nothing about the tactic (length, rating band, advantage); not shown as chips or ranked. */
    val NEUTRAL: Set<String> = setOf(
        "long", "short", "veryLong", "oneMove", "master", "masterVsMaster", "superGM",
        "advantage", "crushing", "equality",
    )

    private val names = mapOf(
        "advantage" to "Advantage",
        "advancedPawn" to "Advanced pawn",
        "anastasiaMate" to "Anastasia's mate",
        "arabianMate" to "Arabian mate",
        "attackingF2F7" to "Attacking f2/f7",
        "attraction" to "Attraction",
        "backRankMate" to "Back-rank mate",
        "balestraMate" to "Balestra mate",
        "collinearMove" to "Collinear move",
        "cornerMate" to "Corner mate",
        "discoveredCheck" to "Discovered check",
        "epauletteMate" to "Epaulette mate",
        "killBoxMate" to "Kill box mate",
        "morphysMate" to "Morphy's mate",
        "operaMate" to "Opera mate",
        "pillsburysMate" to "Pillsbury's mate",
        "swallowstailMate" to "Swallow's tail mate",
        "triangleMate" to "Triangle mate",
        "vukovicMate" to "Vukovic mate",
        "bishopEndgame" to "Bishop endgame",
        "bodenMate" to "Boden's mate",
        "capturingDefender" to "Removing the defender",
        "castling" to "Castling",
        "clearance" to "Clearance",
        "coercion" to "Coercion",
        "crushing" to "Crushing",
        "defensiveMove" to "Defensive move",
        "deflection" to "Deflection",
        "discoveredAttack" to "Discovered attack",
        "doubleBishopMate" to "Double bishop mate",
        "doubleCheck" to "Double check",
        "dovetailMate" to "Dovetail mate",
        "endgame" to "Endgame",
        "enPassant" to "En passant",
        "equality" to "Equality",
        "exposedKing" to "Exposed king",
        "fork" to "Fork",
        "hangingPiece" to "Hanging piece",
        "hookMate" to "Hook mate",
        "interference" to "Interference",
        "intermezzo" to "Intermezzo",
        "kingsideAttack" to "Kingside attack",
        "knightEndgame" to "Knight endgame",
        "long" to "Long puzzle",
        "master" to "Master games",
        "masterVsMaster" to "Master vs master",
        "mate" to "Checkmate",
        "mateIn1" to "Mate in 1",
        "mateIn2" to "Mate in 2",
        "mateIn3" to "Mate in 3",
        "mateIn4" to "Mate in 4",
        "mateIn5" to "Mate in 5",
        "middlegame" to "Middlegame",
        "oneMove" to "One-move puzzle",
        "opening" to "Opening",
        "pawnEndgame" to "Pawn endgame",
        "pin" to "Pin",
        "promotion" to "Promotion",
        "queenEndgame" to "Queen endgame",
        "queensideAttack" to "Queenside attack",
        "quietMove" to "Quiet move",
        "rookEndgame" to "Rook endgame",
        "queenRookEndgame" to "Queen and rook endgame",
        "sacrifice" to "Sacrifice",
        "short" to "Short puzzle",
        "skewer" to "Skewer",
        "smotheredMate" to "Smothered mate",
        "superGM" to "Super GM games",
        "trappedPiece" to "Trapped piece",
        "underPromotion" to "Underpromotion",
        "veryLong" to "Very long puzzle",
        "xRayAttack" to "X-ray attack",
        "zugzwang" to "Zugzwang",
    )

    /** Number of themes with an explicit friendly name. */
    val knownCount: Int get() = names.size

    fun nameOf(key: String): String = names[key] ?: titleCase(key)

    /** "mateIn2" -> "Mate in2" style fallback: split before capitals and digits, capitalise the first letter. */
    private fun titleCase(key: String): String {
        if (key.isEmpty()) return key
        val sb = StringBuilder()
        for ((i, c) in key.withIndex()) {
            if (i > 0 && (c.isUpperCase() || (c.isDigit() && !key[i - 1].isDigit()))) sb.append(' ')
            sb.append(if (i == 0) c.uppercaseChar() else c.lowercaseChar())
        }
        return sb.toString()
    }
}
