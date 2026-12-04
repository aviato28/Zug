package app.zug.chess.core.engine

import androidx.compose.runtime.Immutable

/** Engine evaluation from the point of view of the side to move. */
sealed interface Score {
    data class Cp(val cp: Int) : Score

    /** Moves until mate; positive = side to move mates, negative = side to move gets mated. */
    data class Mate(val moves: Int) : Score

    /** Centipawn-like value; mates map to +-[MATE_CP] adjusted by distance. */
    fun toCentipawns(): Int = when (this) {
        is Cp -> cp
        is Mate -> if (moves > 0) MATE_CP - moves else -MATE_CP - moves
    }

    companion object {
        const val MATE_CP = 100_000
    }
}

/** One analysed line. [pv] is a list of UCI moves; [multiPv] is 1-based. */
@Immutable
data class PvLine(
    val multiPv: Int,
    val depth: Int,
    val score: Score,
    val pv: List<String>,
    val nodes: Long? = null,
) {
    val bestMoveUci: String? get() = pv.firstOrNull()
}

@Immutable
data class EngineMove(val uci: String, val ponder: String? = null)

/** Search limits for `go`. At least one must be set; several may be combined. */
@Immutable
data class SearchLimits(val depth: Int? = null, val movetimeMs: Long? = null, val nodes: Long? = null) {
    init {
        require(depth != null || movetimeMs != null || nodes != null) { "Need at least one search limit" }
    }

    companion object {
        fun depth(d: Int) = SearchLimits(depth = d)
        fun movetime(ms: Long) = SearchLimits(movetimeMs = ms)
        fun nodes(n: Long) = SearchLimits(nodes = n)
    }
}

/** The engine binary is missing, cannot start, or died and could not be restarted. */
class EngineUnavailableException(message: String, cause: Throwable? = null) : Exception(message, cause)
