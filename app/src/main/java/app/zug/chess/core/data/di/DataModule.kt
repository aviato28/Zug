package app.zug.chess.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import app.zug.chess.core.data.db.DailyLogDao
import app.zug.chess.core.data.db.GameDao
import app.zug.chess.core.data.db.LessonProgressDao
import app.zug.chess.core.data.db.MoveAnalysisDao
import app.zug.chess.core.data.db.PersonalPuzzleDao
import app.zug.chess.core.data.db.PuzzleAttemptDao
import app.zug.chess.core.data.db.RatingStateDao
import app.zug.chess.core.data.db.ReviewItemDao
import app.zug.chess.core.data.db.ZugDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): ZugDatabase =
        Room.databaseBuilder(context, ZugDatabase::class.java, ZugDatabase.NAME).build()

    @Provides
    @Singleton
    fun settingsDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides fun lessonProgressDao(db: ZugDatabase): LessonProgressDao = db.lessonProgressDao()
    @Provides fun puzzleAttemptDao(db: ZugDatabase): PuzzleAttemptDao = db.puzzleAttemptDao()
    @Provides fun reviewItemDao(db: ZugDatabase): ReviewItemDao = db.reviewItemDao()
    @Provides fun gameDao(db: ZugDatabase): GameDao = db.gameDao()
    @Provides fun moveAnalysisDao(db: ZugDatabase): MoveAnalysisDao = db.moveAnalysisDao()
    @Provides fun personalPuzzleDao(db: ZugDatabase): PersonalPuzzleDao = db.personalPuzzleDao()
    @Provides fun ratingStateDao(db: ZugDatabase): RatingStateDao = db.ratingStateDao()
    @Provides fun dailyLogDao(db: ZugDatabase): DailyLogDao = db.dailyLogDao()
}
