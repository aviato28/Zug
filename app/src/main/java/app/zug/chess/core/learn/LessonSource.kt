package app.zug.chess.core.learn

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.FileNotFoundException

/** Where lesson JSON comes from. [read] takes a path relative to the lessons root and returns null if missing. */
interface LessonSource {
    fun read(path: String): String?
}

class AssetLessonSource(private val context: Context, private val root: String = "lessons") : LessonSource {
    override fun read(path: String): String? = try {
        context.assets.open("$root/$path").bufferedReader().use { it.readText() }
    } catch (_: FileNotFoundException) {
        null
    }
}

/** Reads lessons from a directory (used by unit tests). */
class FileLessonSource(private val root: File) : LessonSource {
    override fun read(path: String): String? = File(root, path).takeIf { it.isFile }?.readText()
}

@Module
@InstallIn(SingletonComponent::class)
object LearnModule {
    @Provides
    fun lessonSource(@ApplicationContext context: Context): LessonSource = AssetLessonSource(context)
}
