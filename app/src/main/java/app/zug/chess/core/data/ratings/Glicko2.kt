package app.zug.chess.core.data.ratings

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/** A Glicko-2 rating on the familiar Glicko scale (1500 = average): [rating], deviation [rd], volatility [vol]. */
data class Glicko2Rating(val rating: Double, val rd: Double, val vol: Double)

/** One game result against an opponent: [score] is 1 for a win, 0.5 for a draw, 0 for a loss. */
data class Glicko2Game(val opponentRating: Double, val opponentRd: Double, val score: Double)

/**
 * Pure Glicko-2 (Glickman, "Example of the Glicko-2 system", 2013). Each call is one rating period; the
 * app treats every puzzle as its own period, i.e. [update] with a single [Glicko2Game].
 */
object Glicko2 {
    const val DEFAULT_TAU = 0.5
    const val MIN_RD = 30.0
    const val MAX_RD = 350.0
    private const val SCALE = 173.7178
    private const val EPSILON = 1e-6

    private fun g(phi: Double) = 1.0 / sqrt(1.0 + 3.0 * phi * phi / (PI * PI))
    private fun expected(mu: Double, muJ: Double, phiJ: Double) = 1.0 / (1.0 + exp(-g(phiJ) * (mu - muJ)))

    /** Single-game update against an opponent with [opponentRating] / [opponentRd]. */
    fun update(
        player: Glicko2Rating,
        opponentRating: Double,
        opponentRd: Double,
        score: Double,
        tau: Double = DEFAULT_TAU,
    ): Glicko2Rating = update(player, listOf(Glicko2Game(opponentRating, opponentRd, score)), tau)

    /** Updates [player] after a rating period with [games] (possibly none: then only the RD grows). */
    fun update(player: Glicko2Rating, games: List<Glicko2Game>, tau: Double = DEFAULT_TAU): Glicko2Rating {
        val mu = (player.rating - 1500.0) / SCALE
        val phi = player.rd / SCALE
        val sigma = player.vol

        if (games.isEmpty()) {
            val phiStar = sqrt(phi * phi + sigma * sigma)
            return Glicko2Rating(player.rating, (phiStar * SCALE).coerceAtMost(MAX_RD), sigma)
        }

        var vInv = 0.0
        var deltaSum = 0.0
        for (game in games) {
            val muJ = (game.opponentRating - 1500.0) / SCALE
            val phiJ = game.opponentRd / SCALE
            val gj = g(phiJ)
            val e = expected(mu, muJ, phiJ)
            vInv += gj * gj * e * (1.0 - e)
            deltaSum += gj * (game.score - e)
        }
        val v = 1.0 / vInv
        val delta = v * deltaSum

        val newSigma = newVolatility(phi, sigma, v, delta, tau)
        val phiStar = sqrt(phi * phi + newSigma * newSigma)
        val newPhi = 1.0 / sqrt(1.0 / (phiStar * phiStar) + 1.0 / v)
        val newMu = mu + newPhi * newPhi * deltaSum

        return Glicko2Rating(
            rating = newMu * SCALE + 1500.0,
            rd = (newPhi * SCALE).coerceIn(MIN_RD, MAX_RD),
            vol = newSigma,
        )
    }

    /** Step 5 of the paper: the Illinois algorithm for the new volatility. */
    private fun newVolatility(phi: Double, sigma: Double, v: Double, delta: Double, tau: Double): Double {
        val a = ln(sigma * sigma)
        val phi2 = phi * phi
        val delta2 = delta * delta
        fun f(x: Double): Double {
            val ex = exp(x)
            return ex * (delta2 - phi2 - v - ex) / (2.0 * (phi2 + v + ex) * (phi2 + v + ex)) - (x - a) / (tau * tau)
        }

        var lo = a
        var hi: Double
        if (delta2 > phi2 + v) {
            hi = ln(delta2 - phi2 - v)
        } else {
            var k = 1
            while (f(a - k * tau) < 0) k++
            hi = a - k * tau
        }
        var fLo = f(lo)
        var fHi = f(hi)
        while (abs(hi - lo) > EPSILON) {
            val c = lo + (lo - hi) * fLo / (fHi - fLo)
            val fC = f(c)
            if (fC * fHi <= 0) {
                lo = hi
                fLo = fHi
            } else {
                fLo /= 2.0
            }
            hi = c
            fHi = fC
        }
        return exp(lo / 2.0)
    }

    /** Elo expected score of [rating] against [opponent] (logistic, 400 scale). */
    fun eloExpected(rating: Double, opponent: Double): Double = 1.0 / (1.0 + Math.pow(10.0, (opponent - rating) / 400.0))
}
