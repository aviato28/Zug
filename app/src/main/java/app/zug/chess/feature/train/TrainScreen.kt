package app.zug.chess.feature.train

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.zug.chess.R
import app.zug.chess.ui.components.PlaceholderTabScreen

@Composable
fun TrainScreen(onOpenMe: () -> Unit, modifier: Modifier = Modifier) {
    PlaceholderTabScreen(title = stringResource(R.string.tab_train), onOpenMe = onOpenMe, modifier = modifier)
}
