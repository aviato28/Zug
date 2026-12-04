package app.zug.chess.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.zug.chess.R
import app.zug.chess.ui.theme.ZugTheme

/** Avatar circle with the user's initial; opens Me. */
@Composable
fun AvatarButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    initial: String = "N",
) {
    val description = stringResource(R.string.me_open)
    Surface(
        onClick = onClick,
        modifier = modifier
            .size(ZugTheme.dimens.avatarSize)
            .semantics { contentDescription = description },
        shape = ZugTheme.shapes.avatar,
        color = ZugTheme.colors.surface2,
        contentColor = ZugTheme.colors.text,
        border = BorderStroke(ZugTheme.dimens.hairline, ZugTheme.colors.hairline),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = initial, style = ZugTheme.typography.label)
        }
    }
}

/** Tab header: [leading] content (title block) on the left, avatar on the right. */
@Composable
fun ScreenHeader(
    onAvatarClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ZugTheme.dimens.screenPadding, vertical = ZugTheme.dimens.space8),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column { leading() }
        AvatarButton(onClick = onAvatarClick)
    }
}
