package app.zug.chess.core.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Progress through one lesson. [state] is one of the [LessonState] names. */
@Entity(tableName = "lesson_progress")
data class LessonProgress(
    @PrimaryKey val lessonId: String,
    val state: String,
    val completedAt: Long? = null,
)

enum class LessonState { Locked, Available, InProgress, Completed }

@Entity(tableName = "puzzle_attempt", indices = [Index("puzzleId"), Index("at")])
data class PuzzleAttempt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val puzzleId: String,
    val solved: Boolean,
    val timeMs: Long,
    /** Epoch millis of the attempt. */
    val at: Long,
)

/** Spaced-repetition card. [type] says what [refId] points at (lesson, puzzle, personal puzzle, ...). */
@Entity(tableName = "review_item", indices = [Index("dueAt")])
data class ReviewItem(
    @PrimaryKey val id: String,
    val type: String,
    val refId: String,
    val ease: Double = 2.5,
    val intervalDays: Int = 0,
    val dueAt: Long,
    val lapses: Int = 0,
)

@Entity(tableName = "game")
data class Game(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pgn: String,
    /** PGN result token: 1-0, 0-1, 1/2-1/2 or *. */
    val result: String,
    val botLevel: Int,
    /** Side the user played: "white" or "black". */
    val color: String,
    val timeControl: String,
    val playedAt: Long,
    val analysed: Boolean = false,
)

@Entity(
    tableName = "move_analysis",
    primaryKeys = ["gameId", "ply"],
    foreignKeys = [ForeignKey(Game::class, parentColumns = ["id"], childColumns = ["gameId"], onDelete = ForeignKey.CASCADE)],
)
data class MoveAnalysis(
    val gameId: Long,
    val ply: Int,
    /** Engine evaluation in centipawns from White's point of view; null when it is a forced mate. */
    val evalCp: Int?,
    val bestMoveUci: String,
    /** best, good, inaccuracy, mistake or blunder. */
    val classification: String,
)

@Entity(
    tableName = "personal_puzzle",
    foreignKeys = [ForeignKey(Game::class, parentColumns = ["id"], childColumns = ["gameId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("gameId")],
)
data class PersonalPuzzle(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: Long,
    val ply: Int,
    val fen: String,
    val solutionUci: String,
)

/** Glicko-style rating for one [kind] (puzzles, play, ...). */
@Entity(tableName = "rating_state")
data class RatingState(
    @PrimaryKey val kind: String,
    val rating: Double,
    val rd: Double,
    val vol: Double,
)

/** Practice done on one day; [date] is ISO local date, e.g. 2026-12-04. */
@Entity(tableName = "daily_log")
data class DailyLog(
    @PrimaryKey val date: String,
    val minutes: Int = 0,
    val blocksDone: Int = 0,
)
