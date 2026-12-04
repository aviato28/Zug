package app.zug.chess.core.engine

/** Pure parsing and formatting of UCI protocol lines. No I/O. */
object UciParser {
    enum class Bound { Exact, Lower, Upper }

    data class Info(
        val depth: Int,
        val multiPv: Int,
        val score: Score,
        val bound: Bound,
        val nodes: Long?,
        val nps: Long?,
        val timeMs: Long?,
        val pv: List<String>,
    ) {
        fun toPvLine() = PvLine(multiPv, depth, score, pv, nodes)
    }

    data class BestMove(val uci: String?, val ponder: String?)

    fun isUciOk(line: String) = line.trim() == "uciok"

    fun isReadyOk(line: String) = line.trim() == "readyok"

    /**
     * Parses an `info` line that carries a depth and a score (the ones that matter for analysis).
     * Returns null for other lines: `info string ...`, `info currmove ...`, lines without a score.
     */
    fun parseInfo(line: String): Info? {
        val t = line.trim().split(WHITESPACE).filter { it.isNotEmpty() }
        if (t.isEmpty() || t[0] != "info") return null
        var depth: Int? = null
        var multiPv = 1
        var score: Score? = null
        var bound = Bound.Exact
        var nodes: Long? = null
        var nps: Long? = null
        var time: Long? = null
        var pv: List<String> = emptyList()
        var i = 1
        while (i < t.size) {
            when (t[i]) {
                "string", "refutation", "currline" -> return null
                "depth" -> { depth = t.getOrNull(i + 1)?.toIntOrNull(); i += 2 }
                "multipv" -> { multiPv = t.getOrNull(i + 1)?.toIntOrNull() ?: 1; i += 2 }
                "nodes" -> { nodes = t.getOrNull(i + 1)?.toLongOrNull(); i += 2 }
                "nps" -> { nps = t.getOrNull(i + 1)?.toLongOrNull(); i += 2 }
                "time" -> { time = t.getOrNull(i + 1)?.toLongOrNull(); i += 2 }
                "score" -> {
                    val kind = t.getOrNull(i + 1)
                    val v = t.getOrNull(i + 2)?.toIntOrNull() ?: return null
                    score = when (kind) {
                        "cp" -> Score.Cp(v)
                        "mate" -> Score.Mate(v)
                        else -> return null
                    }
                    i += 3
                    when (t.getOrNull(i)) {
                        "lowerbound" -> { bound = Bound.Lower; i++ }
                        "upperbound" -> { bound = Bound.Upper; i++ }
                    }
                }
                "wdl" -> i += 4
                "pv" -> {
                    pv = t.subList(i + 1, t.size).takeWhile { UCI_MOVE.matches(it) }
                    i = t.size
                }
                else -> i += 2 // seldepth, hashfull, tbhits, currmove, currmovenumber, cpuload, ...
            }
        }
        if (depth == null || score == null) return null
        return Info(depth, multiPv, score, bound, nodes, nps, time, pv)
    }

    /** Parses `bestmove e2e4 [ponder e7e5]`; `bestmove (none)` gives a null [BestMove.uci]. */
    fun parseBestMove(line: String): BestMove? {
        val t = line.trim().split(WHITESPACE).filter { it.isNotEmpty() }
        if (t.size < 2 || t[0] != "bestmove") return null
        val best = t[1].takeIf { it != "(none)" && it != "0000" }
        val ponder = if (t.size >= 4 && t[2] == "ponder") t[3] else null
        return BestMove(best, ponder)
    }

    fun positionCommand(fen: String, moves: List<String> = emptyList()): String {
        val base = if (fen == "startpos") "position startpos" else "position fen ${fen.trim()}"
        return if (moves.isEmpty()) base else "$base moves ${moves.joinToString(" ")}"
    }

    fun goCommand(limits: SearchLimits): String = buildString {
        append("go")
        limits.depth?.let { append(" depth ").append(it) }
        limits.movetimeMs?.let { append(" movetime ").append(it) }
        limits.nodes?.let { append(" nodes ").append(it) }
    }

    fun setOptionCommand(name: String, value: String?): String =
        if (value == null) "setoption name $name" else "setoption name $name value $value"

    private val WHITESPACE = Regex("\\s+")
    private val UCI_MOVE = Regex("^[a-h][1-8][a-h][1-8][qrbn]?$")
}
