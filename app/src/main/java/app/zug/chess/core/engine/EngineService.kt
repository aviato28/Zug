package app.zug.chess.core.engine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Single Stockfish process spoken to over UCI. Searches are serialised by a mutex, are cancellable
 * (cancellation sends `stop` and waits for the engine to settle) and the process is started lazily and
 * restarted if it dies. When the binary is missing (e.g. x86 emulators) [isAvailable] is false.
 */
@Singleton
class EngineService internal constructor(
    private val binary: () -> File?,
    private val dispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        binary = { File(context.applicationInfo.nativeLibraryDir, BINARY_NAME) },
        dispatcher = Dispatchers.IO,
    )

    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var session: Session? = null

    @Volatile
    private var startFailures = 0

    /** False when the binary is missing or the engine repeatedly failed to start. */
    val isAvailable: Boolean
        get() = binary()?.exists() == true && startFailures < MAX_START_FAILURES

    /**
     * Analyses [fen] with the engine at full strength and returns up to [multiPv] lines, best first.
     * Returns an empty list when the engine is unavailable.
     */
    suspend fun analyse(fen: String, limits: SearchLimits, multiPv: Int = 1): List<PvLine> =
        try {
            search(fen, limits, multiPv.coerceAtLeast(1), emptyMap()).lines
        } catch (_: EngineUnavailableException) {
            emptyList()
        }

    suspend fun analyse(fen: String, depth: Int, multiPv: Int = 1): List<PvLine> =
        analyse(fen, SearchLimits.depth(depth), multiPv)

    suspend fun analyseMovetime(fen: String, movetimeMs: Long, multiPv: Int = 1): List<PvLine> =
        analyse(fen, SearchLimits.movetime(movetimeMs), multiPv)

    /**
     * Best move for [fen]. [options] are UCI options applied for this search only; options set by an
     * earlier call and not repeated here revert to their defaults (strength limiting off).
     * @throws EngineUnavailableException when the engine cannot run.
     */
    suspend fun bestMove(fen: String, limits: SearchLimits, options: Map<String, String> = emptyMap()): EngineMove {
        val result = search(fen, limits, 1, options)
        val uci = result.best.uci ?: throw IllegalArgumentException("No legal move in position: $fen")
        return EngineMove(uci, result.best.ponder)
    }

    /** Tells the engine a new game starts (clears its hash). */
    suspend fun newGame() {
        mutex.withLock {
            try {
                withContext(dispatcher) {
                    val s = ensureStarted()
                    s.send("ucinewgame")
                    s.sync()
                }
            } catch (_: EngineUnavailableException) {
                // nothing to reset
            }
        }
    }

    /** Stops the process. A later call starts it again. Callers use this to recover from a hung search. */
    fun shutdown() {
        session?.close()
        session = null
    }

    private class SearchResult(val lines: List<PvLine>, val best: UciParser.BestMove)

    private class EngineDied : Exception()

    private suspend fun search(
        fen: String,
        limits: SearchLimits,
        multiPv: Int,
        options: Map<String, String>,
    ): SearchResult = mutex.withLock {
        var attempt = 0
        while (true) {
            try {
                return@withLock runSearch(fen, limits, multiPv, options)
            } catch (_: EngineDied) {
                shutdown()
                if (++attempt >= 2) throw EngineUnavailableException("Engine process died")
            }
        }
        @Suppress("UNREACHABLE_CODE")
        error("unreachable")
    }

    private suspend fun runSearch(
        fen: String,
        limits: SearchLimits,
        multiPv: Int,
        options: Map<String, String>,
    ): SearchResult = withContext(dispatcher) {
        val s = ensureStarted()
        try {
            s.applyOptions(desiredOptions(multiPv, options))
            s.send(UciParser.positionCommand(fen))
            s.send(UciParser.goCommand(limits))
        } catch (_: IOException) {
            throw EngineDied()
        } catch (_: TimeoutCancellationException) {
            // `isready` was never answered. This is a CancellationException, so left alone it would silently
            // cancel the caller (a view-model job would end without ever reporting a move).
            throw EngineDied()
        }
        val byPv = sortedMapOf<Int, PvLine>()
        try {
            while (true) {
                val line = s.lines.receiveCatching().getOrNull() ?: throw EngineDied()
                val best = UciParser.parseBestMove(line)
                if (best != null) return@withContext SearchResult(byPv.values.toList(), best)
                val info = UciParser.parseInfo(line) ?: continue
                if (info.bound == UciParser.Bound.Exact && info.pv.isNotEmpty()) byPv[info.multiPv] = info.toPvLine()
            }
            @Suppress("UNREACHABLE_CODE")
            error("unreachable")
        } catch (e: CancellationException) {
            withContext(NonCancellable) { s.stopAndDrain() }
            throw e
        }
    }

    private fun desiredOptions(multiPv: Int, options: Map<String, String>): Map<String, String> =
        LinkedHashMap<String, String>().apply {
            putAll(BASE_OPTIONS)
            put("MultiPV", multiPv.toString())
            putAll(options)
        }

    private suspend fun ensureStarted(): Session {
        session?.takeIf { it.process.isAlive }?.let { return it }
        shutdown()
        val file = binary()
        if (file == null || !file.exists()) throw EngineUnavailableException("Stockfish binary not found")
        val s = try {
            Session.start(file, scope)
        } catch (e: IOException) {
            startFailures++
            throw EngineUnavailableException("Cannot start Stockfish", e)
        }
        try {
            s.send("uci")
            s.readUntil(STARTUP_TIMEOUT_MS) { UciParser.isUciOk(it) }
            s.sync()
        } catch (e: Exception) {
            if (e is CancellationException && e !is TimeoutCancellationException) {
                s.close()
                throw e
            }
            s.close()
            startFailures++
            throw EngineUnavailableException("Stockfish did not complete the UCI handshake", e)
        }
        startFailures = 0
        session = s
        return s
    }

    private class Session(
        val process: Process,
        private val writer: BufferedWriter,
        val lines: Channel<String>,
        private val readerJob: Job,
    ) {
        /** Options the running process currently has. */
        private val applied = HashMap<String, String>()

        fun send(line: String) {
            writer.write(line)
            writer.write("\n")
            writer.flush()
        }

        suspend fun readUntil(timeoutMs: Long, predicate: (String) -> Boolean) {
            withTimeout(timeoutMs) {
                while (true) {
                    val l = lines.receiveCatching().getOrNull() ?: throw IOException("engine closed")
                    if (predicate(l)) return@withTimeout
                }
            }
        }

        suspend fun sync() {
            send("isready")
            readUntil(STARTUP_TIMEOUT_MS) { UciParser.isReadyOk(it) }
        }

        suspend fun applyOptions(desired: Map<String, String>) {
            var changed = false
            for ((k, v) in desired) {
                if (applied[k] != v) {
                    send(UciParser.setOptionCommand(k, v))
                    applied[k] = v
                    changed = true
                }
            }
            // Options the previous search set that this one does not: back to default.
            for (k in applied.keys.toList()) {
                if (k !in desired) {
                    val def = OPTION_DEFAULTS[k] ?: continue
                    send(UciParser.setOptionCommand(k, def))
                    applied.remove(k)
                    changed = true
                }
            }
            if (changed) sync()
        }

        /** Sends `stop` and discards output up to the `bestmove`; kills the process if it does not answer. */
        suspend fun stopAndDrain() {
            try {
                send("stop")
                withTimeout(STOP_TIMEOUT_MS) {
                    while (true) {
                        val l = lines.receiveCatching().getOrNull() ?: throw IOException("engine closed")
                        if (UciParser.parseBestMove(l) != null) break
                    }
                }
            } catch (_: Exception) {
                close()
            }
        }

        fun close() {
            runCatching { send("quit") }
            runCatching { process.destroyForcibly() }
            readerJob.cancel()
            lines.close()
        }

        companion object {
            fun start(file: File, scope: CoroutineScope): Session {
                val process = ProcessBuilder(file.absolutePath).redirectErrorStream(true).start()
                val writer = BufferedWriter(OutputStreamWriter(process.outputStream))
                val channel = Channel<String>(Channel.UNLIMITED)
                val job = scope.launch {
                    try {
                        BufferedReader(InputStreamReader(process.inputStream)).use { r ->
                            while (true) {
                                val l = r.readLine() ?: break
                                channel.trySend(l)
                            }
                        }
                    } catch (_: IOException) {
                        // process gone
                    } finally {
                        channel.close()
                    }
                }
                return Session(process, writer, channel, job)
            }
        }
    }

    companion object {
        const val BINARY_NAME = "libstockfish.so"
        private const val MAX_START_FAILURES = 3
        private const val STARTUP_TIMEOUT_MS = 15_000L
        private const val STOP_TIMEOUT_MS = 3_000L

        private val BASE_OPTIONS = mapOf(
            "Hash" to "32",
            "Threads" to (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4).toString(),
            "UCI_LimitStrength" to "false",
        )

        /** Values that "unset" an option a caller set for one search. */
        private val OPTION_DEFAULTS = mapOf(
            "UCI_LimitStrength" to "false",
            "UCI_Elo" to "1320",
            "Skill Level" to "20",
        )
    }
}
