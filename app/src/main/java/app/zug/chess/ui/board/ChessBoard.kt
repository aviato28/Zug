package app.zug.chess.ui.board

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.zIndex
import app.zug.chess.core.chess.BoardState
import app.zug.chess.core.chess.Move
import app.zug.chess.core.chess.PieceType
import app.zug.chess.core.chess.Piece
import app.zug.chess.core.chess.Side
import app.zug.chess.core.chess.Square
import app.zug.chess.ui.theme.ZugColors
import app.zug.chess.ui.theme.ZugTheme
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val MoveAnimationMs = 150
private const val DragScale = 1.15f
private const val HintDotFraction = 0.15f // dot radius as a fraction of the square
private const val CaptureRingFraction = 0.45f
private const val CaptureRingStroke = 0.009f // fraction of board width
private const val CoordinateFontFraction = 0.023f // fraction of board width
private val PromotionOrder = listOf(PieceType.Queen, PieceType.Rook, PieceType.Bishop, PieceType.Knight)

private data class DragState(val origin: Square, val position: Offset)
private data class PendingPromotion(val from: Square, val to: Square)

/**
 * Chess board. Square, sized from the available width (edge to edge on phones); capped by a bounded height.
 *
 * - Tap a piece to select it, then tap a highlighted square to move; tap another own piece to switch selection.
 * - Or drag a piece: it follows the finger, slightly enlarged.
 * - [legalMoves] returns the legal moves from a square (the board never computes chess rules itself).
 * - [onMove] receives the chosen move; for promotions the picker overlay is shown first.
 * - Pieces animate (~150 ms) whenever [state] changes, including external changes like an opponent's move.
 *
 * @param highlights extra squares to mark (lesson hints), drawn like the last-move highlight.
 * @param hapticsEnabled tick on every move, stronger feedback on captures; pass the settings value.
 */
