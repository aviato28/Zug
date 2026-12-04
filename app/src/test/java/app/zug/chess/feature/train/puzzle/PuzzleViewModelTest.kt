package app.zug.chess.feature.train.puzzle

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.SavedStateHandle
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.Square
import app.zug.chess.core.data.db.Game
import app.zug.chess.core.data.db.GameDao
import app.zug.chess.core.data.db.PersonalPuzzle
import app.zug.chess.core.data.db.PersonalPuzzleDao
import app.zug.chess.core.data.db.PuzzleAttempt
import app.zug.chess.core.data.db.PuzzleAttemptDao
import app.zug.chess.core.data.db.RatingState
import app.zug.chess.core.data.db.RatingStateDao
import app.zug.chess.core.data.db.ReviewItem
import app.zug.chess.core.data.db.ReviewItemDao
import app.zug.chess.core.data.games.GameRepository
import app.zug.chess.core.data.puzzles.PUZZLE_00008
import app.zug.chess.core.data.puzzles.PuzzleOutcome
import app.zug.chess.core.data.puzzles.PuzzleRepository
import app.zug.chess.core.data.puzzles.PuzzleRow
import app.zug.chess.core.data.puzzles.PuzzleSource
import app.zug.chess.core.data.ratings.RatingKind
import app.zug.chess.core.data.ratings.RatingRepository
import app.zug.chess.core.data.review.ReviewRepository
import app.zug.chess.core.data.settings.SettingsRepository
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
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

private class FakeSource(private val rows: List<PuzzleRow>, override val isAvailable: Boolean = true) : PuzzleSource {
    override suspend fun byId(id: String) = rows.firstOrNull { it.id == id }
    override suspend fun random(minRating: Int, maxRating: Int, theme: String?, exclude: Set<String>) =
        rows.filter { it.rating in minRating..maxRating && it.id !in exclude && (theme == null || theme in it.themes.split(' ')) }
            .minByOrNull { it.id }
    override suspend fun themeCounts() = emptyList<Pair<String, Int>>()
    override suspend fun count() = rows.size
}

private class FakeAttempts : PuzzleAttemptDao {
    val rows = ArrayList<PuzzleAttempt>()
    override suspend fun insert(attempt: PuzzleAttempt): Long { rows += attempt; return rows.size.toLong() }
    override fun observeRecent(limit: Int): Flow<List<PuzzleAttempt>> = emptyFlow()
    override suspend fun forPuzzle(puzzleId: String) = rows.filter { it.puzzleId == puzzleId }
    override suspend fun recentPuzzleIds(limit: Int) = rows.map { it.puzzleId }.reversed().distinct().take(limit)
    override fun observeSolvedSince(since: Long): Flow<Int> = emptyFlow()
    override suspend fun since(since: Long, limit: Int) = emptyList<PuzzleAttempt>()
    override fun observeCountSince(since: Long): Flow<Int> = emptyFlow()
}

private class FakeRatings : RatingStateDao {
    val states = MutableStateFlow<Map<String, RatingState>>(emptyMap())
    override suspend fun upsert(rating: RatingState) { states.value = states.value + (rating.kind to rating) }
    override suspend fun get(kind: String) = states.value[kind]
    override fun observe(kind: String): Flow<RatingState?> = states.map { it[kind] }
}

private class FakeReviewDao : ReviewItemDao {
    val items = MutableStateFlow<Map<String, ReviewItem>>(emptyMap())
    override suspend fun upsert(item: ReviewItem) { items.value = items.value + (item.id to item) }
    override suspend fun get(id: String) = items.value[id]
    override suspend fun due(now: Long, limit: Int) = items.value.values.filter { it.dueAt <= now }.sortedBy { it.dueAt }.take(limit)
    override suspend fun refIds(type: String) = items.value.values.filter { it.type == type }.map { it.refId }
    override fun observeDueCount(now: Long): Flow<Int> = items.map { m -> m.values.count { it.dueAt <= now } }
}

