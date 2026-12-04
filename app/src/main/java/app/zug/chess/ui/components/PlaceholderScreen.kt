package app.zug.chess.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.zug.chess.ui.theme.ZugTheme

/** Placeholder tab screen: title in the design language, avatar top right. Replaced by feature tasks. */
@Composable
fun PlaceholderTabScreen(
    title: String,
    onOpenMe: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(onAvatarClick = onOpenMe) {
            Text(text = title, style = ZugTheme.typography.headline, color = ZugTheme.colors.text)
        }
    }
}
