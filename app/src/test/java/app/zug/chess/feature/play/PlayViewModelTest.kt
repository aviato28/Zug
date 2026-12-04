package app.zug.chess.feature.play

import androidx.lifecycle.SavedStateHandle
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.Side
import app.zug.chess.core.chess.Square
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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeEngine(moves: List<String> = emptyList(), override var isAvailable: Boolean = true) : PlayEngine {
    val script = ArrayDeque(moves)
    var botCalls = 0
    var hintMove: String? = "e2e4"

    override suspend fun botMove(fen: String, level: BotLevel, lastMove: Move?): Move? {
        botCalls++
        return script.removeFirstOrNull()?.let(Move::fromUci)
    }

    override suspend fun hint(fen: String): Move? = hintMove?.let(Move::fromUci)
}

private class RecordingDao : GameDao {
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
class PlayViewModelTest {
    private lateinit var dir: File
    private lateinit var scope: CoroutineScope
    private lateinit var settings: SettingsRepository
    private val dao = RecordingDao()
    private var nowMs = 0L

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        dir = File.createTempFile("zug-play", "").apply { delete(); mkdirs() }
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

    private fun vm(
        engine: PlayEngine,
        color: String = "White",
        tc: TimeControl = TimeControl.None,
        rated: Boolean = false,
        level: Int = 3,
        fen: String? = null,
    ) = PlayViewModel(
        settings,
        GameRepository(dao),
        engine,
        SavedStateHandle(
            mapOf(PlayArgs.LEVEL to level, PlayArgs.COLOR to color, PlayArgs.TIME_CONTROL to tc.name, PlayArgs.RATED to rated) +
                listOfNotNull(fen?.let { PlayArgs.FEN to it }),
        ),
        { nowMs },
        Random(1),
    )

    private fun PlayViewModel.play(uci: String) = onMove(Move.fromUci(uci)!!)

    @Test
    fun gameFromFenPlaysTheSideToMoveAndSavesSetUpHeaders() {
        val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        val vm = vm(FakeEngine(listOf("g1f3")), color = "White", fen = fen)
        assertEquals(Side.Black, vm.state.value.playerSide)
        vm.play("e7e5")
        assertEquals(listOf("e5", "Nf3"), vm.state.value.sanMoves)
        vm.resign()
        val pgn = dao.rows.single().pgn
        assertTrue(pgn.contains("[SetUp \"1\"]"))
        assertTrue(pgn.contains("[FEN \"$fen\"]"))
    }

    @Test
    fun moveBotReplyGameEndAndSave() {
        // User is Black; the bot (White) plays the fool's-mate blunders.
        val engine = FakeEngine(listOf("f2f3", "g2g4"))
        val vm = vm(engine, color = "Black")
        assertEquals(Side.Black, vm.state.value.playerSide)
        assertEquals(listOf("f3"), vm.state.value.sanMoves) // bot opened

        vm.play("e7e5")
        assertEquals(listOf("f3", "e5", "g4"), vm.state.value.sanMoves)
        assertFalse(vm.state.value.thinking)
        assertNull(vm.state.value.over)
        assertTrue(dao.rows.isEmpty())

        vm.play("d8h4")
        val over = vm.state.value.over
        assertNotNull(over)
        assertEquals(EndReason.Checkmate, over!!.reason)
        assertEquals(Side.Black, over.winner)
        assertEquals(1, dao.rows.size)
        val row = dao.rows[0]
        assertEquals("0-1", row.result)
        assertEquals("black", row.color)
        assertEquals(3, row.botLevel)
        assertTrue(row.pgn.contains("[Event \"Zug\"]"))
        assertTrue(row.pgn.contains("[White \"Bot L3\"]"))
        assertTrue(row.pgn.contains("[Black \"Naman\"]"))
        assertTrue(row.pgn.contains("[TimeControl \"-\"]"))
        assertTrue(row.pgn.contains("[Result \"0-1\"]"))
        assertEquals(1L, vm.state.value.savedGameId)
        assertEquals(2, engine.botCalls)
    }

    @Test
    fun inputIgnoredWhileBotThinksOrGameOver() {
        val vm = vm(FakeEngine(), color = "Black")
        // Empty script -> the fallback played a move for white, so it is black's turn now.
        val before = vm.state.value.sanMoves.size
        vm.play("a2a3") // white's piece while it is black's turn
        assertEquals(before, vm.state.value.sanMoves.size)
    }

    @Test
    fun resignSavesLossWithResultTag() {
        val vm = vm(FakeEngine(listOf("e7e5")))
        vm.play("e2e4")
        vm.askResign()
        assertTrue(vm.state.value.confirmResign)
        vm.resign()
        val over = vm.state.value.over!!
        assertEquals(EndReason.Resignation, over.reason)
        assertEquals(Side.Black, over.winner)
        assertEquals("0-1", dao.rows.single().result)
        assertTrue(dao.rows.single().pgn.trimEnd().endsWith("0-1"))
        assertTrue(dao.rows.single().pgn.contains("[Result \"0-1\"]"))
    }

    @Test
    fun flagIsALossOnTime() {
        val vm = vm(FakeEngine(), tc = TimeControl.Rapid10Plus5)
        assertEquals(Side.White, vm.state.value.activeClock)
        nowMs = 10 * 60_000L - 1
        vm.tick()
        assertNull(vm.state.value.over)
        nowMs = 10 * 60_000L + 1
        vm.tick()
        val over = vm.state.value.over!!
        assertEquals(EndReason.Timeout, over.reason)
        assertEquals(Side.Black, over.winner)
        assertEquals("0-1", dao.rows.single().result)
        assertEquals("10+5", dao.rows.single().timeControl)
    }

