package app.zug.chess.feature.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zug.chess.R
import app.zug.chess.ui.components.ScreenHeader
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.components.ZugProgressBar
import app.zug.chess.ui.theme.ZugTheme

private const val LOCKED_ALPHA = 0.55f

/** The curriculum map: stages as cards, the current stage open with its unit path. */
@Composable
fun LearnScreen(
    onOpenMe: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenLesson: (String) -> Unit = {},
    viewModel: LearnViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val dimens = ZugTheme.dimens

    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(onAvatarClick = onOpenMe) {
            Text(text = stringResource(R.string.learn_title), style = ZugTheme.typography.headline, color = ZugTheme.colors.text)
        }
        if (!ui.loading && ui.stages.isEmpty()) {
            EmptyState()
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = dimens.screenPadding, vertical = dimens.space8),
                verticalArrangement = Arrangement.spacedBy(dimens.space12),
            ) {
                items(ui.stages, key = { it.stage }) { stage ->
                    StageCard(
                        stage = stage,
                        ui = ui,
                        onToggleStage = { viewModel.toggleStage(stage.stage) },
                        onToggleUnit = viewModel::toggleUnit,
                        onLockedUnit = viewModel::showLockedMessage,
                        onOpenLesson = onOpenLesson,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState() {
    val dimens = ZugTheme.dimens
    Column(modifier = Modifier.fillMaxWidth().padding(dimens.screenPadding)) {
        ZugCard(modifier = Modifier.fillMaxWidth(), outlined = true) {
            Text(text = stringResource(R.string.learn_empty_title), style = ZugTheme.typography.title, color = ZugTheme.colors.text)
            Text(
                text = stringResource(R.string.learn_empty_detail),
                style = ZugTheme.typography.body,
                color = ZugTheme.colors.muted,
                modifier = Modifier.padding(top = dimens.space4),
            )
        }
    }
}

@Composable
private fun StageCard(
    stage: StageRow,
    ui: LearnUiState,
    onToggleStage: () -> Unit,
    onToggleUnit: (String) -> Unit,
    onLockedUnit: (String) -> Unit,
    onOpenLesson: (String) -> Unit,
) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    val locked = stage.state == NodeState.Locked
    val expanded = !locked && ui.isStageExpanded(stage)
    ZugCard(
        modifier = Modifier.fillMaxWidth().alpha(if (locked) LOCKED_ALPHA else 1f),
        onClick = if (locked) null else onToggleStage,
        outlined = stage.state == NodeState.Current,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.space12)) {
            StageBadge(stage)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.learn_stage_title, stage.stage, stage.title),
                    style = ZugTheme.typography.title,
                    color = colors.text,
                )
                Text(
                    text = if (locked) {
                        stringResource(R.string.learn_stage_locked, stage.units.size, stage.previousStage ?: 0)
                    } else {
                        stringResource(R.string.learn_stage_summary, stage.units.size, stage.doneLessons, stage.totalLessons)
                    },
                    style = ZugTheme.typography.caption,
                    color = colors.muted,
                )
            }
            if (!locked) {
                Text(text = if (expanded) "▾" else "▸", style = ZugTheme.typography.body, color = colors.muted)
            }
        }
        ZugProgressBar(progress = stage.progress, modifier = Modifier.padding(top = dimens.space12))
        if (expanded) {
            Column(modifier = Modifier.padding(top = dimens.space16)) {
                stage.units.forEachIndexed { i, unit ->
                    UnitRow(
                        unit = unit,
                        isLast = i == stage.units.lastIndex,
                        expanded = unit.id in ui.expandedUnits,
                        showLockedMessage = ui.lockedMessageUnit == unit.id,
                        onToggle = { if (unit.state == NodeState.Locked) onLockedUnit(unit.id) else onToggleUnit(unit.id) },
                        onOpenLesson = onOpenLesson,
                    )
                }
            }
        }
    }
}

