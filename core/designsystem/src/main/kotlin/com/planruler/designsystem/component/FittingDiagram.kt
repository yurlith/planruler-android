package com.planruler.designsystem.component

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Sectional key to the adjacent dimension table. The symbol positions are schematic. */
@Composable
internal fun FittingDiagram(
    kind: String,
    angle: Double?,
    diameters: List<Double>,
    dimensions: Map<String, Double>,
    modifier: Modifier = Modifier,
    connection: String? = null,
    formatNumber: (Double) -> String = { it.toString().removeSuffix(".0") },
) {
    DiagramCanvas(modifier) { colors ->
        val view = FittingSection(this, colors, diameters, dimensions, connection, formatNumber)
        when (kind) {
            "ELBOW" -> view.elbow(angle)
            "TEE" -> view.tee()
            "FLANGE" -> view.flange()
            "COUPLING", "REDUCER" -> view.straight()
        }
    }
}

@Composable
internal fun FlangeFace(
    dimensions: Map<String, Double>,
    holes: String?,
    modifier: Modifier = Modifier,
    blind: Boolean = false,
) {
    DiagramCanvas(modifier) { colors ->
        val view = FittingSection(this, colors, emptyList(), dimensions, null) { it.toString().removeSuffix(".0") }
        view.face(holes, blind)
    }
}

@Composable
private fun DiagramCanvas(modifier: Modifier, draw: DrawScope.(ColorScheme) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Canvas(modifier) {
        val unit = minOf(size.width / 264f, size.height / 164f)
        if (unit <= 0f) return@Canvas
        val origin = center - Offset(132f, 82f) * unit
        withTransform({
            translate(origin.x, origin.y)
            scale(unit, unit, Offset.Zero)
        }) { draw(colors) }
    }
}

private val holePattern = Regex("""^\s*(\d+)\s*[×xX]\s*[Øø⌀]?\s*(\d+(?:[.,]\d+)?)\s*$""")