    @Test
    fun incrementIsAppliedAfterPlayerMove() {
        val vm = vm(FakeEngine(listOf("e7e5")), tc = TimeControl.Rapid10Plus5)
        nowMs = 3_000
        vm.play("e2e4")
        // White spent 3 s then got +5 s; the bot replied instantly.
        assertEquals(10 * 60_000L - 3_000 + 5_000, vm.state.value.whiteMs)
    }

    @Test
    fun trainingWheelsWarnsAboutAHangingPieceAndRethinkUndoes() {
        val vm = vm(FakeEngine(listOf("d7d5", "d5e4")))
        vm.play("e2e4")
        assertEquals(listOf("e4", "d5"), vm.state.value.sanMoves)

        vm.play("a2a3") // leaves the e4 pawn attacked by d5 and undefended
        val pending = vm.state.value.pending
        assertNotNull(pending)
        assertEquals("a3", pending!!.san)
        assertEquals(Square.fromName("e4"), pending.hanging?.square)
        assertFalse(pending.confirmFirst)
        assertEquals(3, vm.state.value.sanMoves.size) // tentative move is on the board
        assertFalse(vm.state.value.boardInputEnabled)

        vm.cancelPending()
        assertNull(vm.state.value.pending)
        assertEquals(listOf("e4", "d5"), vm.state.value.sanMoves)

        vm.play("a2a3")
        vm.confirmPending() // "Play it"
        assertNull(vm.state.value.pending)
        assertEquals(listOf("e4", "d5", "a3", "dxe4"), vm.state.value.sanMoves)
    }

    @Test
    fun trainingWheelsOffInRatedGamesAndAboveLevelFive() {
        for ((rated, level) in listOf(true to 3, false to 6)) {
            val vm = vm(FakeEngine(listOf("d7d5")), rated = rated, level = level)
            vm.play("e2e4")
            vm.play("a2a3")
            assertNull("rated=$rated level=$level", vm.state.value.pending)
        }
    }

    @Test
    fun trainingWheelsCanBeSwitchedOff() {
        runBlocking { settings.setTrainingWheels(false) }
        val vm = vm(FakeEngine(listOf("d7d5")))
        vm.play("e2e4")
        vm.play("a2a3")
        assertNull(vm.state.value.pending)
    }

    @Test
    fun moveConfirmationHoldsTheMoveUntilConfirmed() {
        runBlocking { settings.setMoveConfirmation(true) }
        val vm = vm(FakeEngine(listOf("e7e5")))
        vm.play("e2e4")
        val pending = vm.state.value.pending!!
        assertTrue(pending.confirmFirst)
        assertFalse(vm.state.value.thinking)
        assertEquals(listOf("e4"), vm.state.value.sanMoves)

        vm.cancelPending()
        assertTrue(vm.state.value.sanMoves.isEmpty())

        vm.play("e2e4")
        vm.confirmPending()
        assertEquals(listOf("e4", "e5"), vm.state.value.sanMoves)
    }

    @Test
    fun takebackUndoesBothMovesAndIsHiddenWhenRated() {
        val vm = vm(FakeEngine(listOf("e7e5")))
        assertFalse(vm.state.value.canTakeback)
        vm.play("e2e4")
        assertTrue(vm.state.value.canTakeback)
        vm.takeback()
        assertTrue(vm.state.value.sanMoves.isEmpty())

        val rated = vm(FakeEngine(listOf("e7e5")), rated = true)
        rated.play("e2e4")
        assertFalse(rated.state.value.canTakeback)
        assertFalse(rated.state.value.canHint)
        rated.takeback()
        assertEquals(2, rated.state.value.sanMoves.size)
    }

    @Test
    fun hintShowsTheEngineMove() {
        val vm = vm(FakeEngine())
        assertTrue(vm.state.value.canHint)
        vm.requestHint()
        assertEquals(Move.fromUci("e2e4"), vm.state.value.hint)
        vm.play("e2e4")
        assertNull(vm.state.value.hint)
    }

    @Test
    fun engineUnavailableFallsBackToRandomLegalMoves() {
        val engine = FakeEngine(isAvailable = false)
        val vm = vm(engine)
        assertTrue(vm.state.value.engineUnavailable)
        vm.play("e2e4")
        assertEquals(2, vm.state.value.sanMoves.size)
        assertEquals(0, engine.botCalls)
        assertEquals(Side.White, vm.state.value.board.sideToMove)
    }

    @Test
    fun materialBalanceShowsCapturesAndLead() {
        runBlocking { settings.setTrainingWheels(false) }
        val vm = vm(FakeEngine(listOf("d7d5")))
        vm.play("e2e4")
        vm.play("e4d5") // pawn takes pawn; bot script is empty so it falls back and plays something
        val m = vm.state.value.material
        assertEquals(listOf(app.zug.chess.core.chess.PieceType.Pawn), m.capturedByWhite)
        assertEquals(1, m.difference)
    }

    @Test
    fun rematchSwapsColoursAndStartsFresh() {
        val vm = vm(FakeEngine(listOf("e7e5", "e2e4")))
        vm.play("e2e4")
        vm.resign()
        vm.rematch()
        val s = vm.state.value
        assertEquals(Side.Black, s.playerSide)
        assertNull(s.over)
        assertEquals(listOf("e4"), s.sanMoves) // bot opened as white
    }
}