@Composable
fun ChessBoard(
    state: BoardState,
    onMove: (Move) -> Unit,
    legalMoves: (Square) -> List<Move>,
    modifier: Modifier = Modifier,
    orientation: Side = Side.White,
    interaction: BoardInteraction = BoardInteraction.Both,
    highlights: List<Square> = emptyList(),
    arrows: List<BoardArrow> = emptyList(),
    showCoordinates: Boolean = true,
    hapticsEnabled: Boolean = true,
) {
    val colors = ZugTheme.colors
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val side = if (constraints.hasBoundedHeight) min(maxWidth, maxHeight) else maxWidth
        val boardPx = with(density) { side.toPx() }
        val geometry = remember(boardPx, orientation) { BoardGeometry(boardPx, orientation) }

        // --- interaction state; reset whenever the position changes (opponent move, undo, new game) ---
        // Not keyed on `state`: the gesture handler below is installed once and
        // must keep writing to the same state holders. Reset them when the position changes.
        var selected by remember { mutableStateOf<Square?>(null) }
        var dragState by remember { mutableStateOf<DragState?>(null) }
        var pending by remember { mutableStateOf<PendingPromotion?>(null) }
        LaunchedEffect(state) {
            selected = null
            dragState = null
            pending = null
        }
        val moves = remember(state, selected) { selected?.let(legalMoves).orEmpty() }
        val targets = remember(moves) { moves.map { it.to }.toSet() }

        val sprites = remember { SpriteTracker(state) }.update(state)
        HapticsEffect(state, hapticsEnabled)

        fun canPick(square: Square): Boolean {
            val piece = state.pieceAt(square) ?: return false
            return piece.side == state.sideToMove && interaction.allows(piece.side)
        }

        fun attemptMove(from: Square, to: Square) {
            val candidates = legalMoves(from).filter { it.to == to }
            when {
                candidates.isEmpty() -> Unit
                candidates.any { it.promotion != null } -> pending = PendingPromotion(from, to)
                else -> {
                    selected = null
                    onMove(candidates.first())
                }
            }
        }

        fun onTap(square: Square) {
            val current = selected
            if (current != null && square in targets) {
                attemptMove(current, square)
            } else if (canPick(square)) {
                selected = if (square == current) null else square
            } else {
                selected = null
            }
        }

        val onTapState by rememberUpdatedState(::onTap)
        val canPickState by rememberUpdatedState(::canPick)
        val geometryState by rememberUpdatedState(geometry)
        val pendingState by rememberUpdatedState(pending)
        val targetsState by rememberUpdatedState(targets)
        val attemptMoveState by rememberUpdatedState(::attemptMove)

        Box(
            modifier = Modifier
                .size(side)
                .clipToBounds()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (pendingState != null) return@awaitEachGesture
                        val g = geometryState
                        val startSquare = g.squareAt(down.position) ?: return@awaitEachGesture
                        if (canPickState(startSquare)) {
                            val slop = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                            if (slop == null) {
                                // Released (or cancelled) before moving: a tap.
                                onTapState(startSquare)
                                return@awaitEachGesture
                            }
                            selected = startSquare
                            dragState = DragState(startSquare, slop.position)
                            drag(slop.id) { change ->
                                change.consume()
                                dragState = DragState(startSquare, change.position)
                            }
                            val drop = dragState?.position?.let(g::squareAt)
                            dragState = null
                            if (drop != null && drop != startSquare && drop in targetsState) {
                                attemptMoveState(startSquare, drop)
                            }
                        } else {
                            val up = waitForUpOrCancellation()
                            if (up != null) onTapState(startSquare)
                        }
                    }
                },
        ) {
            BoardCanvas(
                state = state,
                geometry = geometry,
                colors = colors,
                selected = selected,
                dragTarget = dragState?.position?.let(geometry::squareAt)?.takeIf { it in targets },
                highlights = highlights,
                showCoordinates = showCoordinates,
            )

            val squareDp = with(density) { geometry.squarePx.toDp() }
            for (sprite in sprites) {
                key(sprite.id) {
                    PieceSprite(
                        sprite = sprite,
                        geometry = geometry,
                        squareDp = squareDp,
                        dragPosition = dragState?.takeIf { it.origin == sprite.square }?.position,
                    )
                }
            }

            if (moves.isNotEmpty()) {
                Canvas(Modifier.fillMaxSize()) { drawMoveHints(state, selected, targets, geometry, colors) }
            }

            if (arrows.isNotEmpty()) {
                Canvas(Modifier.fillMaxSize()) { drawArrows(arrows, geometry, colors) }
            }

            pending?.let { promo ->
                PromotionPicker(
                    promotion = promo,
                    side = state.sideToMove,
                    geometry = geometry,
                    squareDp = squareDp,
                    onPick = { type ->
                        pending = null
                        selected = null
                        onMove(Move(promo.from, promo.to, type))
                    },
                    onDismiss = { pending = null },
                )
            }
        }
    }
}

@Composable
private fun HapticsEffect(state: BoardState, enabled: Boolean) {
    val haptics = LocalHapticFeedback.current
    var previous by remember { mutableStateOf(state) }
    LaunchedEffect(state) {
        val before = previous
        previous = state
        val moved = state.lastMove != null && state.lastMove != before.lastMove
        if (enabled && moved) {
            val captured = state.pieces.count { it != null } < before.pieces.count { it != null }
            haptics.performHapticFeedback(
                if (captured) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
            )
        }
    }
}

