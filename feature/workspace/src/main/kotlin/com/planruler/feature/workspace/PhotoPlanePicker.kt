package com.planruler.feature.workspace

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.planruler.document.api.RenderedPage
import com.planruler.model.DocPoint
import com.planruler.planscale.PhotoSegment

/** Side margin that keeps the corner points out of the strip where Android starts its Back gesture. */
internal val PhotoSideMargin = 30.dp
internal val PhotoTopMargin = 15.dp
private val HandleReach = 30.dp

private fun Density.photoBounds(w: Float, h: Float, page: RenderedPage): Rect {
    val factor = minOf(
        (w - PhotoSideMargin.toPx() * 2) / page.pixelWidth, (h - PhotoTopMargin.toPx() * 2) / page.pixelHeight,
    ).coerceAtLeast(.0001f)
    val dx = page.pixelWidth * factor / 2
    val dy = page.pixelHeight * factor / 2
    return Rect(w / 2 - dx, h / 2 - dy, w / 2 + dx, h / 2 + dy)
}

private fun Rect.screen(p: DocPoint) = Offset(left + p.x.toFloat() * width, top + p.y.toFloat() * height)
private fun Rect.photo(p: Offset) = DocPoint(
    ((p.x - left) / width).toDouble().coerceIn(0.0, 1.0),
    ((p.y - top) / height).toDouble().coerceIn(0.0, 1.0),
)

@Composable
internal fun PhotoPlanePicker(
    page: RenderedPage,
    points: List<DocPoint>,
    plane: PhotoPlane?,
    onChange: (List<DocPoint>) -> Unit,
    enabled: Boolean,
    dimensions: List<PhotoSegment> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val image = remember(page) {
        Bitmap.createBitmap(page.argb, page.pixelWidth, page.pixelHeight, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    val current by rememberUpdatedState(points)
    val update by rememberUpdatedState(onChange)
    var active by remember { mutableIntStateOf(-1) }
    val blue = if (plane == null) Color(0xFFF54A34) else Color(0xFF1262F4)
    val density = LocalDensity.current
    // A drag that begins on a corner point moves the point, also next to the screen edge. Android
    // honours up to 200 dp of such areas on each side, which is enough for the points.
    val ownGestures = points.indices.fold(modifier) { all, i ->
        all.systemGestureExclusion { area ->
            with(density) {
                val at = photoBounds(area.size.width.toFloat(), area.size.height.toFloat(), page).screen(points[i])
                val reach = HandleReach.toPx()
                val margin = PhotoSideMargin.toPx()
                Rect(at.x - reach - margin, at.y - reach, at.x + reach + margin, at.y + reach)
            }
        }
    }
    Canvas(
        ownGestures.clip(MaterialTheme.shapes.medium).background(Color(0xFF1B263B)).testTag("plane-corners")
            .pointerInput(page, enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val bounds = photoBounds(size.width.toFloat(), size.height.toFloat(), page)
                    val down = awaitFirstDown()
                    val start = current
                    val index = start.indices.minBy { (bounds.screen(start[it]) - down.position).getDistanceSquared() }
                    val handle = bounds.screen(start[index])
                    val near = (handle - down.position).getDistance() <= HandleReach.toPx()
                    if (!near && !bounds.contains(down.position)) return@awaitEachGesture
                    val correction = if (near) handle - down.position else Offset.Zero
                    fun move(position: Offset) {
                        update(start.toMutableList().also { it[index] = bounds.photo(position + correction) })
                    }
                    down.consume()
                    active = index
                    if (!near) move(down.position)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            move(change.position)
                            change.consume()
                        }
                    } finally {
                        active = -1
                    }
                }
            },
    ) {
        val bounds = photoBounds(size.width, size.height, page)
        val fit = bounds.width / image.width
        withTransform({
            translate(bounds.left, bounds.top)
            scale(fit, fit, Offset.Zero)
        }) { drawImage(image) }
        if (plane != null) {
            for (i in 1..3) {
                val k = i / 4.0
                drawLine(blue.copy(alpha = .60f), bounds.screen(plane.sample(k, 0.0)), bounds.screen(plane.sample(k, 1.0)), 1.dp.toPx())
                drawLine(blue.copy(alpha = .60f), bounds.screen(plane.sample(0.0, k)), bounds.screen(plane.sample(1.0, k)), 1.dp.toPx())
            }
        }
        val green = Color(0xFF00A651)
        for (d in dimensions) {
            val from = bounds.screen(d.from)
            val to = bounds.screen(d.to)
            drawLine(Color.White, from, to, 5.dp.toPx())
            drawLine(green, from, to, 3.dp.toPx())
            drawCircle(green, 3.5.dp.toPx(), from)
            drawCircle(green, 3.5.dp.toPx(), to)
        }
        val markers = points.map(bounds::screen)
        markers.forEachIndexed { i, p ->
            val q = markers[(i + 1) % 4]
            drawLine(Color.White.copy(alpha = .8f), p, q, 3.5.dp.toPx())
            drawLine(blue, p, q, 2.dp.toPx())
        }
        markers.forEachIndexed { i, p ->
            drawCircle(Color.White, 10.dp.toPx(), p)
            drawCircle(blue, 8.dp.toPx(), p)
            drawCircle(if (active == i) Color.Yellow else Color.White, 3.dp.toPx(), p)
        }
        if (active in markers.indices) {
            val p = markers[active]
            val radius = minOf(56.dp.toPx(), size.minDimension * .28f)
            val pad = radius + 8.dp.toPx()
            val centre = Offset(if (p.x > size.width / 2) pad else size.width - pad, pad)
            val zoom = fit * 5
            val pixel = (p - bounds.topLeft) / fit
            val lens = Path().apply { addOval(Rect(centre, radius)) }
            drawCircle(Color.White, radius + 2.dp.toPx(), centre)
            clipPath(lens) {
                drawCircle(Color(0xFF1B263B), radius, centre)
                withTransform({
                    translate(centre.x - pixel.x * zoom, centre.y - pixel.y * zoom)
                    scale(zoom, zoom, Offset.Zero)
                }) { drawImage(image) }
                val accent = Color(0xFFF85010)
                drawLine(accent, centre - Offset(radius, 0f), centre + Offset(radius, 0f), 1.dp.toPx())
                drawLine(accent, centre - Offset(0f, radius), centre + Offset(0f, radius), 1.dp.toPx())
            }
        }
    }
}
