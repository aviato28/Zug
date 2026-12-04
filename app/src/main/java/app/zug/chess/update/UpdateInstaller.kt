package app.zug.chess.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface InstallStatus {
    data object Idle : InstallStatus
    data object Installing : InstallStatus
    data class Failed(val message: String?) : InstallStatus
}

/** Process-wide install status, written by [UpdateInstaller] and [InstallResultReceiver]. */
internal object InstallStatusBus {
    val status = MutableStateFlow<InstallStatus>(InstallStatus.Idle)
}

@Singleton
class UpdateInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val status: StateFlow<InstallStatus> = InstallStatusBus.status.asStateFlow()

    fun canRequestInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Intent to the "Install unknown apps" screen for this app. */
    fun unknownSourcesIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Writes [apk] into a PackageInstaller session and commits it; the result arrives at [InstallResultReceiver]. */
    suspend fun install(apk: File) = withContext(Dispatchers.IO) {
        InstallStatusBus.status.value = InstallStatus.Installing
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            .apply { setSize(apk.length()) }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite("zug.apk", 0, apk.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val intent = Intent(context, InstallResultReceiver::class.java)
                    .setAction(InstallResultReceiver.ACTION)
                // Must be mutable: the system adds the status extras.
                val pending = PendingIntent.getBroadcast(
                    context, sessionId, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                session.commit(pending.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(sessionId) }
            InstallStatusBus.status.value = InstallStatus.Failed(e.message)
        }
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val code = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity)
            }
            PackageInstaller.STATUS_SUCCESS -> InstallStatusBus.status.value = InstallStatus.Idle
            else -> InstallStatusBus.status.value = InstallStatus.Failed(
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed ($code)",
            )
        }
    }

    companion object {
        const val ACTION = "app.zug.chess.update.INSTALL_RESULT"
    }
}
