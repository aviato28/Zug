package app.zug.chess.core.data.puzzles

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Read access to the prepackaged puzzle database. Kept as an interface so [PuzzleRepository] is unit-testable. */
interface PuzzleSource {
    /** False when no puzzles.db was packaged (local dev) or it could not be opened. */
    val isAvailable: Boolean

    suspend fun byId(id: String): PuzzleRow?

    /** A random puzzle with rating in [minRating]..[maxRating] (inclusive), optionally with [theme], not in [exclude]. */
    suspend fun random(minRating: Int, maxRating: Int, theme: String?, exclude: Set<String>): PuzzleRow?

    /** Theme key to number of puzzles, most common first. */
    suspend fun themeCounts(): List<Pair<String, Int>>

    suspend fun count(): Int
}

/**
 * Reads `assets/puzzles.db` with plain [SQLiteDatabase] (read-only), after copying it once to filesDir.
 *
 * Why not Room `createFromAsset`: the database is produced by `tools/build_puzzles.py`, not by Room, and
 * Room validates the schema against entity declarations (every index name, no table without a primary key such
 * as `puzzle_theme`), which is brittle for a generated file; it also throws when the asset is absent, whereas
 * here a missing asset just means "unavailable". The copy is redone whenever the app is installed or updated
 * (stamped with the package's lastUpdateTime), so a new asset always replaces the old one.
 */
class AssetPuzzleSource(private val context: Context) : PuzzleSource {
    private val lock = Mutex()
    private var db: SQLiteDatabase? = null
    private var opened = false

    private val assetPresent: Boolean by lazy {
        runCatching { context.assets.list("")?.contains(ASSET_NAME) == true }.getOrDefault(false)
    }

    override val isAvailable: Boolean get() = db != null || assetPresent || installedFile().exists()

    private fun installedFile() = File(context.filesDir, ASSET_NAME)

    private suspend fun database(): SQLiteDatabase? = lock.withLock {
        if (!opened) {
            opened = true
            db = withContext(Dispatchers.IO) { openOrInstall() }
        }
        db
    }

    private fun openOrInstall(): SQLiteDatabase? = try {
        val target = installedFile()
        val stamp = File(context.filesDir, "$ASSET_NAME.stamp")
        val current = installStamp()
        if (assetPresent && (!target.exists() || !stamp.exists() || stamp.readText() != current)) {
            val tmp = File(context.filesDir, "$ASSET_NAME.tmp")
            context.assets.open(ASSET_NAME).use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 16) } }
            check(tmp.renameTo(target) || (target.delete() && tmp.renameTo(target))) { "could not install puzzles.db" }
            stamp.writeText(current)
        }
        if (target.exists()) {
            SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY).also { d ->
                d.rawQuery("SELECT 1 FROM puzzle LIMIT 1", null).use { }
            }
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }

    @Suppress("DEPRECATION")
    private fun installStamp(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()
    }.getOrDefault("0")

    override suspend fun byId(id: String): PuzzleRow? = withContext(Dispatchers.IO) {
        database()?.rawQuery("$SELECT FROM puzzle WHERE id = ?", arrayOf(id))?.use { it.firstRow() }
    }

    override suspend fun random(minRating: Int, maxRating: Int, theme: String?, exclude: Set<String>): PuzzleRow? =
        withContext(Dispatchers.IO) {
            val d = database() ?: return@withContext null
            val args = ArrayList<String>()
            val sql = StringBuilder("$SELECT FROM puzzle WHERE rating BETWEEN ? AND ?")
            args += minRating.toString()
            args += maxRating.toString()
            if (theme != null) {
                sql.append(" AND id IN (SELECT puzzle_id FROM puzzle_theme WHERE theme = ?)")
                args += theme
            }
            val ex = exclude.take(MAX_EXCLUDES)
            if (ex.isNotEmpty()) {
                sql.append(" AND id NOT IN (").append(ex.joinToString(",") { "?" }).append(")")
                args += ex
            }
            sql.append(" ORDER BY RANDOM() LIMIT 1")
            d.rawQuery(sql.toString(), args.toTypedArray()).use { it.firstRow() }
        }

    override suspend fun themeCounts(): List<Pair<String, Int>> = withContext(Dispatchers.IO) {
        val d = database() ?: return@withContext emptyList()
        d.rawQuery("SELECT theme, COUNT(*) FROM puzzle_theme GROUP BY theme ORDER BY COUNT(*) DESC, theme", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0) to c.getInt(1)) }
        }
    }

    override suspend fun count(): Int = withContext(Dispatchers.IO) {
        database()?.rawQuery("SELECT COUNT(*) FROM puzzle", null)?.use { if (it.moveToFirst()) it.getInt(0) else 0 } ?: 0
    }

    private fun android.database.Cursor.firstRow(): PuzzleRow? =
        if (moveToFirst()) {
            PuzzleRow(
                id = getString(0), fen = getString(1), moves = getString(2), rating = getInt(3), rd = getInt(4),
                popularity = getInt(5), plays = getInt(6), themes = getString(7), opening = getString(8) ?: "",
            )
        } else {
            null
        }

    companion object {
        const val ASSET_NAME = "puzzles.db"
        private const val SELECT = "SELECT id, fen, moves, rating, rd, popularity, plays, themes, opening"

        /** SQLite allows 999 bound variables; two are used for the rating range and one for the theme. */
        private const val MAX_EXCLUDES = 900
    }
}

@Module
@InstallIn(SingletonComponent::class)
object PuzzleModule {
    @Provides
    @Singleton
    fun puzzleSource(@ApplicationContext context: Context): PuzzleSource = AssetPuzzleSource(context)
}
