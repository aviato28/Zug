package app.zug.chess.update

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

sealed interface DownloadState {
    /** [fraction] is 0..1, or -1 when the total size is unknown. */
    data class Progress(val bytes: Long, val total: Long) : DownloadState {
        val fraction: Float get() = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else -1f
    }

    data class Done(val file: File) : DownloadState
}

@Singleton
class UpdateDownloader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
) {
    /** Streams the APK into `cacheDir/updates/`. Cancelling the collector aborts the download. */
    fun download(info: UpdateInfo): Flow<DownloadState> = flow {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, info.apkFileName)
        val part = File(dir, info.apkFileName + ".part")
        emit(DownloadState.Progress(0, info.apkSize))
        client.newCall(Request.Builder().url(info.apkUrl).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val total = response.body.contentLength().takeIf { it > 0 } ?: info.apkSize
            var done = 0L
            var lastEmitted = 0f
            response.body.byteStream().use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val state = DownloadState.Progress(done, total)
                        if (state.fraction - lastEmitted >= 0.01f) {
                            lastEmitted = state.fraction
                            emit(state)
                        }
                    }
                }
            }
        }
        if (!part.renameTo(target)) throw IOException("Could not finalise download")
        emit(DownloadState.Done(target))
    }.flowOn(Dispatchers.IO)
}
