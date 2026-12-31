package com.planruler.feature.workspace

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.planruler.designsystem.theme.LocalPlanRulerDimens
import com.planruler.isometric.IsoRole
import com.planruler.isometric.IsoGrid
import com.planruler.isometric.GridSpec
import com.planruler.isometric.IsoLabeler
import com.planruler.isometric.IsoMarker
import com.planruler.isometric.IsoProjection
import com.planruler.isometric.IsoScene
import com.planruler.isometric.IsoSceneBuilder
import com.planruler.isometric.IsoSceneStyle
import com.planruler.isometric.IsoSelection
import com.planruler.isometric.IsoStroke
import com.planruler.isometric.IsoText
import com.planruler.isometric.IsoTextAlign
import com.planruler.isometric.IsoWeight
import com.planruler.isometric.P2
import com.planruler.isometric.Rect2
import com.planruler.isometric.RunPlan
import com.planruler.isometric.Vec3
import com.planruler.isometric.toVec
import com.planruler.model.DocPoint
import com.planruler.model.IsoGridStyle
import com.planruler.model.IsoNode
import com.planruler.model.IsoPipeId
import com.planruler.model.IsometricSheet
import com.planruler.model.ScreenPoint
import com.planruler.model.ViewportState
import com.planruler.model.ViewportTransform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round

internal const val ISO_MIN_ZOOM = 0.002
internal const val ISO_MAX_ZOOM = 20.0
private const val EMPTY_FIELD_MM = 3_200.0

/**
 * The isometric canvas reuses the plan viewport maths: document coordinates are drawing
 * millimetres with Y flipped, zoom is screen pixels per drawing millimetre.
 */
internal fun isoTransform(width: Double, height: Double, viewport: ViewportState) =
    ViewportTransform(width, height, viewport, minZoom = ISO_MIN_ZOOM, maxZoom = ISO_MAX_ZOOM)

internal fun ViewportTransform.toDrawing(offset: Offset): P2 =
    screenToDocument(ScreenPoint(offset.x.toDouble(), offset.y.toDouble())).let { P2(it.x, -it.y) }

internal fun ViewportTransform.toScreen(point: P2): Offset =
    documentToScreen(DocPoint(point.x, -point.y)).let { Offset(it.x.toFloat(), it.y.toFloat()) }

/** Keep the chosen origin and pending tip visible, leaving room for the editable measurement. */
internal fun isoRevealRun(plan: RunPlan, projection: IsoProjection, size: IntSize, view: ViewportState): ViewportState {
    val a = projection.project(plan.start)
    val b = projection.project(plan.end)
    val width = size.width.coerceAtLeast(1).toDouble()
    val height = size.height.coerceAtLeast(1).toDouble()
    val zoom = minOf(view.zoom, width * .72 / max(1.0, kotlin.math.abs(b.x - a.x)),
        height * .60 / max(1.0, kotlin.math.abs(b.y - a.y))).coerceIn(ISO_MIN_ZOOM, ISO_MAX_ZOOM)
    fun reveal(center: Double, first: Double, second: Double, span: Double): Double {
        val margin = span / (2 * zoom)
        val low = maxOf(first, second) - margin
        val high = minOf(first, second) + margin
        return if (low <= high) center.coerceIn(low, high) else (first + second) / 2.0
    }
    return ViewportState(zoom, reveal(view.centerX, a.x, b.x, width * .76),
        reveal(view.centerY, -a.y, -b.y, height * .64))
}

/** Fits the drawn network into the view, or shows a 3.2 m field around the origin when empty. */
internal fun isoFitViewport(sheet: IsometricSheet, size: IntSize): ViewportState {
    val width = size.width.coerceAtLeast(1).toDouble()
    val height = size.height.coerceAtLeast(1).toDouble()
    val projection = IsoProjection.of(sheet.projection)
    val bounds = Rect2.around(sheet.nodes.map { projection.project(it.position) })
    if (bounds == null) {
        return ViewportState((min(width, height) / EMPTY_FIELD_MM).coerceIn(ISO_MIN_ZOOM, ISO_MAX_ZOOM), 0.0, 0.0)
    }
    // Annotations sit outside the pipes; leave a generous frame for them.
    val spanX = max(bounds.width, 500.0)
    val spanY = max(bounds.height, 500.0)
    val zoom = (min(width / spanX, height / spanY) * 0.6).coerceIn(ISO_MIN_ZOOM, ISO_MAX_ZOOM)
    val center = bounds.center
    return ViewportState(zoom, center.x, -center.y)
}

