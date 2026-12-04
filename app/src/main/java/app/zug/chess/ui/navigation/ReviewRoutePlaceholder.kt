package app.zug.chess.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.zug.chess.R
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugButtonStyle
import app.zug.chess.ui.theme.ZugTheme

/**
 * Stand-in for the review screen until `feature/review` lands. Delete this file and register the real
 * `ReviewScreen` on [ZugRoutes.REVIEW] in ZugAppRoot when it does.
 */
@Composable
fun ReviewRoutePlaceholder(gameId: Long, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(ZugTheme.dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space16),
    ) {
        Text(text = "#$gameId", style = ZugTheme.typography.monoCaption, color = ZugTheme.colors.muted)
        Text(
            text = stringResource(R.string.review_placeholder),
            style = ZugTheme.typography.bodyLarge,
            color = ZugTheme.colors.text,
        )
        ZugButton(text = stringResource(R.string.back), onClick = onBack, style = ZugButtonStyle.Ghost)
    }
}
