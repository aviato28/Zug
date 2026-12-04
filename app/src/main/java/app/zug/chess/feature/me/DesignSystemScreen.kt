package app.zug.chess.feature.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import app.zug.chess.R
import app.zug.chess.ui.components.ProgressRing
import app.zug.chess.ui.components.SectionHeader
import app.zug.chess.ui.components.ZugBottomSheet
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugButtonStyle
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.components.ZugChip
import app.zug.chess.ui.components.ZugProgressBar
import app.zug.chess.ui.theme.ZugTheme

/** Debug showcase of tokens and components. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesignSystemScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val c = ZugTheme.colors
    val t = ZugTheme.typography
    val d = ZugTheme.dimens
    var showSheet by remember { mutableStateOf(false) }
    var chipSelected by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = d.screenPadding, vertical = d.space8),
        verticalArrangement = Arrangement.spacedBy(d.space16),
    ) {
        Text(stringResource(R.string.design_system_title), style = t.headline, color = c.text)

        SectionHeader(title = "Colours")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(d.space8), verticalArrangement = Arrangement.spacedBy(d.space8)) {
            listOf(
                "background" to c.background, "surface" to c.surface, "surface-2" to c.surface2,
                "text" to c.text, "muted" to c.muted, "hairline" to c.hairline, "accent" to c.accent,
                "good" to c.good, "inaccuracy" to c.inaccuracy, "mistake" to c.mistake, "blunder" to c.blunder,
            ).forEach { (name, color) -> Swatch(name, color) }
        }

        SectionHeader(title = "Board")
        Row(horizontalArrangement = Arrangement.spacedBy(d.space8)) {
            Swatch("light", c.boardLight)
            Swatch("dark", c.boardDark)
            Swatch("hl light", c.highlightOnLight.compositeOver(c.boardLight))
            Swatch("hl dark", c.highlightOnDark.compositeOver(c.boardDark))
        }

        SectionHeader(title = "Type")
        ZugCard {
            Text("Display 40", style = t.display, color = c.text)
            Text("Headline 28", style = t.headline, color = c.text)
            Text("Title 20", style = t.title, color = c.text)
            Text("Body large 16", style = t.bodyLarge, color = c.text)
            Text("Body 14 / label", style = t.body, color = c.text)
            Text("Caption 12", style = t.caption, color = c.muted)
            Text("1523  12:34  +0.8", style = t.monoLarge, color = c.text)
        }

        SectionHeader(title = "Buttons")
        ZugButton(text = "Primary", onClick = {})
        ZugButton(text = "Secondary", onClick = {}, style = ZugButtonStyle.Secondary)
        ZugButton(text = "Ghost", onClick = {}, style = ZugButtonStyle.Ghost)
        ZugButton(text = "Danger", onClick = {}, style = ZugButtonStyle.Danger)
        ZugButton(text = "Disabled", onClick = {}, enabled = false)

        SectionHeader(title = "Chips")
        Row(horizontalArrangement = Arrangement.spacedBy(d.space8)) {
            ZugChip(text = "Filled")
            ZugChip(text = "Outlined", outlined = true)
            ZugChip(text = "Selected", selected = chipSelected, onClick = { chipSelected = !chipSelected })
        }

        SectionHeader(title = "Progress")
        Row(horizontalArrangement = Arrangement.spacedBy(d.space16), verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(progress = 0.65f) { Text("65%", style = t.mono, color = c.text) }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(d.space12)) {
                ZugProgressBar(progress = 0.3f)
                ZugProgressBar(progress = 0.8f)
            }
        }

        SectionHeader(title = "Cards")
        ZugCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader(title = "Section header", action = "See all", onAction = {})
            Text("Card on surface, 16 dp radius, no shadow.", style = t.body, color = c.muted)
        }
        ZugCard(modifier = Modifier.fillMaxWidth(), raised = true) {
            Text("Raised card (surface-2)", style = t.body, color = c.text)
        }

        SectionHeader(title = "Bottom sheet")
        ZugButton(text = "Open sheet", onClick = { showSheet = true }, style = ZugButtonStyle.Secondary)
        Box(modifier = Modifier.height(d.space32))
    }

    if (showSheet) {
        ZugBottomSheet(onDismiss = { showSheet = false }) {
            Text("Update available", style = t.title, color = c.text)
            Text("A bottom sheet wrapper in surface tone.", style = t.body, color = c.muted, modifier = Modifier.padding(vertical = d.space12))
            ZugButton(text = "Update", onClick = { showSheet = false })
        }
    }
}

@Composable
private fun Swatch(name: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space4)) {
        Box(
            modifier = Modifier
                .size(ZugTheme.dimens.avatarSize + ZugTheme.dimens.space12)
                .background(color, ZugTheme.shapes.button),
        )
        Text(name, style = ZugTheme.typography.caption, color = ZugTheme.colors.muted)
    }
}