/** The A or B circle at a pipe end; [offset] is from the node, in dp with y down. */
private class EndBadge(val node: IsoNode, val offset: Offset, val radiusDp: Float)

/** One place for size and position, so that the annotation layout avoids exactly what is painted. */
private fun endBadges(sheet: IsometricSheet, pipeId: IsoPipeId?, choosingEnd: Boolean): List<EndBadge> {
    val pipe = sheet.pipes.firstOrNull { it.id == pipeId } ?: return emptyList()
    return listOf(pipe.from, pipe.to).mapIndexedNotNull { index, id ->
        val node = sheet.nodes.firstOrNull { it.id == id } ?: return@mapIndexedNotNull null
        // Place labels outside the fitting so its outline remains visible.
        val outside = !choosingEnd || node.fitting != null
        EndBadge(node, if (outside) Offset(if (index == 0) -17f else 17f, -16f) else Offset.Zero, if (outside) 9f else 12f)
    }
}

@Composable
internal fun IsometricCanvas(
    sheet: IsometricSheet,
    grid: GridSpec,
    panOnly: Boolean,
    showAxes: Boolean,
    viewport: ViewportState,
    selection: IsoSelection,
    preview: RunPlan?,
    chainStart: Vec3?,
    selectedStart: Boolean?,
    cutPipeId: IsoPipeId?,
    branchPosition: Vec3?,
    onDimension: ((IsoPipeId) -> Unit)?,
    labeler: IsoLabeler,
    description: String,
    onSize: (IntSize) -> Unit,
    onViewport: (ViewportState) -> Unit,
    onNavigationEnd: (ViewportState) -> Unit,
    canLongPress: (P2) -> Boolean,
    onTap: (P2, Boolean) -> Unit,
    onLongPress: (P2) -> Unit,
    onDragStart: (P2) -> Boolean,
    onDrag: (P2) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    movingSheet: IsometricSheet? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val dimens = LocalPlanRulerDimens.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    // Live inside a gesture, synchronised after outside changes (fit, sheet switch).
    val gestureViewport = remember(sheet.id) { mutableStateOf(viewport) }
    SideEffect { gestureViewport.value = viewport }
    val tap by rememberUpdatedState(onTap)
    val editDimension by rememberUpdatedState(onDimension)
    val longPress by rememberUpdatedState(onLongPress)
    val dragStart by rememberUpdatedState(onDragStart)
    val drag by rememberUpdatedState(onDrag)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val dragCancel by rememberUpdatedState(onDragCancel)
    val viewportChanged by rememberUpdatedState(onViewport)
    val saveView by rememberUpdatedState(onNavigationEnd)

    fun live() = isoTransform(size.width.toDouble(), size.height.toDouble(), gestureViewport.value)

    // Annotations are laid out for zoom steps of 25 % and off the main thread: panning and
    // pinching between steps redraw the last layout scaled, so gestures stay smooth on large
    // schemes. The rubber band is cheap and follows the finger every frame.
    val zoom = viewport.zoom.coerceIn(ISO_MIN_ZOOM, ISO_MAX_ZOOM)
    val layoutZoom = remember(zoom) { LAYOUT_ZOOM_STEP.pow(round(ln(zoom) / ln(LAYOUT_ZOOM_STEP))) }
    val textPx = with(density) { 11.sp.toPx() }.toDouble()
    val style = remember(layoutZoom, textPx) { IsoSceneStyle.forScreen(pxPerMm = layoutZoom, textPx = textPx) }
    val dpMm = density.density / layoutZoom
    val markers = remember(sheet, cutPipeId, selectedStart != null, dpMm) {
        val projection = IsoProjection.of(sheet.projection)
        endBadges(sheet, cutPipeId, selectedStart != null).map {
            // Up to one zoom step the circle is relatively larger than at the layout zoom.
            IsoMarker(projection.project(it.node.position) + P2(it.offset.x * dpMm, -it.offset.y * dpMm), (it.radiusDp + 1f) * dpMm * LAYOUT_ZOOM_STEP)
        }
    }
    val scene by produceState<IsoScene?>(null, sheet, style, labeler, selection, markers) {
        value = withContext(Dispatchers.Default) { IsoSceneBuilder.build(sheet, style, labeler, selection, markers = markers) }
    }
    val rubberBand = remember(sheet, preview, style, labeler) {
        preview?.let { IsoSceneBuilder.preview(sheet, it, style, labeler) }
    }
    // Only cheap pipe geometry follows a node gesture; annotations are laid out after release.
    val movingScene = remember(movingSheet, style, selection, labeler) {
        movingSheet?.let {
            IsoSceneBuilder.build(it.copy(showDimensions = false, showElevations = false, showSystemCodes = false, showTakeouts = false), style, labeler, selection)
        }
    }

    Canvas(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .testTag("isometric-canvas")
            .semantics { contentDescription = description }
            .onSizeChanged { size = it; onSize(it) }
            .canvasGestures(
                key = sheet.id to panOnly,
                dragSlopPx = with(density) { dimens.dragSlop.toPx() },
                longPressMs = 480L,
                canLongPress = { !panOnly && canLongPress(live().toDrawing(it)) },
                onNavigationEnd = { saveView(gestureViewport.value) },
                doubleTapMs = dimens.doubleTapWindowMs,
                onTap = { offset, double ->
                    val point = live().toDrawing(offset)
                    val edit = editDimension
                    val target = if (edit == null) null else scene?.texts?.asSequence()
                        ?.filter { it.role == IsoRole.DIMENSION && it.pipeId != null }
                        ?.filter { dimension ->
                            val angle = Math.toRadians(dimension.angleDeg)
                            val along = P2(kotlin.math.cos(angle), kotlin.math.sin(angle))
                            val delta = point - dimension.anchor
                            val halfWidth = dimension.heightMm * maxOf(1.1, dimension.text.length * .46)
                            kotlin.math.abs(delta.dot(along)) <= halfWidth &&
                                kotlin.math.abs(delta.dot(along.perpendicular())) <= dimension.heightMm * .88
                        }?.minByOrNull { it.anchor.distanceTo(point) }?.pipeId
                    if (target != null && edit != null) edit(target) else tap(point, double)
                },
                onLongPress = { offset -> longPress(live().toDrawing(offset)) },
                onDragStart = { offset -> dragStart(live().toDrawing(offset)) },
                onDrag = { offset -> drag(live().toDrawing(offset)) },
                onDragEnd = { dragEnd() },
                onDragCancel = { dragCancel() },
                onTransform = { centroid, pan, zoom ->
                    if (size.width > 0) {
                        val zoomed = live().zoomAt(zoom.toDouble(), ScreenPoint(centroid.x.toDouble(), centroid.y.toDouble()))
                        val next = isoTransform(size.width.toDouble(), size.height.toDouble(), zoomed)
                            .panBy(pan.x.toDouble(), pan.y.toDouble())
                        gestureViewport.value = next
                        viewportChanged(next)
                    }
                },
                onPan = { pan ->
                    if (size.width > 0) {
                        val next = live().panBy(pan.x.toDouble(), pan.y.toDouble())
                        gestureViewport.value = next
                        viewportChanged(next)
                    }
                },
            ),
    ) {
        drawRect(PAPER)
        val transform = isoTransform(this.size.width.toDouble(), this.size.height.toDouble(), viewport)
        val axes = IsoProjection.of(sheet.projection)
        val anchor = chainStart ?: preview?.start
        val floor = if (sheet.projection == com.planruler.model.IsoProjectionStyle.ISOMETRIC)
            axes.ez * sheet.workingLevelMm else P2.ZERO
        val shifted = anchor?.let { axes.project(it) - floor } ?: P2.ZERO
        val phase = if (sheet.gridStyle == IsoGridStyle.ISOMETRIC)
            floor + shifted - IsoGrid.nearestNode(axes, shifted, grid.minorStepMm) else P2.ZERO
        drawGrid(sheet, transform, grid, phase)
        if (showAxes && !panOnly && anchor != null) {
            val origin = transform.toScreen(axes.project(anchor))
            val reach = max(size.width, size.height) * 1.5f
            val dashed = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
            listOf(axes.ex, axes.ey, axes.ez).forEach { line ->
                val dir = Offset(line.x.toFloat(), -line.y.toFloat())
                val active = preview?.direction?.screen?.let { kotlin.math.abs(it.cross(line)) < 1e-6 } == true
                val color = if (active) Color(0xC800855E) else Color(0x852161BC)
                drawLine(color, origin - dir * reach, origin + dir * reach,
                    if (active) 1.6.dp.toPx() else 1.dp.toPx(), pathEffect = dashed)
            }
        }
        drawPipeBodies(movingSheet ?: sheet, transform, selection, zoom)
        preview?.let { plan ->
            val projection = IsoProjection.of(sheet.projection)
            val a = transform.toScreen(projection.project(plan.start))
            val b = transform.toScreen(projection.project(plan.end))
            val joined = plan.joinNodeId != null || plan.joinPipeId != null
            val ink = if (joined) Color(0xFF008457) else Color(0xFF007F9A)
            drawLine(ink.copy(alpha = .78f), a, b, 13.dp.toPx(), cap = StrokeCap.Round)
            drawLine(Color(0xFFD2F6FA), a, b, 10.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(ink, 8.dp.toPx(), b, style = Stroke(2.dp.toPx()))
            if (joined) drawCircle(ink.copy(alpha = .22f), 16.dp.toPx(), b)
        }
        listOfNotNull(movingScene ?: scene, rubberBand).forEach { layer ->
            layer.strokes.filter { it.role != IsoRole.PIPE && it.role != IsoRole.FITTING }.forEach { stroke -> drawIsoStroke(stroke, transform) }
            layer.dots.filter { it.role != IsoRole.FITTING }.forEach { dot ->
                val center = transform.toScreen(dot.center)
                val radius = (dot.radiusMm * zoom).toFloat().coerceAtLeast(2.dp.toPx())
                if (dot.filled) {
                    drawCircle(Color(dot.colorArgb), radius, center)
                } else {
                    drawCircle(PAPER, radius, center)
                    drawCircle(Color(dot.colorArgb), radius, center, style = Stroke(1.5.dp.toPx()))
                }
            }
            drawIsoTexts(layer.texts, transform, zoom)
        }
        val projection = IsoProjection.of(sheet.projection)
        if (cutPipeId != null) {
            val badges = endBadges(sheet, cutPipeId, selectedStart != null)
            if (badges.isNotEmpty()) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                    isFakeBoldText = true
                }
                badges.forEachIndexed { index, badge ->
                    val p = transform.toScreen(projection.project(badge.node.position)) + badge.offset * this.density
                    val active = (index == 0) == selectedStart
                    val ink = Color(0xFF0057D9)
                    val radius = badge.radiusDp.dp.toPx()
                    paint.textSize = (if (badge.radiusDp > 10f) 12.dp else 10.dp).toPx()
                    drawCircle(if (active) ink else Color.White, radius, p)
                    drawCircle(ink, radius, p, style = Stroke(1.5.dp.toPx()))
                    paint.color = if (active) android.graphics.Color.WHITE else 0xFF0057D9.toInt()
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawText(if (index == 0) "A" else "B", p.x, p.y - (paint.ascent() + paint.descent()) / 2, paint)
                    }
                }
            }
            branchPosition?.let { anchor ->
                val p = transform.toScreen(projection.project(anchor))
                drawCircle(Color.White, 6.dp.toPx(), p)
                drawCircle(Color(0xFF007D60), 5.dp.toPx(), p, style = Stroke(2.dp.toPx()))
            }
        }
        (movingSheet ?: sheet).nodes.filter { it.id in selection.nodeIds }.forEach { node ->
            val point = transform.toScreen(projection.project(node.position))
            drawCircle(PAPER, 4.dp.toPx(), point)
            drawCircle(Color(0xFF246B8E), 4.dp.toPx(), point, style = Stroke(1.5.dp.toPx()))
        }
        if (sheet.nodes.isEmpty() && chainStart == null) {
            val origin = transform.toScreen(projection.project(Vec3(0.0, 0.0, sheet.workingLevelMm)))
            listOf(projection.ex, projection.ey, projection.ez).forEach { axis ->
                val end = origin + Offset(axis.x.toFloat(), -axis.y.toFloat()) * 28.dp.toPx()
                drawLine(Color(0xFF5F849B), origin, end, 2.dp.toPx(), cap = StrokeCap.Round)
            }
            drawCircle(Color(0xFF246B8E), 4.dp.toPx(), origin)
        }
        chainStart?.let { start ->
            val point = transform.toScreen(IsoProjection.of(sheet.projection).project(start))
            if (sheet.nodes.any { it.fitting != null && it.position.toVec() == start }) {
                drawCircle(Color(0xFF007D60), 16.dp.toPx(), point, style = Stroke(1.5.dp.toPx()))
                drawCircle(Color(0xFF007D60), 2.dp.toPx(), point)
            } else {
                drawCircle(Color(0x33008A60), 15.dp.toPx(), point)
                drawCircle(Color.White, 8.dp.toPx(), point)
                drawCircle(Color(0xFF007D60), 8.dp.toPx(), point, style = Stroke(2.5.dp.toPx()))
                drawCircle(Color(0xFF007D60), 3.dp.toPx(), point)
            }
        }
    }
}

