package com.planruler.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.atan2

enum class PipeGlyph { PIPE, ELBOW45, ELBOW90, TEE, REDUCER, FLANGE }

/** Shared full-contour illustration for catalog cards and drawing tools. */
@Composable
fun PipeIllustration(modifier: Modifier = Modifier, color: Color = Color(0xFF9CCEFF), glyph: PipeGlyph = PipeGlyph.PIPE, wallRatio: Float = .16f) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val a = Offset(w * .15f, h * .72f)
        val b = Offset(w * .85f, h * .28f)
        val thickness = size.minDimension * .28f
        if (glyph == PipeGlyph.FLANGE) {
            val radius = size.minDimension * .4f
            drawCircle(color, radius, center)
            drawCircle(Color(0xFF0057FF), radius, center, style = Stroke(1.dp.toPx()))
            drawCircle(Color(0xFF244970), radius * .42f, center)
            repeat(4) { i ->
                rotate(i * 90f, center) { drawCircle(Color(0xFF244970), radius * .12f, center + Offset(0f, radius * .72f)) }
            }
        } else {
            val path = Path().apply {
                moveTo(a.x, a.y)
                when (glyph) {
                    PipeGlyph.ELBOW45 -> { lineTo(w * .45f, h * .53f); quadraticBezierTo(w * .6f, h * .44f, w * .6f, h * .2f) }
                    PipeGlyph.ELBOW90 -> { lineTo(w * .43f, h * .55f); quadraticBezierTo(w * .65f, h * .42f, w * .48f, h * .18f) }
                    else -> lineTo(b.x, b.y)
                }
            }
            drawPipeContour(path, thickness, color, a, b)
            if (glyph == PipeGlyph.TEE) {
                val branch = Path().apply { moveTo(w * .5f, h * .51f); lineTo(w * .5f, h * .12f) }
                drawPipeContour(branch, thickness * .8f, color, Offset(w * .5f, h * .5f), Offset(w * .5f, h * .12f))
                drawPipeMouth(Offset(w * .5f, h * .12f), Offset(0f,-1f), thickness * .8f, color)
            }
            drawPipeMouth(a, a - b, thickness, color, wallRatio)
            if (glyph == PipeGlyph.PIPE || glyph == PipeGlyph.REDUCER || glyph == PipeGlyph.TEE)
                drawPipeMouth(b, b - a, if (glyph == PipeGlyph.REDUCER) thickness * .7f else thickness, color, wallRatio)
        }
    }
}

fun DrawScope.drawPipeContour(path: Path, width: Float, color: Color, start: Offset, end: Offset, outline: Boolean = true) {
    val line = Color(0xFF0057FF)
    if (outline) drawPath(path, line, style = Stroke(width + 2.dp.toPx(), cap = StrokeCap.Round))
    val v = end - start
    val len = v.getDistance().coerceAtLeast(1f)
    val n = Offset(-v.y / len, v.x / len) * (width / 2)
    drawPath(path, Brush.linearGradient(listOf(color, lerp(color, Color.White, if (color.luminance() < .2f) .3f else .9f), color), start - n, start + n),
        style = Stroke(width, cap = StrokeCap.Round))
}

fun DrawScope.drawPipeMouth(point: Offset, direction: Offset, diameter: Float, color: Color, wallRatio: Float = .16f) {
    val angle = Math.toDegrees(atan2(direction.y.toDouble(), direction.x.toDouble())).toFloat()
    rotate(angle, point) {
        val extent = Size(diameter * .48f, diameter)
        val top = point - Offset(extent.width / 2, extent.height / 2)
        drawOval(color, top, extent)
        drawOval(Color(0xFF0057FF), top, extent, style = Stroke(1.dp.toPx()))
        val inner = (1f - wallRatio.coerceIn(.04f,.45f) * 2)
        val hole = Size(extent.width * inner, extent.height * inner)
        drawOval(Color(0xFF244970), point - Offset(hole.width / 2, hole.height / 2), hole)
    }
}
