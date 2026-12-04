package app.zug.chess.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.zug.chess.ui.theme.ZugTheme

/** Modal bottom sheet in surface tone with a hairline handle. Used for the updater, result sheets, etc. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZugBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = ZugTheme.shapes.sheet,
        containerColor = ZugTheme.colors.surface,
        contentColor = ZugTheme.colors.text,
        tonalElevation = 0.dp,
        scrimColor = ZugTheme.colors.background.copy(alpha = 0.6f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = ZugTheme.dimens.space12)
                    .size(width = ZugTheme.dimens.space32, height = ZugTheme.dimens.space4)
                    .clip(CircleShape)
                    .background(ZugTheme.colors.hairline),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = ZugTheme.dimens.screenPadding)
                .padding(bottom = ZugTheme.dimens.space16),
            content = content,
        )
    }
}