private class FakePersonalDao : PersonalPuzzleDao {
    val rows = MutableStateFlow<List<PersonalPuzzle>>(emptyList())
    override suspend fun insert(puzzle: PersonalPuzzle): Long {
        val id = rows.value.size + 1L
        rows.value = rows.value + puzzle.copy(id = id)
        return id
    }
    override suspend fun get(id: Long) = rows.value.firstOrNull { it.id == id }
    override fun observeAll(): Flow<List<PersonalPuzzle>> = rows
}

private class FakeGames : GameDao {
    val rows = ArrayList<Game>()
    override suspend fun insert(game: Game): Long { rows += game.copy(id = rows.size + 1L); return rows.size.toLong() }
    override suspend fun update(game: Game) = Unit
    override suspend fun get(id: Long) = rows.firstOrNull { it.id == id }
    override fun observeAll(): Flow<List<Game>> = MutableStateFlow(rows.toList())
    override suspend fun markAnalysed(id: Long) = Unit
    override suspend fun delete(id: Long) = Unit
}

private class MemoryStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        transform(state.value).also { state.value = it }
}

/** A Random that always draws [value]; 0.0 means "every probability check passes". */
private class FixedRandom(private val value: Double) : Random() {
    override fun nextBits(bitCount: Int) = 0
    override fun nextDouble() = value
}