@Composable
private fun StageBadge(stage: StageRow) {
    val colors = ZugTheme.colors
    val dimens = ZugTheme.dimens
    val (fill, content) = when (stage.state) {
        NodeState.Done -> colors.accent to colors.onAccent
        NodeState.Current -> colors.surface2 to colors.accent
        NodeState.Locked -> colors.surface2 to colors.muted
    }
    Box(
        modifier = Modifier.size(dimens.avatarSize).background(fill, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (stage.state == NodeState.Done) "✓" else stage.stage.toString(),
            style = ZugTheme.typography.mono,
            color = content,
        )
    }
}

@Composable
private fun UnitRow(
    unit: UnitRow,
    isLast: Boolean,
    expanded: Boolean,
    showLockedMessage: Boolean,
    onToggle: () -> Unit,
    onOpenLesson: (String) -> Unit,
) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    val locked = unit.state == NodeState.Locked
    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(dimens.space12)) {
        // Rail: node plus the line down to the next unit.
        Column(modifier = Modifier.width(dimens.iconSize), horizontalAlignment = Alignment.CenterHorizontally) {
            UnitNode(unit.state)
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .width(dimens.space2)
                        .background(colors.hairline),
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) dimens.space4 else dimens.space16),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (locked) LOCKED_ALPHA else 1f)
                    .clickable(onClick = onToggle),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = unit.title,
                        style = ZugTheme.typography.label,
                        color = colors.text,
                        modifier = Modifier.weight(1f),
                    )
                    if (!locked) {
                        Text(text = if (expanded) "▾" else "▸", style = ZugTheme.typography.caption, color = colors.muted)
                    }
                }
                Text(
                    text = if (locked) stringResource(R.string.learn_state_locked)
                    else stringResource(R.string.learn_unit_progress, unit.doneLessons, unit.totalLessons),
                    style = ZugTheme.typography.monoCaption,
                    color = colors.muted,
                )
            }
            if (showLockedMessage && unit.finishFirst != null) {
                Text(
                    text = stringResource(R.string.learn_finish_first, unit.finishFirst),
                    style = ZugTheme.typography.caption,
                    color = colors.mistake,
                    modifier = Modifier.padding(top = dimens.space4),
                )
            }
            if (unit.state == NodeState.Current && unit.nextLessonId != null) {
                ZugButton(
                    text = stringResource(R.string.learn_continue),
                    onClick = { onOpenLesson(unit.nextLessonId) },
                    modifier = Modifier.padding(top = dimens.space8),
                )
            }
            if (expanded && !locked) {
                Column(modifier = Modifier.padding(top = dimens.space8), verticalArrangement = Arrangement.spacedBy(dimens.space8)) {
                    unit.lessons.forEach { lesson -> LessonItem(lesson, onClick = { onOpenLesson(lesson.id) }) }
                }
            }
        }
    }
}

@Composable
private fun UnitNode(state: NodeState) {
    val colors = ZugTheme.colors
    val dimens = ZugTheme.dimens
    val modifier = Modifier.size(dimens.iconSize)
    when (state) {
        NodeState.Done -> Box(modifier.background(colors.accent, CircleShape), contentAlignment = Alignment.Center) {
            Text(text = "✓", style = ZugTheme.typography.caption, color = colors.onAccent, textAlign = TextAlign.Center)
        }
        NodeState.Current -> Box(
            modifier.background(colors.surface2, CircleShape).padding(dimens.space8).background(colors.accent, CircleShape),
        )
        NodeState.Locked -> Box(modifier.background(colors.surface2, CircleShape))
    }
}

@Composable
private fun LessonItem(lesson: LessonRow, onClick: () -> Unit) {
    val colors = ZugTheme.colors
    val dimens = ZugTheme.dimens
    Surface(
        onClick = onClick,
        shape = ZugTheme.shapes.button,
        color = colors.surface2,
        contentColor = colors.text,
        border = BorderStroke(dimens.hairline, colors.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = dimens.space12, vertical = dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimens.space8),
        ) {
            Text(
                text = if (lesson.done) "✓" else "·",
                style = ZugTheme.typography.mono,
                color = if (lesson.done) colors.good else colors.muted,
            )
            Text(text = lesson.title, style = ZugTheme.typography.body, color = colors.text, modifier = Modifier.weight(1f))
            Text(
                text = stringResource(R.string.learn_lesson_minutes, lesson.minutes),
                style = ZugTheme.typography.monoCaption,
                color = colors.muted,
            )
        }
    }
}
