package app.zug.chess.feature.today

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import app.zug.chess.R
import app.zug.chess.ui.components.ScreenHeader
import app.zug.chess.ui.theme.ZugTheme

@Composable
fun TodayScreen(onOpenMe: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(onAvatarClick = onOpenMe) {
            Image(
                painter = painterResource(R.drawable.ic_wordmark),
                contentDescription = stringResource(R.string.wordmark_description),
                modifier = Modifier.height(ZugTheme.dimens.wordmarkHeight),
            )
            // TODO(C4): the name comes from onboarding; "Naman" is the owner's default (spec 3).
            Text(
                text = "Good morning, Naman",
                style = ZugTheme.typography.headline,
                color = ZugTheme.colors.text,
            )
        }
    }
}