@OptIn(ExperimentalCoroutinesApi::class)
class PuzzleViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var now = 1_000_000L
    private val attempts = FakeAttempts()
    private val ratingDao = FakeRatings()
    private val reviewDao = FakeReviewDao()
    private val personalDao = FakePersonalDao()
    private val gameDao = FakeGames()
    private lateinit var settings: SettingsRepository

    private fun mv(uci: String) = Move.fromUci(uci)!!

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        settings = SettingsRepository(MemoryStore())
        runBlocking { settings.setThinkFirst(false) }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun settle(ms: Long = 0) {
        dispatcher.scheduler.advanceTimeBy(ms)
        dispatcher.scheduler.runCurrent()
    }

    private fun vm(
        mode: String,
        rows: List<PuzzleRow> = listOf(PUZZLE_00008),
        theme: String? = null,
        random: Random = Random(1),
    ): PuzzleViewModel {
        val args = buildMap<String, Any?> {
            put(PuzzleArgs.MODE, mode)
            if (theme != null) put(PuzzleArgs.THEME, theme)
        }
        return PuzzleViewModel(
            PuzzleRepository(FakeSource(rows), attempts),
            RatingRepository(ratingDao),
            ReviewRepository(reviewDao, personalDao) { now },
            GameRepository(gameDao),
            settings,
            SavedStateHandle(args),
            { now },
            random,
        )
    }

    /** Starts the screen and waits for the setup move so the user can play. */
    private fun PuzzleViewModel.ready(): PuzzleViewModel {
        settle()
        assertEquals(PuzzlePhase.Setup, state.value.phase)
        assertNull(state.value.board.lastMove)
        settle(PuzzleViewModel.SETUP_DELAY_MS)
        return this
    }

    private fun PuzzleViewModel.play(uci: String) {
        onMove(mv(uci))
        settle(PuzzleViewModel.FLASH_MS)
    }

    /** A legal move that is not [not]. */
    private fun PuzzleViewModel.otherMove(not: String): Move =
        (0..63).flatMap { legalMoves(Square(it)) }.first { it.uci != not }

    @Test
    fun setupMoveThenCorrectMovesAndRepliesRecordAttemptAndRating() {
        val vm = vm("rated").ready()
        assertEquals(PuzzlePhase.Solving, vm.state.value.phase)
        assertEquals("f2g3", vm.state.value.board.lastMove!!.uci)
        assertEquals(app.zug.chess.core.chess.Side.White, vm.state.value.orientation)

        vm.onMove(mv("e6e7"))
        assertEquals(PuzzlePhase.Replying, vm.state.value.phase)
        assertEquals(PuzzleNotice.Correct, vm.state.value.notice)
        assertEquals("e6e7", vm.state.value.board.lastMove!!.uci)
        settle(PuzzleViewModel.FLASH_MS)
        assertEquals("b2b1", vm.state.value.board.lastMove!!.uci) // auto reply
        assertEquals(PuzzlePhase.Solving, vm.state.value.phase)
        assertTrue(attempts.rows.isEmpty())

        vm.play("b3c1")
        vm.play("h6c1")

        val ui = vm.state.value
        assertEquals(PuzzlePhase.Finished, ui.phase)
        assertEquals(PuzzleOutcome.SolvedClean, ui.result!!.outcome)
        assertTrue(ui.result!!.delta!! > 0)
        assertEquals("Hanging piece", ui.themes.first())
        val attempt = attempts.rows.single()
        assertEquals("00008", attempt.puzzleId)
        assertTrue(attempt.solved)
        assertTrue(ratingDao.states.value.getValue(RatingKind.PUZZLE).rating > RatingRepository.START_RATING)
        assertTrue(reviewDao.items.value.isEmpty())
    }

    @Test
    fun themesStayHiddenUntilTheAttemptIsDone() {
        val vm = vm("rated").ready()
        assertTrue(vm.state.value.themes.isEmpty())
    }

    @Test
    fun wrongMoveShakesKeepsBoardAndAllowsRetry() {
        val vm = vm("rated").ready()
        val before = vm.state.value.board
        vm.onMove(vm.otherMove("e6e7"))
        val ui = vm.state.value
        assertEquals(1, ui.shakeCount)
        assertEquals(PuzzleNotice.TryAgain, ui.notice)
        assertEquals(PuzzlePhase.Solving, ui.phase)
        assertEquals(before, ui.board)
        vm.play("e6e7")
        assertEquals("b2b1", vm.state.value.board.lastMove!!.uci)
    }

    @Test
    fun threeMistakesFailThePuzzleQueueItForReviewAndPlayTheSolution() {
        val vm = vm("rated").ready()
        repeat(3) { vm.onMove(vm.otherMove("e6e7")) }
        settle()
        val ui = vm.state.value
        assertEquals(PuzzlePhase.Finished, ui.phase)
        assertEquals(PuzzleOutcome.Failed, ui.result!!.outcome)
        assertTrue(ui.result!!.delta!! < 0)
        assertFalse(attempts.rows.single().solved)
        assertNotNull(reviewDao.items.value["puzzle:00008"])
        settle(PuzzleViewModel.PLAYBACK_MS * 6)
        assertEquals("h6c1", vm.state.value.board.lastMove!!.uci)
    }

    @Test
    fun hintsEscalateAndMarkTheSolveAsHelped() {
        val vm = vm("rated").ready()
        vm.hint()
        assertEquals(Square.fromName("e6"), vm.state.value.hintSquare)
        assertNull(vm.state.value.hintArrow)
        vm.hint()
        assertEquals(mv("e6e7"), vm.state.value.hintArrow)
        vm.play("e6e7")
        assertNull(vm.state.value.hintSquare)
        vm.play("b3c1")
        vm.play("h6c1")
        assertEquals(PuzzleOutcome.SolvedWithHelp, vm.state.value.result!!.outcome)
        assertFalse(attempts.rows.single().solved)
    }

    @Test
    fun solutionButtonFailsAndSkipCountsAsFailedOnlyAfterAMove() {
        val a = vm("rated").ready()
        a.showSolution()
        settle()
        assertEquals(PuzzleOutcome.Failed, a.state.value.result!!.outcome)

        // Skip with no move made: nothing recorded.
        val rows = listOf(PUZZLE_00008, PUZZLE_00008.copy(id = "zz2"))
        val b = vm("rated", rows).ready()
        val recordedBefore = attempts.rows.size
        b.skip()
        settle()
        assertEquals(recordedBefore, attempts.rows.size)
        assertEquals(PuzzlePhase.Setup, b.state.value.phase)
    }

    @Test
    fun skipAfterAMoveCountsAsFailed() {
        val vm = vm("rated", listOf(PUZZLE_00008, PUZZLE_00008.copy(id = "zz2"))).ready()
        vm.play("e6e7")
        vm.skip()
        settle()
        assertFalse(attempts.rows.single().solved)
        assertNotNull(reviewDao.items.value["puzzle:00008"])
        assertEquals(PuzzlePhase.Setup, vm.state.value.phase)
    }

    @Test
    fun thinkFirstPromptAppearsAndDoesNotAffectTheRating() {
        runBlocking { settings.setThinkFirst(true) }
        val vm = vm("rated", random = FixedRandom(0.0)).ready()
        val quiz = vm.state.value.quiz
        assertNotNull(quiz)
        assertEquals(PuzzlePhase.Quiz, vm.state.value.phase)
        assertEquals(3, quiz!!.question.options.size)
        assertEquals(PuzzlePhase.Quiz, vm.state.value.phase)
        vm.onMove(mv("e6e7")) // ignored while the sheet is up
        assertEquals("f2g3", vm.state.value.board.lastMove!!.uci)

        vm.answerQuiz(quiz.question.correctIndex)
        settle()
        assertEquals(PuzzlePhase.Solving, vm.state.value.phase)
        assertEquals(PuzzleNotice.GoodEye, vm.state.value.notice)
        assertNull(vm.state.value.quiz)
        assertTrue(ratingDao.states.value.isEmpty())
    }

    @Test
    fun wrongThinkFirstAnswerShowsTheCorrectOneBrieflyThenContinues() {
        runBlocking { settings.setThinkFirst(true) }
        val vm = vm("rated", random = FixedRandom(0.0)).ready()
        val q = vm.state.value.quiz!!.question
        vm.answerQuiz((q.correctIndex + 1) % 3)
        settle()
        assertEquals(PuzzlePhase.Quiz, vm.state.value.phase)
        assertEquals((q.correctIndex + 1) % 3, vm.state.value.quiz!!.selected)
        settle(PuzzleViewModel.WRONG_ANSWER_MS)
        assertEquals(PuzzlePhase.Solving, vm.state.value.phase)
    }

    @Test
    fun noThinkFirstInSprint() {
        runBlocking { settings.setThinkFirst(true) }
        val vm = vm("sprint", sprintRows(), random = FixedRandom(0.0)).ready()
        assertNull(vm.state.value.quiz)
        assertEquals(PuzzlePhase.Solving, vm.state.value.phase)
    }

    @Test
    fun reviewModeGradesTheItemInsteadOfChangingTheRatingAndShowsTheSourceGame() {
        gameDao.rows += Game(id = 1, pgn = "", result = "0-1", botLevel = 3, color = "white", timeControl = "None", playedAt = 0)
        runBlocking {
            personalDao.insert(PersonalPuzzle(gameId = 1, ply = 5, fen = "6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1", solutionUci = "a1a8"))
        }
        val vm = vm("review", rows = emptyList())
        settle()
        val ui = vm.state.value
        assertEquals(PuzzlePhase.Solving, ui.phase) // no setup move for a personal puzzle
        assertTrue(ui.isPersonal)
        assertEquals(3, ui.fromGameBotLevel)
        assertEquals(1, ui.reviewPosition)
        assertEquals(1, ui.reviewTotal)

        vm.play("a1a8")
        val done = vm.state.value
        assertEquals(PuzzlePhase.Finished, done.phase)
        assertNull(done.result!!.delta)
        assertTrue(ratingDao.states.value.isEmpty())
        val item = reviewDao.items.value.getValue("personal:1")
        assertTrue(item.dueAt > now)
        assertEquals(1, attempts.rows.size)

        vm.next()
        settle()
        assertEquals(PuzzlePhase.ReviewDone, vm.state.value.phase)
    }

    @Test
    fun reviewWithNothingDueIsEmpty() {
        val vm = vm("review")
        settle()
        assertEquals(PuzzlePhase.Empty, vm.state.value.phase)
    }

    @Test
    fun unavailablePackShowsTheEmptyState() {
        val vm = PuzzleViewModel(
            PuzzleRepository(FakeSource(emptyList(), isAvailable = false), attempts),
            RatingRepository(ratingDao),
            ReviewRepository(reviewDao, personalDao) { now },
            GameRepository(gameDao),
            settings,
            SavedStateHandle(mapOf(PuzzleArgs.MODE to "rated")),
            { now },
            Random(1),
        )
        settle()
        assertEquals(PuzzlePhase.Unavailable, vm.state.value.phase)
    }

    @Test
    fun themeModeOnlyServesThatTheme() {
        val rows = listOf(PUZZLE_00008.copy(id = "a", themes = "fork"), PUZZLE_00008.copy(id = "b", themes = "pin"))
        val vm = vm("theme", rows, theme = "pin").ready()
        vm.showSolution()
        settle()
        assertEquals("b", attempts.rows.single().puzzleId)
    }

    // --- sprint ----------------------------------------------------------------------------------

    private fun sprintRows() = (1..6).map { PUZZLE_00008.copy(id = "s$it", rating = 600 + it * 10) }

    @Test
    fun sprintOneMistakeFailsAndNextPuzzleComesWithoutRatingChange() {
        val vm = vm("sprint", sprintRows()).ready()
        vm.onMove(vm.otherMove("e6e7"))
        settle()
        assertEquals(1, vm.state.value.sprint!!.fails)
        settle(PuzzleViewModel.SPRINT_FAIL_PAUSE_MS)
        assertEquals(PuzzlePhase.Setup, vm.state.value.phase) // next puzzle already loading
        assertTrue(ratingDao.states.value.isEmpty())
        assertTrue(reviewDao.items.value.isEmpty())
        assertEquals("s1", attempts.rows.single().puzzleId)
    }

    @Test
    fun sprintEndsAfterThreeFailsAndOnlyBeatsTheBestWithSolves() {
        val vm = vm("sprint", sprintRows()).ready()
        repeat(3) {
            vm.onMove(vm.otherMove("e6e7"))
            settle(PuzzleViewModel.SPRINT_FAIL_PAUSE_MS)
            if (it < 2) settle(PuzzleViewModel.SETUP_DELAY_MS)
        }
        settle()
        val ui = vm.state.value
        assertEquals(PuzzlePhase.SprintOver, ui.phase)
        assertEquals(3, ui.sprint!!.fails)
        assertFalse(ui.sprint!!.newBest)
    }

    @Test
    fun sprintSolveRaisesTheTargetAndTheTimerEndsTheRunWithAPersonalBest() {
        val vm = vm("sprint", sprintRows()).ready()
        vm.play("e6e7")
        vm.play("b3c1")
        vm.play("h6c1")
        settle()
        assertEquals(1, vm.state.value.sprint!!.solved)
        assertEquals(PuzzlePhase.Setup, vm.state.value.phase)

        now += 181_000
        settle(300)
        val ui = vm.state.value
        assertEquals(PuzzlePhase.SprintOver, ui.phase)
        assertEquals(1, ui.sprint!!.solved)
        assertEquals(610, ui.sprint!!.highestSolved)
        assertTrue(ui.sprint!!.newBest)
        assertEquals(1, runBlocking { settings.sprintBest.first() })
        assertTrue(ratingDao.states.value.isEmpty())
    }

    @Test
    fun boardStaysInteractiveAfterSetupWrongMovesAndReplies() {
        val vm = vm("rated").ready()
        assertTrue(vm.state.value.boardInteractive)
        repeat(2) {
            vm.onMove(vm.otherMove("e6e7"))
            assertTrue("wrong move must not disable input", vm.state.value.boardInteractive)
        }
        vm.play("e6e7")
        assertTrue(vm.state.value.boardInteractive)
        assertEquals(setOf(mv("b3c1").to), vm.legalMoves(mv("b3c1").from).map { it.to }.filter { it == mv("b3c1").to }.toSet())
    }

    @Test
    fun promotionSolutionIsAcceptedWhenThePlayerPicksThatPiece() {
        val row = PUZZLE_00008.copy(
            id = "promo",
            fen = "7k/p3P1pp/8/8/8/8/8/R5K1 b - - 0 1",
            moves = "a7a6 e7e8q",
            themes = "mate mateIn1 promotion oneMove",
        )
        val vm = vm("rated", rows = listOf(row)).ready()
        assertTrue(vm.legalMoves(mv("e7e8q").from).any { it.promotion != null })
        vm.onMove(mv("e7e8n")) // wrong piece: not mate
        assertEquals(PuzzlePhase.Solving, vm.state.value.phase)
        assertTrue(vm.state.value.boardInteractive)
        vm.play("e7e8r") // any mating promotion is fine in a mate puzzle
        assertEquals(PuzzlePhase.Finished, vm.state.value.phase)
    }
}
