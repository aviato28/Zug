package app.zug.chess.feature.review

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.zug.chess.R
import app.zug.chess.core.analysis.AnalysisMath
import app.zug.chess.core.analysis.MoveClass
import app.zug.chess.ui.theme.ZugTheme
import kotlin.math.roundToInt

private val GraphHeight = 96.dp

/**
 * Evaluation over the game, White's advantage up. Point 0 is the start position; point n is after ply n.
 * Tapping jumps to the nearest ply. Mistakes and blunders get a dot in their colour.
 */
@Composable
fun EvalGraph(
    moves: List<ReviewMove>,
    currentPly: Int,
    onSelectPly: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ZugTheme.colors
    val dimens = ZugTheme.dimens
    val onSelect by rememberUpdatedState(onSelectPly)
    val count = moves.size
    val description = stringResource(R.string.review_graph_description)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(GraphHeight)
            .semantics { contentDescription = description }
            .pointerInput(count) {
                detectTapGestures { offset ->
                    if (count > 0) onSelect((offset.x / size.width * count).roundToInt().coerceIn(0, count))
                }
            },
    ) {
        val w = size.width
        val h = size.height
        val mid = h / 2f
        val hairline = dimens.hairline.toPx()
        drawLine(colors.hairline, Offset(0f, mid), Offset(w, mid), hairline)
        if (count == 0) return@Canvas

        fun x(i: Int) = i.toFloat() / count * w
        fun y(whiteCp: Int) = (1f - (AnalysisMath.winPercent(whiteCp) / 100.0).toFloat()) * h

        if (moves.any { it.evalCp != null }) {
            val points = ArrayList<Offset>(count + 1)
            var last = 0
            points += Offset(x(0), y(0))
            moves.forEachIndexed { i, m ->
                last = m.evalCp ?: last
                points += Offset(x(i + 1), y(last))
            }
            val area = Path().apply {
                moveTo(points.first().x, mid)
                points.forEach { lineTo(it.x, it.y) }
                lineTo(points.last().x, mid)
                close()
            }
            clipRect(top = 0f, bottom = mid) { drawPath(area, colors.text.copy(alpha = AreaAlpha)) }
            clipRect(top = mid, bottom = h) { drawPath(area, colors.muted.copy(alpha = AreaAlpha)) }
            val line = Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(line, colors.text, style = Stroke(1.5f * hairline, cap = StrokeCap.Round, join = StrokeJoin.Round))

            moves.forEachIndexed { i, m ->
                val color: Color? = when (m.classification) {
                    MoveClass.Blunder -> colors.blunder
                    MoveClass.Mistake -> colors.mistake
                    else -> null
                }
                if (color != null) drawCircle(color, radius = 3f * hairline, center = points[i + 1])
            }
        }

        if (currentPly in 0..count) {
            val cx = x(currentPly)
            drawLine(colors.accent, Offset(cx, 0f), Offset(cx, h), 2f * hairline)
        }
    }
}

private const val AreaAlpha = 0.18f
