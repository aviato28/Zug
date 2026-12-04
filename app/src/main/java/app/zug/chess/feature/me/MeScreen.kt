package app.zug.chess.feature.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.zug.chess.BuildConfig
import app.zug.chess.R
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugButtonStyle
import app.zug.chess.ui.theme.ZugTheme

/** Placeholder for Me (stats + settings). The design-system debug screen is linked in debug builds. */
@Composable
fun MeScreen(
    onBack: () -> Unit,
    onOpenDesignSystem: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