@Composable
private fun BoardCanvas(
    state: BoardState,
    geometry: BoardGeometry,
    colors: ZugColors,
    selected: Square?,
    dragTarget: Square?,
    highlights: List<Square>,
    showCoordinates: Boolean,
) {
    val textMeasurer = rememberTextMeasurer()
    val coordStyle = ZugTheme.typography.monoCaption
    val density = LocalDensity.current
    val coordSize = with(density) { (geometry.boardPx * CoordinateFontFraction).toSp() }
    Canvas(Modifier.fillMaxSize()) {
        val sq = geometry.squarePx
        val squareSize = Size(sq, sq)
        fun isDark(s: Square) = (s.file + s.rank) % 2 == 0

        // Squares
        for (i in 0..63) {
            val s = Square(i)
            drawRect(if (isDark(s)) colors.boardDark else colors.boardLight, geometry.topLeft(s), squareSize)
        }
        // Check tint
        state.checkSquare?.let { drawRect(colors.checkFill, geometry.topLeft(it), squareSize) }
        // Last move and extra highlights
        val marked = buildSet {
            state.lastMove?.let { add(it.from); add(it.to) }
            addAll(highlights)
        }
        for (s in marked) {
            drawHighlight(
                geometry.topLeft(s), sq,
                if (isDark(s)) colors.highlightOnDark else colors.highlightOnLight,
                colors.highlightOutline, colors.highlightOutlineFraction * geometry.boardPx,
            )
        }
        // Selected square
        selected?.let { s ->
            drawHighlight(
                geometry.topLeft(s), sq,
                if (isDark(s)) colors.selectedOnDark else colors.selectedOnLight,
                colors.selectedOutline, colors.selectedOutlineFraction * geometry.boardPx,
            )
        }
        // Square under a dragged piece
        dragTarget?.let { s ->
            drawHighlight(
                geometry.topLeft(s), sq, Color.Transparent,
                colors.selectedOutline, colors.selectedOutlineFraction * geometry.boardPx,
            )
        }
        // Coordinates: ranks top-left of the left column, files bottom-right of the bottom row
        if (showCoordinates) {
            for (i in 0..63) {
                val s = Square(i)
                val col = geometry.column(s)
                val row = geometry.row(s)
                val color = (if (isDark(s)) colors.boardLight else colors.boardDark).copy(alpha = 0.8f)
                val style = coordStyle.copy(fontSize = coordSize, color = color)
                if (col == 0) {
                    drawText(
                        textMeasurer, "${s.rank + 1}", geometry.topLeft(s) + Offset(sq * 0.05f, sq * 0.03f), style,
                    )
                }
                if (row == 7) {
                    val layout = textMeasurer.measure("${'a' + s.file}", style)
                    val origin = geometry.topLeft(s) + Offset(
                        sq - sq * 0.06f - layout.size.width,
                        sq - sq * 0.02f - layout.size.height,
                    )
                    drawText(textMeasurer, "${'a' + s.file}", origin, style)
                }
            }
        }
    }
}

private fun DrawScope.drawHighlight(topLeft: Offset, sq: Float, fill: Color, outline: Color, outlineWidth: Float) {
    drawRect(fill, topLeft, Size(sq, sq))
    drawRect(
        outline,
        topLeft + Offset(outlineWidth / 2f, outlineWidth / 2f),
        Size(sq - outlineWidth, sq - outlineWidth),
        style = Stroke(outlineWidth),
    )
}

