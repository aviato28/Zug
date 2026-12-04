package app.zug.chess.feature.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zug.chess.R
import app.zug.chess.feature.today.session.SessionBlock
import app.zug.chess.ui.components.ScreenHeader
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.components.ZugChip
import app.zug.chess.ui.theme.ZugTheme
import java.time.LocalTime

private const val GAMES_GOAL = 3
private const val EVENING_HOUR = 18
private const val AFTERNOON_HOUR = 12

/** Today: greeting, streak and rating chips, the session card (the only lime element), game goal and weekly recap. */
@Composable
fun TodayScreen(
    onOpenMe: () -> Unit,
    onStartSession: (quick: Boolean) -> Unit,
    onOpenPlay: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val dimens = ZugTheme.dimens
    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(onAvatarClick = onOpenMe) {
            Image(
                painter = painterResource(R.drawable.ic_wordmark),
                contentDescription = stringResource(R.string.wordmark_description),
                modifier = Modifier.height(dimens.wordmarkHeight),
            )
            Text(
                text = stringResource(greetingRes(LocalTime.now().hour), ui.name),
                style = ZugTheme.typography.headline,
                color = ZugTheme.colors.text,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
            verticalArrangement = Arrangement.spacedBy(dimens.space12),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.space8)) {
                ZugChip(text = stringResource(R.string.today_streak, ui.streak))
                ZugChip(text = stringResource(R.string.today_puzzle_rating, ui.puzzleRating))
            }
            SessionCard(ui, onStart = { onStartSession(ui.quick) })
            SwitchRow(quick = ui.quick, onSwitch = viewModel::toggleQuick)
            GameRow(done = ui.gamesThisWeek, onClick = onOpenPlay)
            RecapCard(ui)
        }
    }
}

private fun greetingRes(hour: Int) = when {
    hour >= EVENING_HOUR -> R.string.today_greeting_evening
    hour >= AFTERNOON_HOUR -> R.string.today_greeting_afternoon
    else -> R.string.today_greeting_morning
}

@Composable
private fun SessionCard(ui: TodayUiState, onStart: () -> Unit) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    ZugCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(if (ui.quick) R.string.today_session_title_quick else R.string.today_session_title),
                style = ZugTheme.typography.title,
                color = colors.text,
            )
            Text(
                text = stringResource(R.string.today_session_minutes, if (ui.quick) 10 else 30),
                style = ZugTheme.typography.mono,
                color = colors.muted,
            )
        }
        if (ui.plan.isEmpty) {
            Text(
                text = stringResource(R.string.today_nothing),
                style = ZugTheme.typography.body,
                color = colors.muted,
                modifier = Modifier.padding(top = dimens.space8),
            )
        }
        Column(
            modifier = Modifier.padding(top = dimens.space12),
            verticalArrangement = Arrangement.spacedBy(dimens.space12),
        ) {
            ui.plan.blocks.forEach { block ->
                when (block) {
                    is SessionBlock.Review -> BlockRow(
                        title = stringResource(R.string.today_block_review),
                        detail = stringResource(R.string.today_block_review_detail, block.count),
                        trailing = null,
                    )
                    is SessionBlock.Lesson -> BlockRow(
                        title = stringResource(R.string.today_block_lesson),
                        detail = stringResource(R.string.today_block_lesson_detail, block.lessonTitle, block.unitTitle),
                        trailing = null,
                        progress = ui.next?.takeIf { it.unitTotal > 0 }?.let { it.unitDone.toFloat() / it.unitTotal },
                    )
                    is SessionBlock.Drill -> BlockRow(
                        title = stringResource(R.string.today_block_drill),
                        detail = drillDetail(block),
                        trailing = stringResource(R.string.today_progress, ui.puzzlesToday.coerceAtMost(block.count), block.count),
                    )
                }
            }
        }
        ZugButton(
            text = stringResource(if (ui.quick) R.string.today_start_quick else R.string.today_start_full),
            onClick = onStart,
            enabled = !ui.plan.isEmpty,
            modifier = Modifier.padding(top = dimens.space16),
        )
    }
}

@Composable
private fun drillDetail(block: SessionBlock.Drill): String =
    if (block.themes.isEmpty()) {
        stringResource(R.string.today_block_drill_rated, block.count)
    } else {
        val names = block.themes.take(DRILL_THEMES_SHOWN).joinToString(", ") { app.zug.chess.core.data.puzzles.ThemeNames.nameOf(it) }
        stringResource(R.string.today_block_drill_themes, block.count, names)
    }

private const val DRILL_THEMES_SHOWN = 2

@Composable
private fun BlockRow(title: String, detail: String, trailing: String?, progress: Float? = null) {
    val colors = ZugTheme.colors
    val dimens = ZugTheme.dimens
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(dimens.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = ZugTheme.typography.label, color = colors.text)
            Text(text = detail, style = ZugTheme.typography.caption, color = colors.muted)
            if (progress != null) {
                NeutralBar(progress, modifier = Modifier.padding(top = dimens.space8))
            }
        }
        if (trailing != null) {
            Text(text = trailing, style = ZugTheme.typography.monoCaption, color = colors.muted)
        }
    }
}