private const val LAYOUT_ZOOM_STEP = 1.25

private val PAPER = Color(0xFFFFFFFF)
private val GRID_MINOR = Color(0xFFD9E7FF)
private val GRID_MAJOR = Color(0xFFB5D0FF)

private fun DrawScope.drawGrid(sheet: IsometricSheet, transform: ViewportTransform, spec: GridSpec, phase: P2) {
    if (sheet.gridStyle == IsoGridStyle.NONE) return
    val projection = IsoProjection.of(sheet.projection)
    val corners = listOf(
        transform.toDrawing(Offset.Zero),
        transform.toDrawing(Offset(size.width, 0f)),
        transform.toDrawing(Offset(0f, size.height)),
        transform.toDrawing(Offset(size.width, size.height)),
    )
    val bounds = Rect2.around(corners.map { it - phase }) ?: return
    val lines = if (sheet.gridStyle == IsoGridStyle.SQUARE) IsoGrid.squareLines(bounds, spec)
        else IsoGrid.lines(projection, bounds, spec)
    lines.forEach { line ->
        drawLine(
            if (line.major) GRID_MAJOR else GRID_MINOR,
            transform.toScreen(line.start + phase),
            transform.toScreen(line.end + phase),
            strokeWidth = if (line.major) 0.8.dp.toPx() else 0.45.dp.toPx(),
        )
    }
}

