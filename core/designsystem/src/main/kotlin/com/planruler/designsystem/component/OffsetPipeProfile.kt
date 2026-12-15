package com.planruler.designsystem.component

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** Side view of the two elbows. Stroke and sockets have a minimum visual size.
 * The number is the computed cut supplied by the caller, never a distance read from the sketch. */
@Composable
fun OffsetPipeProfile(
    modifier: Modifier,
    angleDeg: Double,
    diameterMm: Double?,
    cutFraction: Double?,
    cutText: String?,
    description: String,
    down: Boolean = false,
) {
    val surface = MaterialTheme.colorScheme.surface
    val night = surface.luminance() < .4f
    val ink = if (night) Color(0xFFD5E2F6) else Color(0xFF203B58)
    val edge = if (night) Color(0xFF95CAFF) else Color(0xFF0952C8)
    val metal = if (night) Color(0xFF3B526B) else Color(0xFFDFE8F0)
    val bore = if (night) Color(0xFF243548) else Color.White
    val insert = if (night) Color(0xFF15487E) else Color(0xFFD6EBFF)
    val mark = if (night) Color(0xFFFFB774) else Color(0xFFCE4705)
    Canvas(modifier.semantics { contentDescription = description }) {
        val dp = 1.dp.toPx()
        val w = size.width
        val h = size.height
        if (w < 40 * dp || h < 12 * dp || angleDeg !in 1.0..90.0) return@Canvas
        val radians = Math.toRadians(angleDeg)
        val c = cos(radians).toFloat()
        val s = sin(radians).toFloat()
        val sign = if (down) 1f else -1f
        val u = Offset(c, sign * s)
        val n = Offset(-s, sign * c)
        val x = Offset(1f, 0f)
        val dia = minOf((19f + (diameterMm ?: 40.0).toFloat() * .08f).coerceAtMost(32f) * dp, w * .105f, h * .20f)
        val border = min(1.65f * dp, dia * .14f)
        val inset = min(w * .09f, 9f * dp + .33f * dia)
        val span = w - 2 * inset
        val rise = h - 2 * min(h * .20f, dia * .7f + 12f * dp)
        val distance = min(rise / s, span * .60f / c.coerceAtLeast(.001f))
        val mid = center
        val a = mid - u * (distance * .5f)
        val b = mid + u * (distance * .5f)
        val left = Offset(inset, a.y)
        val right = Offset(w - inset, b.y)
        val foot = (a.x - inset).coerceAtLeast(0f)
        val tanHalf = tan(radians * .5).toFloat()
        val trim = minOf(dia * 1.30f * tanHalf, foot * .68f, distance * .27f)
        // Circular fillet with both tangents parallel to their neighbouring pipes.
        val control = 4f / 3f * tan(radians * .25).toFloat() * trim / tanHalf
        val arcStart = a - x * trim
        val arcEnd = b + x * trim
        val elbow = Path().apply {
            moveTo(left.x, left.y)
            lineTo(arcStart.x, arcStart.y)
            fun curve(p: Offset, v: Offset, q: Offset, t: Offset) {
                val p1 = p + v * control
                val p2 = q - t * control
                cubicTo(p1.x, p1.y, p2.x, p2.y, q.x, q.y)
            }
            curve(arcStart, x, a + u * trim, u)
            val second = b - u * trim
            lineTo(second.x, second.y)
            curve(second, u, arcEnd, x)
            lineTo(right.x, right.y)
        }
        // Closed section with a visible wall. Butt ends leave room for the annular mouths.
        drawPath(elbow, ink, style = Stroke(dia + border * 2))
        drawPath(elbow, metal, style = Stroke(dia))
        drawPath(elbow, bore, style = Stroke(dia * .72f))
        for (p in listOf(left, right)) {
            fun rim(f: Float, color: Color) {
                val d = dia * f
                drawOval(color, topLeft = p - Offset(d * .21f, d / 2), size = Size(d * .42f, d))
            }
            rim(1f + 2 * border / dia, ink)
            rim(.98f, metal)
            rim(.72f, ink)
            rim(.55f, if (night) Color(0xFF142232) else Color(0xFF456079))
        }
        val transverse = Offset(0f, dia * .54f)
        listOf(arcStart, arcEnd).forEach { p ->
            drawLine(ink, p - transverse, p + transverse, border)
        }
        if (cutText == null || cutFraction == null || cutFraction !in 0.0..1.0) return@Canvas
        val allowance = maxOf(trim + min(dia * .14f, distance * .04f),
            distance * (1.0 - cutFraction).toFloat() / 2f).coerceAtMost(distance * .46f)
        val p = a + u * allowance
        val q = b - u * allowance
        drawLine(edge, p, q, dia + 2 * border)
        drawLine(insert, p, q, dia - .45f * border)
        drawLine(bore, p, q, dia * .66f)
        val tick = n * (dia * .77f)
        val markWidth = min(2.6f * dp, (q - p).getDistance() * .20f)
        for (end in listOf(p, q)) drawLine(mark, end - tick, end + tick, markWidth)
        if (h < 94f * dp || w < 140f * dp) return@Canvas

        // The dimension starts and ends on the two saw marks, not on the elbow axes.
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = min(15.sp.toPx(), min(w / 19, h * .102f))
            textAlign = Paint.Align.CENTER
            color = edge.toArgb()
            isFakeBoldText = true
        }
        val textW = paint.measureText(cutText) + 10f * dp
        val textH = paint.descent() - paint.ascent() + 5f * dp
        val shift = dia * .58f + textH * .77f
        val dim1 = p + n * shift
        val dim2 = q + n * shift
        val dimMid = mid + n * shift
        val half = (q - p).getDistance() * .5f
        val line = 1.25f * dp
        fun caption(pos: Offset, rotation: Float) {
            rotate(rotation, pos) {
                drawRoundRect(surface, pos - Offset(textW / 2, textH / 2), Size(textW, textH), CornerRadius(4 * dp))
                drawContext.canvas.nativeCanvas.drawText(cutText, pos.x, pos.y - (paint.ascent() + paint.descent()) * .5f, paint)
            }
        }
        val flat = angleDeg >= 68.0
        if (dim1.x < 3 * dp || dim2.x < 3 * dp || minOf(dim1.y, dim2.y, h - dim1.y, h - dim2.y) < 4 * dp) return@Canvas
        for (e in listOf(p, q)) drawLine(edge, e + tick, e + n * (shift + 3 * dp), line)
        drawLine(edge, dim1, dim2, line)
        fun arrow(tip: Offset, direction: Offset) {
            val base = tip + direction * min(6 * dp, half * .4f)
            drawLine(edge, tip, base - n * (2.6f * dp), line)
            drawLine(edge, tip, base + n * (2.6f * dp), line)
        }
        arrow(dim1, u)
        arrow(dim2, -u)
        if (flat && dimMid.x > textW + 6 * dp && half > textH / 2) {
            caption(dimMid - x * (textW * .5f + 3 * dp), 0f)
        } else if (half > textW * .5f + 8 * dp) {
            caption(dimMid, angleDeg.toFloat() * sign)
        }
    }
}
