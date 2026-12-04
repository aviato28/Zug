package app.zug.chess.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zug.chess.R
import app.zug.chess.ui.components.ZugBottomSheet
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugButtonStyle
import app.zug.chess.ui.components.ZugProgressBar
import app.zug.chess.ui.theme.ZugTheme

/** "Update available · vX.Y.Z" sheet, shown at the app root while [UpdateUiState.sheetVisible]. */
@Composable
fun UpdateSheetHost(viewModel: UpdateViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permissionRequests by viewModel.permissionRequests.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(permissionRequests) {
        if (permissionRequests > 0) context.startActivity(viewModel.unknownSourcesIntent())
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResumed() }

    val info = state.update
    if (state.sheetVisible && info != null) {
        UpdateSheet(
            state = state,
            info = info,
            onInstall = viewModel::install,
            onRetry = viewModel::retryDownload,
            onLater = viewModel::dismissSheet,
        )
    }
}

@Composable
fun UpdateSheet(
    state: UpdateUiState,
    info: UpdateInfo,
    onInstall: () -> Unit,
    onRetry: () -> Unit,
    onLater: () -> Unit,
) {
    val changelog = remember(info) { ReleaseParser.toPlainText(info.changelog) }
    ZugBottomSheet(onDismiss = onLater) {
        Column(verticalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space16)) {
            Text(
                text = stringResource(R.string.update_available_title, info.version.toString()),
                style = ZugTheme.typography.title,
                color = ZugTheme.colors.text,
            )
            Text(
                text = changelog.ifEmpty { stringResource(R.string.update_no_changelog) },
                style = ZugTheme.typography.body,
                color = ZugTheme.colors.muted,
                modifier = Modifier
                    .heightIn(max = 240.dp)
                    .verticalScroll(rememberScrollState()),
            )
            val progress = state.downloadProgress
            if (progress != null) {
                ZugProgressBar(progress = progress.coerceAtLeast(0f))
                Text(
                    text = stringResource(R.string.update_downloading),
                    style = ZugTheme.typography.caption,
                    color = ZugTheme.colors.muted,
                )
            }
            val error = when {
                state.downloadFailed -> stringResource(R.string.update_download_failed)
                state.installError != null -> state.installError
                state.awaitingInstallPermission -> stringResource(R.string.update_allow_unknown_sources)
                else -> null
            }
            if (error != null) {
                Text(text = error, style = ZugTheme.typography.caption, color = ZugTheme.colors.mistake)
            }
            Column(
                modifier = Modifier.padding(top = ZugTheme.dimens.space8),
                verticalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space8),
            ) {
                if (state.downloadFailed) {
                    ZugButton(text = stringResource(R.string.update_retry), onClick = onRetry)
                } else {
                    ZugButton(
                        text = stringResource(R.string.update_install),
                        onClick = onInstall,
                        enabled = state.canInstall,
                    )
                }
                ZugButton(text = stringResource(R.string.update_later), onClick = onLater, style = ZugButtonStyle.Ghost)
            }
        }
    }
}
