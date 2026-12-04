package app.zug.chess.feature.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zug.chess.ui.components.ZugSwitchRow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.zug.chess.BuildConfig
import app.zug.chess.R
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.update.CheckState
import app.zug.chess.update.UpdateUiState
import app.zug.chess.ui.components.ZugButtonStyle
import app.zug.chess.ui.theme.ZugTheme

/** Placeholder for Me (stats + settings). The design-system debug screen is linked in debug builds. */
@Composable
fun MeScreen(
    onBack: () -> Unit,
    onOpenDesignSystem: () -> Unit,
    updateState: UpdateUiState,
    onCheckForUpdates: () -> Unit,
    modifier: Modifier = Modifier,
    settingsViewModel: MeSettingsViewModel = hiltViewModel(),
) {
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = ZugTheme.dimens.screenPadding, vertical = ZugTheme.dimens.space8),
        verticalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space16),
    ) {
        Text(
            text = stringResource(R.string.me_title),
            style = ZugTheme.typography.headline,
            color = ZugTheme.colors.text,
        )
        UpdateRow(state = updateState, onClick = onCheckForUpdates)
        ZugCard(modifier = Modifier.fillMaxWidth()) {
            ZugSwitchRow(
                title = stringResource(R.string.me_training_wheels),
                detail = stringResource(R.string.me_training_wheels_detail),
                checked = settings.trainingWheels,
                onCheckedChange = settingsViewModel::setTrainingWheels,
            )
            ZugSwitchRow(
                title = stringResource(R.string.me_move_confirmation),
                detail = stringResource(R.string.me_move_confirmation_detail),
                checked = settings.moveConfirmation,
                onCheckedChange = settingsViewModel::setMoveConfirmation,
                modifier = Modifier.padding(top = ZugTheme.dimens.space8),
            )
            ZugSwitchRow(
                title = stringResource(R.string.me_think_first),
                detail = stringResource(R.string.me_think_first_detail),
                checked = settings.thinkFirst,
                onCheckedChange = settingsViewModel::setThinkFirst,
                modifier = Modifier.padding(top = ZugTheme.dimens.space8),
            )
        }
        if (BuildConfig.DEBUG) {
            ZugButton(
                text = stringResource(R.string.design_system_title),
                onClick = onOpenDesignSystem,
                style = ZugButtonStyle.Secondary,
            )
        }
        ZugButton(text = stringResource(R.string.back), onClick = onBack, style = ZugButtonStyle.Ghost)
    }
}

/** Settings row: "Check for updates" with the current update status on the right. */
@Composable
private fun UpdateRow(state: UpdateUiState, onClick: () -> Unit) {
    val status = when (state.check) {
        CheckState.Checking -> stringResource(R.string.update_status_checking)
        CheckState.Available -> stringResource(R.string.update_status_available, state.update?.version.toString())
        CheckState.Failed -> stringResource(R.string.update_status_failed)
        CheckState.Idle, CheckState.UpToDate ->
            stringResource(R.string.update_status_up_to_date, BuildConfig.VERSION_NAME)
    }
    ZugCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.update_check_title),
                style = ZugTheme.typography.label,
                color = ZugTheme.colors.text,
            )
            Text(text = status, style = ZugTheme.typography.monoCaption, color = ZugTheme.colors.muted)
        }
    }
}