private class FittingSection(
    scope: DrawScope,
    colors: ColorScheme,
    private val ports: List<Double>,
    private val dims: Map<String, Double>,
    private val connection: String?,
    private val number: (Double) -> String,
) : DrawScope by scope {
    private val spigot = connection?.endsWith("SPIGOT") == true
    private val dark = colors.surface.luminance() < .4f
    private val edge = colors.primary
    private val wall = colors.primaryContainer
    private val bore = colors.surface
    private val ink = colors.onSurface
    private val mark = if (dark) Color(0xFFFFB774) else Color(0xFFB74100)
    private val dash = PathEffect.dashPathEffect(floatArrayOf(9f, 3f, 1f, 3f))
    private val type = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 13f
        isFakeBoldText = true
    }

    private fun radius(index: Int, max: Float): Float {
        val largest = ports.maxOrNull()?.takeIf { it > 0 } ?: return max
        return max * ((ports.getOrNull(index) ?: largest) / largest).toFloat().coerceIn(.46f, 1f)
    }

    private fun label(text: String, at: Offset, tint: Color) {
        type.color = tint.toArgb()
        drawContext.canvas.nativeCanvas.drawText(text, at.x, at.y - (type.ascent() + type.descent()) / 2, type)
    }

    private fun port(index: Int, at: Offset) {
        ports.getOrNull(index)?.let { label("Ø" + number(it), at, edge) }
    }

    private fun axis(a: Offset, b: Offset) =
        drawLine(ink.copy(alpha = .6f), a, b, .9f, pathEffect = dash)

    // L and l are different catalogue fields. Never bind a leader to a case-folded name.
    private fun dimension(key: String, a: Offset, b: Offset, baseline: Float, vertical: Boolean = false) {
        if (key !in dims) return
        val color = if (key.startsWith("Z")) mark else ink
        val u = if (vertical) Offset(0f, 1f) else Offset(1f, 0f)
        val n = Offset(u.y, u.x)
        fun witness(point: Offset): Offset {
            val tip = if (vertical) point.copy(x = baseline) else point.copy(y = baseline)
            val side = if (baseline > (if (vertical) point.x else point.y)) 1f else -1f
            drawLine(color.copy(alpha = .64f), point, tip + n * (4 * side), .8f)
            val tick = Offset(3f, -3f)
            drawLine(color, tip - tick, tip + tick, 1.3f)
            return tip
        }
        val start = witness(a)
        val end = witness(b)
        val mid = (start + end) / 2f
        val gap = if (vertical) 9f else type.measureText(key) / 2 + 3f
        if ((end - start).getDistance() < 2 * gap + 8f) {
            drawLine(color, start, end, 1f)
            label(key, mid + n * 11f, color)
        } else {
            drawLine(color, start, mid - u * gap, 1f)
            drawLine(color, mid + u * gap, end, 1f)
            label(key, mid, color)
        }
    }

    /** The inner shoulder marks the stop for an inserted pipe, the outer band the lip. */
    private fun socket(face: Offset, rotation: Float, depth: Float, r: Float) {
        rotate(rotation, face) {
            val start = face - Offset(depth, 0f)
            val outer = r + 3f
            drawLine(this@FittingSection.edge, start, face, 2 * outer + 2.6f)
            drawLine(this@FittingSection.wall, start, face, 2 * outer)
            drawLine(this@FittingSection.bore, start, face, r * 1.55f)
            for (x in listOf(start.x, face.x - 7f, face.x - 2f, face.x)) {
                for (s in listOf(-1f, 1f)) {
                    drawLine(this@FittingSection.edge, Offset(x, face.y + s * r * .78f), Offset(x, face.y + s * outer), 1.1f)
                }
            }
        }
    }

    fun elbow(angle: Double?) {
        val degrees = angle?.takeIf { it in 1.0..90.0 } ?: return
        val radians = Math.toRadians(degrees)
        val u = Offset(cos(radians).toFloat(), -sin(radians).toFloat())
        val arm = 100f + 12f * u.y
        val pivot = Offset(132f + .5f * arm * (1f - u.x), 62f - .5f * arm * u.y)
        val left = pivot - Offset(arm, 0f)
        val top = pivot + u * arm
        val z = dims["Z"]
        val l = dims["L"]
        val fraction = if (z != null && l != null && l > 0) (z / l).toFloat().coerceIn(.32f, .76f) else .5f
        val seat = arm * fraction
        val trim = minOf(32f * tan(radians / 2).toFloat(), seat - 3f)
        val handle = trim * (4.0 / 3.0 * tan(radians / 4) / tan(radians / 2)).toFloat()
        val end = pivot + u * trim
        val control = end - u * handle
        val curve = Path().apply {
            moveTo(left.x, left.y)
            lineTo(pivot.x - trim, pivot.y)
            cubicTo(pivot.x - trim + handle, pivot.y, control.x, control.y, end.x, end.y)
            lineTo(top.x, top.y)
        }
        drawPath(curve, edge, style = Stroke(28f))
        drawPath(curve, wall, style = Stroke(25f))
        drawPath(curve, bore, style = Stroke(17f))
        socket(left, 180f, arm - seat, 12.5f)
        if (!spigot) socket(top, -degrees.toFloat(), arm - seat, 12.5f)
        axis(left - Offset(8f, 0f), pivot + Offset(59f, 0f))
        axis(pivot, top + u * 8f)
        val caption = number(degrees) + "°"
        if (degrees >= 45.0) {
            drawArc(edge, 20f - degrees.toFloat(), degrees.toFloat() - 20f, false,
                pivot - Offset(52f, 52f), Size(104f, 104f), style = Stroke(1.2f))
            label(caption, pivot + Offset(cos(radians / 2).toFloat(), -sin(radians / 2).toFloat()) * 80f, edge)
        } else {
            label(caption, pivot - Offset(0f, 45f), edge)
        }
        dimension("Z", pivot + Offset(-seat, 19f), pivot + Offset(0f, 3f), pivot.y + 28f)
        dimension("L", left + Offset(0f, 19f), pivot + Offset(0f, 33f), pivot.y + 48f)
    }

    fun tee() {
        val pivot = Offset(125f, 102f)
        val left = Offset(25f, pivot.y)
        val right = Offset(225f, pivot.y)
        val branch = Offset(pivot.x, 14f)
        val ends = listOf(left, branch, right)
        // Paint each layer across all three legs before the next so the bore stays open.
        for ((tint, scale) in listOf(edge to 1f, wall to .88f, bore to .6f)) {
            ends.forEachIndexed { i, end -> drawLine(tint, pivot, end, 24f * radius(i, scale)) }
            drawCircle(tint, 12f * scale, pivot)
        }
        socket(left, 180f, 54f, radius(0, 11f))
        socket(branch, -90f, 45f, radius(1, 11f))
        socket(right, 0f, 54f, radius(2, 11f))
        axis(left - Offset(8f, 0f), right + Offset(8f, 0f))
        axis(pivot, branch - Offset(0f, 8f))
        port(0, Offset(51f, 74f))
        port(1, Offset(branch.x - 44f, 23f))
        port(2, Offset(203f, 74f))
        // The centre port is the branch in both tables. Geberit starts at d, Nussbaum at d1.
        val indexed = "Z3" in dims
        val foot = pivot + Offset(0f, 3f)
        dimension(if (indexed) "Z1" else "Z", Offset(79f, 119f), foot, 130f)
        dimension(if (indexed) "Z3" else "Z2", foot, Offset(171f, 119f), 130f)
        dimension(if (indexed) "Z2" else "Z1", Offset(143f, 59f), pivot, 158f, vertical = true)
        if ("L" in dims) {
            dimension("L", Offset(left.x, 119f), Offset(right.x, 119f), 151f)
        } else if (indexed) {
            dimension("L1", Offset(left.x, 119f), Offset(pivot.x, 135f), 151f)
            dimension("L3", Offset(pivot.x, 135f), Offset(right.x, 119f), 151f)
        }
    }

    fun straight() {
        val r = radius(0, 24f)
        val s = radius(1, 24f)
        val a = Offset(36f, 82f)
        val b = Offset(228f, a.y)
        fun shell(factor: Float, tint: Color) {
            val outline = Path().apply {
                moveTo(a.x, a.y - r * factor)
                lineTo(107f, a.y - r * factor)
                lineTo(157f, b.y - s * factor)
                lineTo(b.x, b.y - s * factor)
                lineTo(b.x, b.y + s * factor)
                lineTo(157f, b.y + s * factor)
                lineTo(107f, a.y + r * factor)
                lineTo(a.x, a.y + r * factor)
                close()
            }
            drawPath(outline, tint)
        }
        shell(1.06f, edge)
        shell(1f, wall)
        shell(.72f, bore)
        if (!spigot) socket(a, 180f, 61f, r)
        socket(b, 0f, 61f, s)
        axis(a - Offset(9f, 0f), b + Offset(9f, 0f))
        if (ports.getOrNull(0) != ports.getOrNull(1)) {
            port(0, Offset(67f, 119f))
            port(1, Offset(197f, 119f))
        }
        dimension("Z", Offset(if (spigot) a.x else 97f, 76f - r), Offset(167f, 76f - s), 32f)
        dimension("L", Offset(a.x, a.y + 6f + r), Offset(b.x, b.y + 6f + s), 133f)
    }

    fun flange() {
        if (connection?.endsWith("BLIND") == true) return plate(blind = true)
        if (connection?.endsWith("LOOSE") == true) return plate(blind = false)
        val stub = connection?.endsWith("STUB") == true
        val collar = connection?.endsWith("COLLAR") == true
        val inlet = Offset(48f, 82f)
        val face = Offset(191f, 82f)
        drawLine(edge, inlet, face, 40f)
        drawLine(wall, inlet, face, 37f)
        val width = if (stub || collar) 15f else 36f
        val shoulder = Offset(face.x - width, 35f)
        drawRect(wall, shoulder, Size(width, 94f))
        drawRect(edge, shoulder, Size(width, 94f), style = Stroke(1.5f))
        drawLine(bore, inlet, face, 26f)
        if ("Z" in dims) socket(inlet, 180f, 67f, 18f)
        axis(inlet - Offset(9f, 0f), face + Offset(9f, 0f))
        if (stub || collar) {
            dimension(if (stub) "D" else "da", Offset(44f, 62f), Offset(44f, 102f), 24f, vertical = true)
        }
        dimension(if (stub) "D1" else "D", Offset(195f, 35f), Offset(195f, 129f), 223f, vertical = true)
        dimension("Z", Offset(115f, 58f), Offset(face.x, 31f), 16f)
        dimension(if ("H" in dims) "H" else "L", Offset(inlet.x, 106f), Offset(face.x, 133f), 149f)
    }

    private fun plate(blind: Boolean) {
        val top = Offset(103f, 21f)
        val plate = Size(46f, 118f)
        drawRect(wall, top, plate)
        drawRect(edge, top, plate, style = Stroke(1.6f))
        if (!blind) {
            val halfBore = dims["di"]?.let { 59f * (it / (dims["D"] ?: return@let null)).toFloat() } ?: 26f
            drawRect(bore, Offset(top.x - 1f, 80f - halfBore), Size(48f, halfBore * 2))
            for (y in listOf(80f - halfBore, 80f + halfBore)) {
                drawLine(edge, Offset(top.x, y), Offset(top.x + plate.width, y), 1.5f)
            }
        }
        axis(Offset(82f, 80f), Offset(170f, 80f))
        dimension("D", Offset(153f, 21f), Offset(153f, 139f), 184f, vertical = true)
        dimension(if ("H1" in dims) "H1" else "H", Offset(top.x, 141f), Offset(149f, 141f), 153f)
    }

    /** D, bolt circle, bore and holes share one scale. Unspecified bores are shown dashed. */
    fun face(holes: String?, blind: Boolean) {
        val d = dims["D"]?.takeIf { it > 0.0 } ?: return
        val key = if ("k" in dims) "k" else "K"
        val pitch = dims[key]?.takeIf { it > 0.0 && it < d } ?: return
        val c = Offset(132f, 82f)
        val outer = 65f
        fun scaled(value: Double) = outer * (value / d).toFloat()
        val ring = scaled(pitch)
        drawCircle(wall, outer, c)
        drawCircle(edge, outer, c, style = Stroke(1.5f))
        val inside = dims["di"]?.takeIf { it > 0.0 && it < pitch }
        if (!blind) {
            val r = inside?.let(::scaled) ?: outer * .3f
            drawCircle(bore, r, c)
            drawCircle(edge, r, c, style = Stroke(1.2f, pathEffect = if (inside == null) dash else null))
        }
        axis(c - Offset(73f, 0f), c + Offset(73f, 0f))
        axis(c - Offset(0f, 73f), c + Offset(0f, 73f))
        drawCircle(mark, ring, c, style = Stroke(1f, pathEffect = dash))

        fun diameter(symbol: String, value: Double, r: Float, x: Float, tint: Color) {
            val text = Offset(x, c.y)
            for (sign in listOf(-1f, 1f)) {
                val tip = Offset(x, c.y + sign * r)
                drawLine(tint.copy(alpha = .62f), Offset(c.x, tip.y), tip - Offset(4f, 0f), .85f)
                drawLine(tint, text + Offset(0f, 18f * sign), tip, 1f)
                drawLine(tint, tip - Offset(3f, -3f), tip + Offset(3f, -3f), 1.35f)
            }
            label(symbol, text - Offset(0f, 7.5f), tint)
            label(number(value), text + Offset(0f, 7.5f), tint)
        }
        diameter("D", d, outer, 17f, ink)
        diameter(key, pitch, ring, 49f, mark)

        fun leader(start: Offset, y: Float, text: String) {
            val bend = Offset(203f, y)
            drawCircle(ink, 1.7f, start)
            drawLine(ink, start, bend, 1f)
            drawLine(ink, bend, Offset(262f, y), 1f)
            label(text, Offset(232f, y - 10f), ink)
        }
        val fields = holes?.let { holePattern.matchEntire(it)?.groupValues }
        val count = fields?.get(1)?.toIntOrNull()?.takeIf { it in 2..128 }
        val hole = dims["m"] ?: fields?.get(2)?.replace(',', '.')?.toDoubleOrNull()
        fun radial(angle: Double) = Offset(cos(angle).toFloat(), sin(angle).toFloat())
        if (count != null && hole != null && hole > 0.0 && hole + pitch < d) {
            val r = scaled(hole)
            repeat(count) { index ->
                val direction = radial((2 * index - 1) * PI / count)
                val p = c + direction * ring
                drawCircle(bore, r, p)
                drawCircle(edge, r, p, style = Stroke(1.25f))
                drawLine(ink, p - Offset(2f, 0f), p + Offset(2f, 0f), .7f)
                drawLine(ink, p - Offset(0f, 2f), p + Offset(0f, 2f), .7f)
                if (index == 0) leader(p + direction * r, 28f, "${count} × Ø${number(hole)}")
            }
        }
        if (!blind && inside != null) {
            val direction = radial(if (count == 8) PI / 4 else PI / 9)
            val rim = c + direction * scaled(inside)
            val outside = c + direction * (outer + 7f)
            drawLine(ink, rim, outside, 1f)
            drawCircle(ink, 1.7f, rim)
            leader(outside, 142f, "di ${number(inside)}")
        }
    }
}