/** A thin progress bar in text colour: lime is reserved for the Start button on this screen. */
@Composable
private fun NeutralBar(progress: Float, modifier: Modifier = Modifier) {
    val colors = ZugTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(ZugTheme.dimens.progressBarHeight)
            .clip(CircleShape)
            .background(colors.hairline),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(ZugTheme.dimens.progressBarHeight)
                .clip(CircleShape)
                .background(colors.text),
        )
    }
}

@Composable
private fun SwitchRow(quick: Boolean, onSwitch: () -> Unit) {
    val colors = ZugTheme.colors
    ZugCard(modifier = Modifier.fillMaxWidth(), onClick = onSwitch) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(if (quick) R.string.today_switch_to_full else R.string.today_switch_to_quick),
                    style = ZugTheme.typography.label,
                    color = colors.text,
                )
                Text(
                    text = stringResource(if (quick) R.string.today_switch_to_full_detail else R.string.today_switch_to_quick_detail),
                    style = ZugTheme.typography.caption,
                    color = colors.muted,
                )
            }
            ZugChip(text = stringResource(R.string.today_switch_action), outlined = true)
        }
    }
}

@Composable
private fun GameRow(done: Int, onClick: () -> Unit) {
    val colors = ZugTheme.colors
    ZugCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.today_game_title),
                style = ZugTheme.typography.label,
                color = colors.text,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.today_game_count, done.coerceAtMost(GAMES_GOAL)),
                style = ZugTheme.typography.monoCaption,
                color = colors.muted,
            )
        }
    }
}

@Composable
private fun RecapCard(ui: TodayUiState) {
    val colors = ZugTheme.colors
    val dimens = ZugTheme.dimens
    val recap = ui.recap
    ZugCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = stringResource(R.string.today_recap_title), style = ZugTheme.typography.label, color = colors.text)
            Text(text = stringResource(R.string.today_recap_period), style = ZugTheme.typography.monoCaption, color = colors.muted)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = dimens.space12),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column {
                Text(text = (recap?.solved ?: 0).toString(), style = ZugTheme.typography.monoDisplay, color = colors.text)
                Text(text = stringResource(R.string.today_recap_solved), style = ZugTheme.typography.caption, color = colors.muted)
            }
            Column(horizontalAlignment = Alignment.End) {
                Sparkline(
                    values = recap?.dailyAccuracy.orEmpty(),
                    modifier = Modifier.width(dimens.ringSize + dimens.space32).height(dimens.space32),
                )
                Text(text = stringResource(R.string.today_recap_accuracy), style = ZugTheme.typography.caption, color = colors.muted)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = dimens.space8),
            horizontalArrangement = Arrangement.spacedBy(dimens.space20),
        ) {
            val dash = stringResource(R.string.today_recap_none)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.today_recap_weakest), style = ZugTheme.typography.caption, color = colors.muted)
                val weak = ui.weakestTheme
                Text(
                    text = if (weak != null) weak else dash,
                    style = ZugTheme.typography.label,
                    color = colors.text,
                )
                if (weak != null && ui.weakestAccuracyPercent != null) {
                    Text(
                        text = stringResource(R.string.today_recap_theme_accuracy, ui.weakestAccuracyPercent),
                        style = ZugTheme.typography.monoCaption,
                        color = colors.muted,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.today_recap_focus), style = ZugTheme.typography.caption, color = colors.muted)
                val focus = ui.weakestTheme?.let { stringResource(R.string.today_recap_focus_theme, it) } ?: ui.focusUnit ?: dash
                Text(text = focus, style = ZugTheme.typography.label, color = colors.text)
            }
        }
    }
}

/** Tiny line of daily accuracy (0..1, null = no attempts that day; those days are skipped, not drawn as zero). */
@Composable
private fun Sparkline(values: List<Float?>, modifier: Modifier = Modifier, strokeWidth: Dp = ZugTheme.dimens.space2) {
    val color = ZugTheme.colors.text
    val dim = ZugTheme.colors.hairline
    Canvas(modifier = modifier) {
        val n = values.size
        if (n == 0) return@Canvas
        val pad = strokeWidth.toPx()
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad
        val points = values.mapIndexedNotNull { i, v ->
            v?.let { Offset(pad + if (n == 1) w / 2 else w * i / (n - 1), pad + h * (1f - it.coerceIn(0f, 1f))) }
        }
        if (points.size < 2) {
            drawLine(dim, Offset(pad, size.height / 2), Offset(size.width - pad, size.height / 2), strokeWidth.toPx())
            points.firstOrNull()?.let { drawCircle(color, radius = strokeWidth.toPx() * 1.5f, center = it) }
            return@Canvas
        }
        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(path, color.copy(alpha = 0.7f), style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, radius = strokeWidth.toPx() * 1.5f, center = points.last())
    }
}
