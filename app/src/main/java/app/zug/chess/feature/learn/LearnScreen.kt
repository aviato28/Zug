package app.zug.chess.feature.learn

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.zug.chess.R
import app.zug.chess.ui.components.PlaceholderTabScreen

@Composable
fun LearnScreen(onOpenMe: () -> Unit, modifier: Modifier = Modifier) {
    PlaceholderTabScreen(title = stringResource(R.string.tab_learn), onOpenMe = onOpenMe, modifier = modifier)
}
