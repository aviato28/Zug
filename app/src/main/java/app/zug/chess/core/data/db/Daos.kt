package app.zug.chess.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface LessonProgressDao {
    @Upsert
    suspend fun upsert(progress: LessonProgress)

    @Query("SELECT * FROM lesson_progress WHERE lessonId = :lessonId")
    suspend fun get(lessonId: String): LessonProgress?

    @Query("SELECT * FROM lesson_progress")
    fun observeAll(): Flow<List<LessonProgress>>
}

@Dao
interface PuzzleAttemptDao {
    @Insert
    suspend fun insert(attempt: PuzzleAttempt): Long

    @Query("SELECT * FROM puzzle_attempt ORDER BY at DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<PuzzleAttempt>>

    @Query("SELECT * FROM puzzle_attempt WHERE puzzleId = :puzzleId ORDER BY at DESC")
    suspend fun forPuzzle(puzzleId: String): List<PuzzleAttempt>

    /** Ids of the most recently attempted puzzles (each once), newest first. */
    @Query("SELECT puzzleId FROM puzzle_attempt GROUP BY puzzleId ORDER BY MAX(at) DESC LIMIT :limit")
    suspend fun recentPuzzleIds(limit: Int): List<String>

    @Query("SELECT * FROM puzzle_attempt WHERE at >= :since ORDER BY at DESC LIMIT :limit")
    suspend fun since(since: Long, limit: Int): List<PuzzleAttempt>

    @Query("SELECT COUNT(*) FROM puzzle_attempt WHERE at >= :since")
    fun observeCountSince(since: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM puzzle_attempt WHERE solved = 1 AND at >= :since")
    fun observeSolvedSince(since: Long): Flow<Int>
}

@Dao
interface ReviewItemDao {
    @Upsert
    suspend fun upsert(item: ReviewItem)

    @Query("SELECT * FROM review_item WHERE id = :id")
    suspend fun get(id: String): ReviewItem?

    @Query("SELECT * FROM review_item WHERE dueAt <= :now ORDER BY dueAt ASC LIMIT :limit")
    suspend fun due(now: Long, limit: Int): List<ReviewItem>

    @Query("SELECT refId FROM review_item WHERE type = :type")
    suspend fun refIds(type: String): List<String>

    @Query("SELECT COUNT(*) FROM review_item WHERE dueAt <= :now")
    fun observeDueCount(now: Long): Flow<Int>
}

@Dao
interface GameDao {
    @Insert
    suspend fun insert(game: Game): Long

    @Update
    suspend fun update(game: Game)

    @Query("SELECT * FROM game WHERE id = :id")
    suspend fun get(id: Long): Game?

    @Query("SELECT * FROM game ORDER BY playedAt DESC")
    fun observeAll(): Flow<List<Game>>

    @Query("UPDATE game SET analysed = 1 WHERE id = :id")
    suspend fun markAnalysed(id: Long)

    @Query("DELETE FROM game WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface MoveAnalysisDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(moves: List<MoveAnalysis>)

    @Query("SELECT * FROM move_analysis WHERE gameId = :gameId ORDER BY ply ASC")
    suspend fun forGame(gameId: Long): List<MoveAnalysis>

    @Query("SELECT * FROM move_analysis WHERE gameId = :gameId ORDER BY ply ASC")
    fun observeForGame(gameId: Long): Flow<List<MoveAnalysis>>
}

@Dao
interface PersonalPuzzleDao {
    @Insert
    suspend fun insert(puzzle: PersonalPuzzle): Long

    @Query("SELECT * FROM personal_puzzle WHERE id = :id")
    suspend fun get(id: Long): PersonalPuzzle?

    @Query("SELECT * FROM personal_puzzle ORDER BY id DESC")
    fun observeAll(): Flow<List<PersonalPuzzle>>
}

@Dao
interface RatingStateDao {
    @Upsert
    suspend fun upsert(rating: RatingState)

    @Query("SELECT * FROM rating_state WHERE kind = :kind")
    suspend fun get(kind: String): RatingState?

    @Query("SELECT * FROM rating_state WHERE kind = :kind")
    fun observe(kind: String): Flow<RatingState?>
}

@Dao
interface DailyLogDao {
    @Upsert
    suspend fun upsert(log: DailyLog)

    @Query("SELECT * FROM daily_log WHERE date = :date")
    suspend fun get(date: String): DailyLog?

    /** The most recent [limit] days that have a row, newest first. */
    @Query("SELECT * FROM daily_log ORDER BY date DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<DailyLog>>

    /** ISO dates sort lexicographically, so a string range works. */
    @Query("SELECT * FROM daily_log WHERE date BETWEEN :from AND :to ORDER BY date ASC")
    fun observeRange(from: String, to: String): Flow<List<DailyLog>>
}
