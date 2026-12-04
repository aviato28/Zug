package app.zug.chess.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        LessonProgress::class,
        PuzzleAttempt::class,
        ReviewItem::class,
        Game::class,
        MoveAnalysis::class,
        PersonalPuzzle::class,
        RatingState::class,
        DailyLog::class,
    ],
    version = 1,
    // Schemas are written to app/schemas (room.schemaLocation is set via KSP in app/build.gradle.kts).
    exportSchema = true,
)
abstract class ZugDatabase : RoomDatabase() {
    abstract fun lessonProgressDao(): LessonProgressDao
    abstract fun puzzleAttemptDao(): PuzzleAttemptDao
    abstract fun reviewItemDao(): ReviewItemDao
    abstract fun gameDao(): GameDao
    abstract fun moveAnalysisDao(): MoveAnalysisDao
    abstract fun personalPuzzleDao(): PersonalPuzzleDao
    abstract fun ratingStateDao(): RatingStateDao
    abstract fun dailyLogDao(): DailyLogDao

    companion object {
        const val NAME = "zug.db"
    }
}
