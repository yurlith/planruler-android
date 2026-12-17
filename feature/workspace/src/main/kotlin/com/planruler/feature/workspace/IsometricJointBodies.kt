package com.planruler.feature.workspace

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.planruler.designsystem.component.drawPipeMouth
import com.planruler.isometric.IsoProjection
import com.planruler.model.FittingKind
import com.planruler.model.IsoNode
import com.planruler.model.IsoNodeId
import com.planruler.model.IsoPipe
import com.planruler.model.IsoPipeId
import kotlin.math.abs
import kotlin.math.atan2

private val jointInk = Color(0xFF0057DD)
private val steel = Color(0xFFB5DCFF)
private val shine = listOf(Color(0xFF80B8E9), Color(0xFFF4FAFF), steel, Color(0xFF70ADE4))

internal data class JointArm(val pipeId: IsoPipeId?, val axis: Offset, val radius: Float)
internal data class JointBody(val kind: FittingKind, val center: Offset, val reach: Float, val arms: List<JointArm>)

/** Socket order follows the catalogue. Free sockets are visual hints only and add no geometry to the sheet. */
internal fun DrawScope.jointBody(
    node: IsoNode,
    incident: List<IsoPipe>,
    points: Map<IsoNodeId, Offset>,
    projection: IsoProjection,
    zoom: Double,
    width: (IsoPipe) -> Float,
): JointBody? {
    val joint = node.fitting ?: return null
    val count = when (joint.kind) {
        FittingKind.FLANGE -> 1
        FittingKind.REDUCER -> 2
        FittingKind.TEE -> 3
        else -> return null
    }
    val ids = joint.portPipes
    val diameters = joint.diameters
    if (ids.size != count || diameters.size != count || diameters.any { !it.isFinite() || it <= 0 }) return null
    if (incident.isEmpty() || incident.size != ids.count { it != null } || incident.any { it.id !in ids }) return null

    val p = points[node.id] ?: return null
    val w = incident.maxOf(width)
    // Fall back to the ordinary pipe ends if there's no room for a readable symbol.
    var reach = minOf(w * 1.4f, 29.dp.toPx(), (zoom * 180).toFloat())
    val axes = ids.map { id ->
        if (id == null) return@map null
        val pipe = incident.first { it.id == id }
        val other = if (pipe.from == node.id) pipe.to else pipe.from
        val v = (points[other] ?: return null) - p
        val length = v.getDistance()
        reach = minOf(reach, length * .32f)
        if (reach < w * .93f) return null
        v / length
    }

    fun branchAxis(run: Offset): Offset = listOf(projection.ez, projection.ex, projection.ey)
        .map { Offset(it.x.toFloat(), -it.y.toFloat()) }
        .minBy { abs(it.x * run.x + it.y * run.y) }
    val last = count - 1
    val first = axes.first() ?: axes.last()?.let { -it } ?: branchAxis(axes[1] ?: return null)
    val bound = ids.indexOfFirst { it != null }
    val arms = ids.mapIndexed { i, id ->
        val axis = axes[i] ?: when (i) {
            0 -> first
            last -> -first
            else -> branchAxis(first)
        }
        val pipe = incident.firstOrNull { it.id == id }
        val size = if (pipe != null) width(pipe) else {
            val ratio = (diameters[i] / diameters[bound]).toFloat().coerceIn(.62f, 1.35f)
            width(incident.first { it.id == ids[bound] }) * ratio
        }
        JointArm(id, axis, size * .54f)
    }.toMutableList()
    if (joint.kind == FittingKind.REDUCER) {
        // Both pipes can hit the same minimum drawing width. Preserve the taper in that case.
        val large = diameters.indices.maxBy { diameters[it] }
        arms[large] = arms[large].copy(radius = maxOf(arms[large].radius, arms[1 - large].radius * 1.32f))
    }
    return JointBody(joint.kind, p, reach, arms)
}

internal fun DrawScope.drawJoint(body: JointBody) {
    val (kind, p, reach, arms) = body
    val pen = 1.dp.toPx()
    when (kind) {
        FittingKind.TEE -> {
            // Lay all three walls down before filling so there is no seam across the branch.
            for (outline in listOf(true, false)) {
                val color = if (outline) jointInk else steel
                val extra = if (outline) pen else 0f
                arms.forEach { arm ->
                    drawLine(color, p, p + arm.axis * reach, (arm.radius + extra) * 2)
                }
                drawCircle(color, arms.maxOf { it.radius } + extra, p)
            }
        }
        FittingKind.REDUCER -> {
            val (a, b) = arms
            val n = Offset(-a.axis.y, a.axis.x)
            val side = n * maxOf(a.radius, b.radius)
            val shell = Path().apply {
                fun corner(arm: JointArm, fraction: Float, sign: Float, start: Boolean = false) {
                    val q = p + arm.axis * (reach * fraction) + n * (arm.radius * sign)
                    if (start) moveTo(q.x, q.y) else lineTo(q.x, q.y)
                }
                corner(a, 1f, 1f, start = true)
                corner(a, .46f, 1f)
                corner(b, .46f, 1f)
                corner(b, 1f, 1f)
                corner(b, 1f, -1f)
                corner(b, .46f, -1f)
                corner(a, .46f, -1f)
                corner(a, 1f, -1f)
                close()
            }
            drawPath(shell, Brush.linearGradient(shine, p - side, p + side))
            drawPath(shell, jointInk, style = Stroke(pen))
        }
        FittingKind.FLANGE -> {
            val arm = arms.single()
            val end = p + arm.axis * reach
            drawLine(jointInk, p, end, arm.radius * 2 + pen * 2)
            drawLine(steel, p, end, arm.radius * 2)
            val angle = Math.toDegrees(atan2(arm.axis.y.toDouble(), arm.axis.x.toDouble())).toFloat()
            rotate(angle, p) {
                val r = minOf(arm.radius * 2.1f, 23.dp.toPx())
                val plate = Size(.92f * r, 2 * r)
                val top = p - Offset(plate.width / 2, r)
                val back = top + Offset(.25f * r, 0f)
                drawOval(Brush.verticalGradient(shine, top.y, top.y + plate.height), back, plate)
                drawOval(jointInk, back, plate, style = Stroke(pen))
                drawOval(Color(0xFFE7F3FF), top, plate)
                drawOval(jointInk, top, plate, style = Stroke(pen))
            }
            drawPipeMouth(p, arm.axis, arm.radius * 1.82f, steel)
        }
        else -> return
    }

    arms.forEach { arm ->
        val center = p + arm.axis * (reach * .85f)
        val normal = Offset(-arm.axis.y, arm.axis.x) * arm.radius
        val band = maxOf(pen * 2, arm.radius * .37f)
        drawLine(jointInk, center - normal, center + normal, band + 2 * pen, StrokeCap.Round)
        drawLine(Brush.linearGradient(shine, center - normal, center + normal),
            center - normal, center + normal, band, StrokeCap.Round)
        if (arm.pipeId == null) drawPipeMouth(p + arm.axis * reach, arm.axis, arm.radius * 2, steel)
    }
}
