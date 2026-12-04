package app.zug.chess.feature.play

import androidx.lifecycle.SavedStateHandle
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.Side
import app.zug.chess.core.data.db.Game
import app.zug.chess.core.data.db.GameDao
import app.zug.chess.core.data.games.GameRepository
import app.zug.chess.core.data.settings.SettingsRepository
import app.zug.chess.core.engine.BotLevel
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** An engine whose behaviour per call is scripted; used to make the bot hang, throw, lie or stay silent. */
private class ScriptedEngine(var behaviour: suspend (String) -> Move?) : PlayEngine {
    override val isAvailable = true
    var botCalls = 0
    var resets = 0
    var hintBehaviour: suspend (String) -> Move? = { Move.fromUci("e2e4") }

    override suspend fun botMove(fen: String, level: BotLevel, lastMove: Move?): Move? {
        botCalls++
        return behaviour(fen)
    }

    override suspend fun hint(fen: String): Move? = hintBehaviour(fen)

    override suspend fun reset() {
        resets++
    }
}

private class MemoryDao : GameDao {
    val rows = ArrayList<Game>()
    override suspend fun insert(game: Game): Long {
        rows += game.copy(id = rows.size + 1L)
        return rows.size.toLong()
    }
    override suspend fun update(game: Game) = Unit
    override suspend fun get(id: Long): Game? = rows.firstOrNull { it.id == id }
    override fun observeAll(): Flow<List<Game>> = MutableStateFlow(rows.toList())
    override suspend fun markAnalysed(id: Long) = Unit
    override suspend fun delete(id: Long) = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlayViewModelRobustnessTest {
    private lateinit var dir: File
    private lateinit var scope: CoroutineScope
    private lateinit var settings: SettingsRepository
    private lateinit var scheduler: TestCoroutineScheduler
    private val dao = MemoryDao()

    @Before
    fun setUp() {
        scheduler = TestCoroutineScheduler()
        Dispatchers.setMain(UnconfinedTestDispatcher(scheduler))
        dir = File.createTempFile("zug-play-robust", "").apply { delete(); mkdirs() }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        settings = SettingsRepository(
            androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = scope) {
                File(dir, "settings.preferences_pb")
            },
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
        dir.deleteRecursively()
        Dispatchers.resetMain()
    }

    private fun vm(engine: PlayEngine, color: String = "White", rated: Boolean = false, level: Int = 3) = PlayViewModel(
        settings,
        GameRepository(dao),
        engine,
        SavedStateHandle(
            mapOf(
                PlayArgs.LEVEL to level,
                PlayArgs.COLOR to color,
                PlayArgs.TIME_CONTROL to TimeControl.None.name,
                PlayArgs.RATED to rated,
            ),
        ),
        { 0L },
        Random(1),
    )

    private fun PlayViewModel.play(uci: String) = onMove(Move.fromUci(uci)!!)

    private fun advance(ms: Long) {
        scheduler.advanceTimeBy(ms)
        scheduler.runCurrent()
    }

    /** After the bot has answered (by whatever means) it is the player's turn and a move goes through. */
    private fun assertPlayable(vm: PlayViewModel, move: String, @Suppress("UNUSED_PARAMETER") unused: Int = 0) {
        val s = vm.state.value
        assertFalse("still thinking", s.thinking)
        assertTrue("board input disabled", s.boardInputEnabled)
        vm.play(move)
        assertTrue("move $move was refused", vm.state.value.sanMoves.size > s.sanMoves.size)
    }

    @Test
    fun hangingEngineTimesOutAndTheBotPlaysARandomLegalMove() {
        val engine = ScriptedEngine { awaitCancellation() }
        val vm = vm(engine)
        vm.play("e2e4")
        assertTrue(vm.state.value.thinking)
        advance(7_900)
        assertTrue("must still be waiting before the timeout", vm.state.value.thinking)
        advance(200)
        assertEquals(2, vm.state.value.sanMoves.size)
        assertEquals(1, engine.resets)
        assertPlayable(vm, "d2d4", 4)
    }

    @Test
    fun engineThatThrowsFallsBackAndIsRestarted() {
        val engine = ScriptedEngine { error("boom") }
        val vm = vm(engine)
        vm.play("e2e4")
        assertEquals(2, vm.state.value.sanMoves.size)
        assertEquals(1, engine.resets)
        assertPlayable(vm, "d2d4", 4)
    }

    @Test
    fun aTimeoutExceptionLeakingOutOfTheEngineDoesNotKillTheBotJob() {
        // EngineService used to let TimeoutCancellationException escape; it is a CancellationException and so
        // silently ended the view-model job with `thinking` still true.
        val engine = ScriptedEngine {
            kotlinx.coroutines.withTimeout(1) { awaitCancellation() }
        }
        val vm = vm(engine)
        vm.play("e2e4")
        advance(10)
        assertEquals(2, vm.state.value.sanMoves.size)
        assertPlayable(vm, "d2d4", 4)
    }

    @Test
    fun illegalEngineMoveIsRejectedAndReplacedByALegalOne() {
        for (bad in listOf("a1a8", "e2e4", "e7e8q", "h7h5x")) {
            val engine = ScriptedEngine { Move.fromUci(bad) ?: error("unparsable") }
            val vm = vm(engine)
            vm.play("e2e4")
            val sans = vm.state.value.sanMoves
            assertEquals("bad=$bad", 2, sans.size)
            assertPlayable(vm, "d2d4", 4)
        }
    }

    @Test
    fun nullEngineMoveFallsBack() {
        val vm = vm(ScriptedEngine { null })
        vm.play("e2e4")
        assertEquals(2, vm.state.value.sanMoves.size)
        assertPlayable(vm, "d2d4", 4)
    }

    @Test
    fun botOpeningMoveAlsoSurvivesAHang() {
        val vm = vm(ScriptedEngine { awaitCancellation() }, color = "Black")
        assertTrue(vm.state.value.thinking)
        advance(8_100)
        assertEquals(1, vm.state.value.sanMoves.size)
        assertPlayable(vm, "e7e5", 3.coerceAtLeast(2))
    }

    @Test
    fun hangingHintGivesUpAndDoesNotBlockTheGame() {
        val engine = ScriptedEngine { Move.fromUci("e7e5") }
        engine.hintBehaviour = { awaitCancellation() }
        val vm = vm(engine)
        vm.requestHint()
        advance(5_100)
        assertNull(vm.state.value.hint)
        assertEquals(1, engine.resets)
        vm.play("e2e4")
        assertEquals(listOf("e4", "e5"), vm.state.value.sanMoves)
    }

    @Test
    fun illegalHintIsDropped() {
        val engine = ScriptedEngine { Move.fromUci("e7e5") }
        engine.hintBehaviour = { Move.fromUci("a1a8") }
        val vm = vm(engine)
        vm.requestHint()
        assertNull(vm.state.value.hint)
    }

    @Test
    fun playingWhileAHintIsRunningCancelsTheHint() {
        val engine = ScriptedEngine { Move.fromUci("e7e5") }
        engine.hintBehaviour = { awaitCancellation() }
        val vm = vm(engine)
        vm.requestHint()
        vm.play("e2e4")
        assertEquals(listOf("e4", "e5"), vm.state.value.sanMoves)
        advance(6_000)
        assertEquals("a cancelled hint must not reset the engine", 0, engine.resets)
    }

    @Test
    fun rematchWhileTheBotIsThinkingDoesNotLeaveThinkingStuck() {
        val engine = ScriptedEngine { awaitCancellation() }
        val vm = vm(engine)
        vm.play("e2e4")
        assertTrue(vm.state.value.thinking)
        vm.resign()
        assertFalse(vm.state.value.thinking)
        engine.behaviour = { Move.fromUci("e2e4") }
        vm.rematch() // now Black; the bot opens
        assertFalse(vm.state.value.thinking)
        assertEquals(Side.Black, vm.state.value.playerSide)
        assertPlayable(vm, "e7e5", 3.coerceAtLeast(2))
    }

    @Test
    fun rematchWhileThinkingKeepsTheNewSearchAliveWhenTheOldOneIsCancelled() {
        // The old job's cleanup must not flip `thinking` off for the search that replaced it.
        val engine = ScriptedEngine { awaitCancellation() }
        val vm = vm(engine)
        vm.play("e2e4")
        vm.resign()
        vm.rematch() // Black: new bot search starts, hangs
        assertTrue(vm.state.value.thinking)
        advance(8_100)
        assertFalse(vm.state.value.thinking)
        assertEquals(1, vm.state.value.sanMoves.size)
    }

    // --- pending (training wheels / confirmation) must never leave input blocked ------------------------

    private fun hangingSetup(): Pair<PlayViewModel, ScriptedEngine> {
        val moves = ArrayDeque(listOf("d7d5", "d5e4"))
        val engine = ScriptedEngine { moves.removeFirstOrNull()?.let(Move::fromUci) }
        val vm = vm(engine)
        vm.play("e2e4")
        vm.play("a2a3") // leaves e4 attacked
        assertNotNull(vm.state.value.pending)
        assertFalse(vm.state.value.boardInputEnabled)
        return vm to engine
    }

    @Test
    fun sheetDismissedBySwipeOrBackIsRethink() {
        val (vm, _) = hangingSetup()
        vm.cancelPending() // ZugBottomSheet.onDismiss is wired to cancelPending
        assertNull(vm.state.value.pending)
        assertTrue(vm.state.value.boardInputEnabled)
        vm.cancelPending() // a second dismissal callback is harmless
        assertEquals(listOf("e4", "d5"), vm.state.value.sanMoves)
    }

    @Test
    fun resignWithAPendingMoveClearsIt() {
        val (vm, _) = hangingSetup()
        vm.askResign()
        vm.resign()
        val s = vm.state.value
        assertNull(s.pending)
        assertFalse(s.confirmResign)
        assertNotNull(s.over)
    }

    @Test
    fun rematchAndNewGameWithAPendingMoveClearsIt() {
        val (vm, engine) = hangingSetup()
        engine.behaviour = { null }
        vm.resign()
        vm.rematch()
        assertNull(vm.state.value.pending)
        assertNull(vm.state.value.over)
        assertTrue(vm.state.value.boardInputEnabled)
    }

    @Test
    fun resignDialogOpenWhenTheGameEndsIsClosed() {
        val moves = ArrayDeque(listOf("f2f3", "g2g4"))
        val vm = vm(ScriptedEngine { moves.removeFirstOrNull()?.let(Move::fromUci) }, color = "Black")
        vm.play("e7e5")
        vm.askResign()
        vm.play("d8h4") // mate
        assertNotNull(vm.state.value.over)
        assertFalse("resign dialog must not linger over the result", vm.state.value.confirmResign)
    }

    @Test
    fun confirmationThenSheetThenPlayItFlow() {
        runBlocking { settings.setMoveConfirmation(true) }
        val moves = ArrayDeque(listOf("d7d5", "d5e4"))
        val vm = vm(ScriptedEngine { moves.removeFirstOrNull()?.let(Move::fromUci) })
        vm.play("e2e4")
        vm.confirmPending()
        vm.play("a2a3")
        assertTrue(vm.state.value.pending!!.confirmFirst)
        vm.confirmPending() // -> sheet
        assertFalse(vm.state.value.pending!!.confirmFirst)
        vm.cancelPending() // swipe away
        assertNull(vm.state.value.pending)
        assertTrue(vm.state.value.boardInputEnabled)
    }

    @Test
    fun flagWhilePendingClearsPending() {
        runBlocking { settings.setMoveConfirmation(true) }
        var now = 0L
        val vm = PlayViewModel(
            settings,
            GameRepository(dao),
            ScriptedEngine { Move.fromUci("e7e5") },
            SavedStateHandle(
                mapOf(
                    PlayArgs.LEVEL to 3,
                    PlayArgs.COLOR to "White",
                    PlayArgs.TIME_CONTROL to TimeControl.Rapid10Plus5.name,
                    PlayArgs.RATED to false,
                ),
            ),
            { now },
            Random(1),
        )
        vm.play("e2e4")
        assertNotNull(vm.state.value.pending)
        now = 11 * 60_000L
        vm.tick()
        assertNull(vm.state.value.pending)
        assertNotNull(vm.state.value.over)
    }

    @Test
    fun takebackKeepsTheGameGoing() {
        val moves = ArrayDeque(listOf("e7e5", "b8c6"))
        val vm = vm(ScriptedEngine { moves.removeFirstOrNull()?.let(Move::fromUci) })
        vm.play("e2e4")
        vm.play("g1f3")
        vm.takeback()
        assertEquals(listOf("e4", "e5"), vm.state.value.sanMoves)
        assertTrue(vm.state.value.boardInputEnabled)
    }

    @Test
    fun timeoutExceptionTypeIsACancellationException() {
        // Documents why the view-model has to catch TimeoutCancellationException explicitly.
        assertTrue(kotlin.coroutines.cancellation.CancellationException::class.java.isAssignableFrom(TimeoutCancellationException::class.java))
    }
}
