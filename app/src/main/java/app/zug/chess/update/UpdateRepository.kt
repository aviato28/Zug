package app.zug.chess.update

import javax.inject.Named
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import app.zug.chess.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

sealed interface CheckResult {
    data class Available(val info: UpdateInfo) : CheckResult
    data object UpToDate : CheckResult

    /** Automatic check skipped because the last one was less than 6 h ago. */
    data object Throttled : CheckResult
    data object Failed : CheckResult
}

@Singleton
class UpdateRepository @Inject constructor(
    private val client: OkHttpClient,
    @Named("update") private val store: DataStore<Preferences>,
) {
    private val lastCheckKey = longPreferencesKey("update_last_check_ms")

    /** [manual] checks ignore the 6 h throttle. */
    suspend fun check(
        manual: Boolean,
        currentVersion: String = BuildConfig.VERSION_NAME,
        now: Long = System.currentTimeMillis(),
    ): CheckResult {
        if (!manual) {
            val last = store.data.first()[lastCheckKey]
            if (!shouldAutoCheck(last, now)) return CheckResult.Throttled
        }
        val body = fetchLatest() ?: return CheckResult.Failed
        store.edit { it[lastCheckKey] = now }
        val info = ReleaseParser.parse(body) ?: return CheckResult.UpToDate
        val current = SemVer.parseOrNull(currentVersion) ?: return CheckResult.UpToDate
        return if (SemVer.isNewer(info.version, current)) CheckResult.Available(info) else CheckResult.UpToDate
    }

    private suspend fun fetchLatest(): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(LATEST_URL)
            .header("Accept", "application/vnd.github+json")
            .build()
        runCatching {
            client.newCall(request).execute().use { if (it.isSuccessful) it.body.string() else null }
        }.getOrNull()
    }

    companion object {
        const val LATEST_URL = "https://api.github.com/repos/aviato28/Zug/releases/latest"
        const val THROTTLE_MS = 6L * 60 * 60 * 1000

        fun shouldAutoCheck(lastCheckMs: Long?, nowMs: Long): Boolean =
            lastCheckMs == null || nowMs - lastCheckMs >= THROTTLE_MS || nowMs < lastCheckMs
    }
}