@Composable
private fun PieceSprite(
    sprite: Sprite,
    geometry: BoardGeometry,
    squareDp: androidx.compose.ui.unit.Dp,
    dragPosition: Offset?,
) {
    val target = geometry.topLeft(sprite.square)
    val position = remember(sprite.id) { Animatable(target, Offset.VectorConverter) }
    val dragging = dragPosition != null
    val half = geometry.squarePx / 2f

    LaunchedEffect(target, dragging) {
        if (!dragging) position.animateTo(target, tween(MoveAnimationMs, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(dragPosition) {
        if (dragPosition != null) position.snapTo(dragPosition - Offset(half, half))
    }
    val scale by animateFloatAsState(
        targetValue = if (dragging) DragScale else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "pieceScale",
    )
    Image(
        painter = painterResource(pieceDrawable(sprite.piece)),
        contentDescription = null,
        modifier = Modifier
            .offset { IntOffset(position.value.x.roundToInt(), position.value.y.roundToInt()) }
            .size(squareDp)
            .zIndex(if (dragging) 2f else 1f)
            .graphicsLayer { scaleX = scale; scaleY = scale },
    )
}

@Composable
private fun PromotionPicker(
    promotion: PendingPromotion,
    side: Side,
    geometry: BoardGeometry,
    squareDp: androidx.compose.ui.unit.Dp,
    onPick: (PieceType) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ZugTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(3f)
            .background(colors.background.copy(alpha = 0.6f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    ) {
        val toRank = promotion.to.rank
        val step = if (toRank == 7) -1 else 1
        PromotionOrder.forEachIndexed { i, type ->
            val square = Square.of(promotion.to.file, toRank + step * i)
            val origin = geometry.topLeft(square)
            Box(
                modifier = Modifier
                    .offset { IntOffset(origin.x.roundToInt(), origin.y.roundToInt()) }
                    .size(squareDp)
                    .background(colors.boardLight)
                    .border(ZugTheme.dimens.hairline, colors.hairline)
                    .clickable { onPick(type) },
            ) {
                Image(
                    painter = painterResource(pieceDrawable(Piece(type, side))),
                    contentDescription = type.name,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private fun DrawScope.drawArrows(arrows: List<BoardArrow>, geometry: BoardGeometry, colors: ZugColors) {
    val u = geometry.squarePx // one board square, matching the approved mock-up's 8x8 viewBox units
    for (arrow in arrows) {
        if (arrow.from == arrow.to) continue
        val color = if (arrow.color == Color.Unspecified) colors.arrow else arrow.color
        val a = geometry.center(arrow.from)
        val b = geometry.center(arrow.to)
        val len = hypot(b.x - a.x, b.y - a.y)
        val dir = Offset((b.x - a.x) / len, (b.y - a.y) / len)
        val normal = Offset(-dir.y, dir.x)
        val shaftEnd = b - dir * (0.28f * u)
        val headBase = b - dir * (0.42f * u)
        val head = Path().apply {
            moveTo(b.x, b.y)
            lineTo(headBase.x + normal.x * 0.24f * u, headBase.y + normal.y * 0.24f * u)
            lineTo(headBase.x - normal.x * 0.24f * u, headBase.y - normal.y * 0.24f * u)
            close()
        }
        // Dark underlay keeps the arrow readable on light squares and lime highlights.
        drawLine(colors.arrowUnderlay, a, shaftEnd, 0.24f * u, StrokeCap.Round)
        drawPath(head, colors.arrowUnderlay)
        drawPath(head, colors.arrowUnderlay, style = Stroke(0.08f * u, join = StrokeJoin.Round))
        drawLine(color, a, shaftEnd, 0.16f * u, StrokeCap.Round)
        drawPath(head, color)
        drawPath(head, color, style = Stroke(0.06f * u, join = StrokeJoin.Round))
    }
}

/** Dot on empty target squares, ring on captures. */
private fun DrawScope.drawMoveHints(
    state: BoardState,
    selected: Square?,
    targets: Set<Square>,
    geometry: BoardGeometry,
    colors: ZugColors,
) {
    val sq = geometry.squarePx
    val movingPiece = selected?.let(state::pieceAt)
    for (t in targets) {
        val center = geometry.center(t)
        val isCapture = state.pieceAt(t) != null ||
            (movingPiece?.type == PieceType.Pawn && selected!!.file != t.file)
        if (isCapture) {
            val stroke = CaptureRingStroke * geometry.boardPx
            drawCircle(
                colors.moveHint, radius = sq * CaptureRingFraction - stroke / 2f, center = center,
                style = Stroke(stroke),
            )
        } else {
            drawCircle(colors.moveHint, radius = sq * HintDotFraction, center = center)
        }
    }
}
