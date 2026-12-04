package app.zug.chess.feature.play

import app.zug.chess.core.chess.Side

/** Time controls offered for a bot game. [label] is what the user sees; [pgn] is the PGN TimeControl tag. */
enum class TimeControl(val label: String, val baseMinutes: Int, val incrementSeconds: Int) {
    None("None", 0, 0),
    Rapid10Plus5("10+5", 10, 5),
    Rapid15Plus10("15+10", 15, 10),
    Classical30Plus0("30+0", 30, 0);

    val isTimed: Boolean get() = this != None
    val baseMs: Long get() = baseMinutes * 60_000L
    val incrementMs: Long get() = incrementSeconds * 1_000L

    /** PGN TimeControl tag: "-" for untimed, otherwise seconds "600+5". */
    val pgn: String get() = if (isTimed) "${baseMinutes * 60}+$incrementSeconds" else "-"
}

/**
 * Two-sided chess clock with increment, driven by an explicit time source so it is trivial to test.
 * Only one side runs at a time. [onMoveMade] charges the mover for the elapsed time, adds the increment
 * and hands the clock to the opponent.
 */
class GameClock(initialMs: Long, private val incrementMs: Long) {
    private var whiteMs = initialMs
    private var blackMs = initialMs

    /** The side whose time is running, or null before the start / after [stop]. */
    var active: Side? = null
        private set
    private var lastTickMs = 0L

    fun start(side: Side, nowMs: Long) {
        active = side
        lastTickMs = nowMs
    }

    /** Time left for [side] at [nowMs], never below zero. */
    fun remaining(side: Side, nowMs: Long): Long {
        val base = if (side == Side.White) whiteMs else blackMs
        val spent = if (active == side) nowMs - lastTickMs else 0L
        return (base - spent).coerceAtLeast(0L)
    }

    /** The side that ran out of time at [nowMs], if any. */
    fun flagged(nowMs: Long): Side? = active?.takeIf { remaining(it, nowMs) <= 0L }

    fun onMoveMade(mover: Side, nowMs: Long) {
        if (active != mover) return
        val left = remaining(mover, nowMs)
        // A flagged side gets no increment.
        setRemaining(mover, if (left > 0) left + incrementMs else 0L)
        active = mover.opposite
        lastTickMs = nowMs
    }

    fun stop(nowMs: Long) {
        val side = active ?: return
        setRemaining(side, remaining(side, nowMs))
        active = null
    }

    /** Restores saved times (process death); the clock stays stopped until [start]. */
    fun restore(whiteLeftMs: Long, blackLeftMs: Long) {
        whiteMs = whiteLeftMs
        blackMs = blackLeftMs
        active = null
    }

    private fun setRemaining(side: Side, ms: Long) {
        if (side == Side.White) whiteMs = ms else blackMs = ms
    }
}

/** m:ss, or h:mm:ss beyond an hour. */
fun formatClock(ms: Long): String {
    val totalSeconds = (ms + 999) / 1000 // round up so 0:00 only shows at true zero
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
