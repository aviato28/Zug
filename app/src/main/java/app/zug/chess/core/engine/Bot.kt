package app.zug.chess.core.engine

import app.zug.chess.core.chess.ChessGame
import app.zug.chess.core.chess.Move
import javax.inject.Inject
import kotlin.math.exp
import kotlin.random.Random
import kotlinx.coroutines.delay

/** Bot strength 1..10 with the approximate rating shown in the UI. */
enum class BotLevel(val level: Int, val rating: Int) {
    L1(1, 400), L2(2, 600), L3(3, 800), L4(4, 1000), L5(5, 1200),
    L6(6, 1400), L7(7, 1600), L8(8, 1800), L9(9, 2100), L10(10, 2400);

    /** Levels 1-5 play by picking among MultiPV candidates; 6-10 use Stockfish's own strength limiter. */
    val usesCandidateNoise: Boolean get() = level <= 5

    val label: String get() = "~$rating"

    companion object {
        fun fromLevel(level: Int): BotLevel = entries[(level - 1).coerceIn(0, entries.size - 1)]
    }
}

/** Tuning for the candidate-noise levels. */
data class NoiseParams(
    /** Number of candidate lines requested from the engine. */
    val multiPv: Int,
    val depth: Int,
    /** Softmax temperature in centipawns: larger = flatter choice among candidates. */
    val temperatureCp: Int,
    /** Chance of deliberately picking a clearly worse candidate. */
    val blunderProbability: Double,
    /** A candidate counts as "clearly worse" when it loses at least this many cp against the best. */
    val blunderMinLossCp: Int,
)

object BotTuning {
    /** Stockfish's lowest UCI_Elo. */
    const val ENGINE_MIN_ELO = 1320

    const val ELO_MODE_MOVETIME_MS = 400L

    fun noiseParams(level: BotLevel): NoiseParams = when (level) {
        BotLevel.L1 -> NoiseParams(multiPv = 8, depth = 1, temperatureCp = 250, blunderProbability = 0.30, blunderMinLossCp = 150)
        BotLevel.L2 -> NoiseParams(multiPv = 8, depth = 1, temperatureCp = 200, blunderProbability = 0.22, blunderMinLossCp = 150)
        BotLevel.L3 -> NoiseParams(multiPv = 7, depth = 2, temperatureCp = 150, blunderProbability = 0.15, blunderMinLossCp = 120)
        BotLevel.L4 -> NoiseParams(multiPv = 6, depth = 3, temperatureCp = 100, blunderProbability = 0.08, blunderMinLossCp = 100)
        BotLevel.L5 -> NoiseParams(multiPv = 5, depth = 4, temperatureCp = 70, blunderProbability = 0.04, blunderMinLossCp = 100)
        else -> error("Level $level does not use candidate noise")
    }

    fun uciElo(level: BotLevel): Int = maxOf(ENGINE_MIN_ELO, level.rating)
}

/** Pure move selection among engine candidates. */
object BotMoveSelector {
    /**
     * Picks one of [lines] (best first by [PvLine.multiPv]). With probability
     * [NoiseParams.blunderProbability] picks uniformly among candidates that are clearly worse than the best;
     * otherwise samples with softmax weights over the evaluation, so better moves (including free captures)
     * are favoured but not guaranteed. Returns null when [lines] has no usable line.
     */
    fun select(lines: List<PvLine>, params: NoiseParams, random: Random): PvLine? {
        val cands = lines.filter { it.pv.isNotEmpty() }.sortedBy { it.multiPv }
        if (cands.isEmpty()) return null
        if (cands.size == 1) return cands[0]
        val scores = cands.map { it.score.toCentipawns() }
        val best = scores.max()

        if (random.nextDouble() < params.blunderProbability) {
            val worse = cands.indices.filter { best - scores[it] >= params.blunderMinLossCp }
            if (worse.isNotEmpty()) return cands[worse[random.nextInt(worse.size)]]
        }

        // Cap the loss so a huge mate score on one line does not zero out every other weight to NaN.
        val weights = scores.map { exp(-(best - it).coerceAtMost(2000).toDouble() / params.temperatureCp) }
        var r = random.nextDouble() * weights.sum()
        for (i in cands.indices) {
            r -= weights[i]
            if (r <= 0) return cands[i]
        }
        return cands.last()
    }
}

/** Source of "thinking" delays. Pure so it can be tested with a seeded [Random]. */
object BotThinkTime {
    const val MIN_MS = 500L
    const val MAX_MS = 2000L
    const val RECAPTURE_MIN_MS = 300L
    const val RECAPTURE_MAX_MS = 800L

    fun next(random: Random, obviousRecapture: Boolean): Long =
        if (obviousRecapture) {
            random.nextLong(RECAPTURE_MIN_MS, RECAPTURE_MAX_MS + 1)
        } else {
            random.nextLong(MIN_MS, MAX_MS + 1)
        }
}

/** Plays a move for the computer opponent at a given [BotLevel]. */
class Bot internal constructor(
    private val engine: EngineService,
    private val random: Random,
    private val nowMs: () -> Long,
    private val sleep: suspend (Long) -> Unit,
) {
    @Inject
    constructor(engine: EngineService) : this(engine, Random.Default, System::currentTimeMillis, { delay(it) })

    val isAvailable: Boolean get() = engine.isAvailable

    /**
     * Chooses a reply for [fen] at [level], then waits so the total time is a human-like 0.5-2 s
     * (shorter when the move recaptures on the square of [lastMove]). Returns null when the engine is
     * unavailable or there is no legal move.
     */
    suspend fun chooseMove(fen: String, level: BotLevel, lastMove: Move? = null): Move? {
        if (!engine.isAvailable) return null
        val started = nowMs()
        val uci = try {
            if (level.usesCandidateNoise) noiseMove(fen, level) else eloMove(fen, level)
        } catch (_: EngineUnavailableException) {
            null
        } catch (_: IllegalArgumentException) {
            null // no legal move
        } ?: return null
        val move = Move.fromUci(uci) ?: return null

        val recapture = lastMove != null && move.to == lastMove.to && capturesOn(fen, move)
        val remaining = BotThinkTime.next(random, recapture) - (nowMs() - started)
        if (remaining > 0) sleep(remaining)
        return move
    }

    private suspend fun noiseMove(fen: String, level: BotLevel): String? {
        val p = BotTuning.noiseParams(level)
        val lines = engine.analyse(fen, SearchLimits.depth(p.depth), p.multiPv)
        return BotMoveSelector.select(lines, p, random)?.bestMoveUci
    }

    private suspend fun eloMove(fen: String, level: BotLevel): String =
        engine.bestMove(
            fen,
            SearchLimits.movetime(BotTuning.ELO_MODE_MOVETIME_MS),
            mapOf(
                "UCI_LimitStrength" to "true",
                "UCI_Elo" to BotTuning.uciElo(level).toString(),
            ),
        ).uci

    private fun capturesOn(fen: String, move: Move): Boolean {
        val game = ChessGame.fromFen(fen) ?: return false
        return game.state.pieceAt(move.to) != null
    }
}