private fun DrawScope.weightPx(weight: IsoWeight): Float = when (weight) {
    IsoWeight.THICK -> 3.dp.toPx()
    IsoWeight.MEDIUM -> 1.6.dp.toPx()
    IsoWeight.THIN -> 1.dp.toPx()
}

private fun DrawScope.drawIsoStroke(stroke: IsoStroke, transform: ViewportTransform) {
    if (stroke.points.size < 2) return
    val color = Color(stroke.colorArgb)
    val width = weightPx(stroke.weight)
    val effect = if (stroke.dashed) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())) else null
    val points = stroke.points.map(transform::toScreen)
    if (points.size == 2 && !stroke.closed && !stroke.filled) {
        drawLine(color, points[0], points[1], strokeWidth = width, cap = StrokeCap.Round, pathEffect = effect)
        return
    }
    val path = Path().apply {
        moveTo(points[0].x, points[0].y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
        if (stroke.closed || stroke.filled) close()
    }
    if (stroke.filled) drawPath(path, color)
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, pathEffect = effect))
}

/** Text anchored at mid cap height and rotated counter-clockwise in drawing space. */
private fun DrawScope.drawIsoTexts(texts: List<IsoText>, transform: ViewportTransform, zoom: Double) {
    if (texts.isEmpty()) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    drawIntoCanvas { canvas ->
        texts.forEach { text ->
            val anchor = transform.toScreen(text.anchor)
            val capHeight = (text.heightMm * zoom).toFloat()
            if (capHeight < 4f) return@forEach
            paint.color = text.colorArgb.toInt()
            paint.textSize = capHeight * 1.35f
            paint.textAlign = when (text.align) {
                IsoTextAlign.START -> Paint.Align.LEFT
                IsoTextAlign.CENTER -> Paint.Align.CENTER
                IsoTextAlign.END -> Paint.Align.RIGHT
            }
            canvas.nativeCanvas.save()
            // Screen Y points down, so a counter-clockwise drawing angle is a negative rotation.
            canvas.nativeCanvas.rotate(-text.angleDeg.toFloat(), anchor.x, anchor.y)
            canvas.nativeCanvas.drawText(text.text, anchor.x, anchor.y + capHeight / 2f, paint)
            canvas.nativeCanvas.restore()
        }
    }
}
