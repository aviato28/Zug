package app.zug.chess.update

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

enum class CheckState { Idle, Checking, UpToDate, Available, Failed }

data class UpdateUiState(
    val check: CheckState = CheckState.Idle,
    val update: UpdateInfo? = null,
    /** 0..1 while downloading, -1 when the size is unknown. Null when not downloading. */
    val downloadProgress: Float? = null,
    val downloadedFile: File? = null,
    val downloadFailed: Boolean = false,
    val sheetVisible: Boolean = false,
    /** True while waiting for the user to grant "Install unknown apps". */
    val awaitingInstallPermission: Boolean = false,
    val installing: Boolean = false,
    val installError: String? = null,
) {
    val canInstall: Boolean get() = downloadedFile != null && !installing
}

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val repository: UpdateRepository,
    private val downloader: UpdateDownloader,
    private val installer: UpdateInstaller,
) : ViewModel() {

    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var downloadJob: Job? = null

    /** Counter bumped whenever the UI should open the "Install unknown apps" settings screen. */
    private val _permissionRequests = MutableStateFlow(0)
    val permissionRequests: StateFlow<Int> = _permissionRequests.asStateFlow()

    init {
        check(manual = false)
        viewModelScope.launch {
            installer.status.collect { s ->
                _state.update {
                    when (s) {
                        InstallStatus.Installing -> it.copy(installing = true, installError = null)
                        InstallStatus.Idle -> it.copy(installing = false)
                        is InstallStatus.Failed ->
                            it.copy(installing = false, installError = s.message ?: "Install failed")
                    }
                }
            }
        }
    }

    fun unknownSourcesIntent(): Intent = installer.unknownSourcesIntent()

    fun checkManually() = check(manual = true)

    private fun check(manual: Boolean) {
        if (_state.value.check == CheckState.Checking) return
        viewModelScope.launch {
            val previous = _state.value.check
            _state.update { it.copy(check = CheckState.Checking) }
            when (val result = repository.check(manual)) {
                is CheckResult.Available -> {
                    _state.update {
                        it.copy(check = CheckState.Available, update = result.info, sheetVisible = true)
                    }
                    if (_state.value.downloadedFile == null) startDownload(result.info)
                }
                CheckResult.UpToDate -> _state.update { it.copy(check = CheckState.UpToDate) }
                // Throttled or failed (automatic): fall back to what we knew before.
                CheckResult.Throttled -> _state.update { it.copy(check = previous) }
                CheckResult.Failed -> _state.update {
                    it.copy(check = if (manual) CheckState.Failed else previous)
                }
            }
        }
    }

    private fun startDownload(info: UpdateInfo) {
        downloadJob?.cancel()
        _state.update { it.copy(downloadProgress = 0f, downloadedFile = null, downloadFailed = false) }
        downloadJob = viewModelScope.launch {
            downloader.download(info)
                .catch { _state.update { s -> s.copy(downloadProgress = null, downloadFailed = true) } }
                .collect { d ->
                    when (d) {
                        is DownloadState.Progress -> _state.update { it.copy(downloadProgress = d.fraction) }
                        is DownloadState.Done -> _state.update {
                            it.copy(downloadProgress = null, downloadedFile = d.file)
                        }
                    }
                }
        }
    }

    fun retryDownload() {
        _state.value.update?.let(::startDownload)
    }

    fun dismissSheet() = _state.update { it.copy(sheetVisible = false, awaitingInstallPermission = false) }

    /** Reopen the sheet for an already-found update (Me row tap). */
    fun showSheet() = _state.update { if (it.update != null) it.copy(sheetVisible = true) else it }

    fun install() {
        val file = _state.value.downloadedFile ?: return
        if (!installer.canRequestInstalls()) {
            _state.update { it.copy(awaitingInstallPermission = true) }
            _permissionRequests.update { it + 1 }
            return
        }
        _state.update { it.copy(awaitingInstallPermission = false, installError = null) }
        viewModelScope.launch { installer.install(file) }
    }

    /** Call when the app returns to the foreground (e.g. back from the unknown-sources screen). */
    fun onResumed() {
        if (_state.value.awaitingInstallPermission && installer.canRequestInstalls()) install()
    }
}
