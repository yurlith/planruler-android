package com.planruler.feature.workspace

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.planruler.designsystem.component.drawPipeContour
import com.planruler.designsystem.component.drawPipeMouth
import com.planruler.isometric.*
import com.planruler.model.*
import kotlin.math.min

private data class Body(val path: Path, val a: Offset, val b: Offset, val width: Float, val color: Color, val selected: Boolean)

/** Screen illustration follows the saved axes. Minimum visible width is deliberately not a fabrication scale. */
internal fun DrawScope.drawPipeBodies(sheet: IsometricSheet, transform: com.planruler.model.ViewportTransform, selection: IsoSelection, zoom: Double) {
    val network = IsoNetwork(sheet)
    val projection = IsoProjection.of(sheet.projection)
    val points = sheet.nodes.associate { it.id to transform.toScreen(projection.project(it.position)) }
    val bodies = mutableListOf<Body>()
    val trims = mutableMapOf<Pair<IsoPipeId, IsoNodeId>, Offset>()
    fun width(pipe: IsoPipe) = ((pipe.spec.outsideDiameterMm ?: pipe.spec.nominalDiameter?.toDouble() ?: 25.0) * zoom).toFloat()
        .coerceIn(12.dp.toPx(), 26.dp.toPx())
    fun color(pipe: IsoPipe) = SwissPipeLibrary.family(pipe.spec.libraryFamilyId)?.let { Color(it.colorArgb) } ?: Color(0xFF9CCEFF)
    val collars = mutableListOf<Triple<Offset, Offset, Float>>()
    val joints = mutableListOf<JointBody>()
    sheet.nodes.forEach { node ->
        val incident = network.incident[node.id].orEmpty()
        if (node.fitting != null) {
            val joint = jointBody(node, incident, points, projection, zoom, ::width)
            if (joint != null) {
                joints += joint
                // Keep the round end caps behind the fitting and omit automatic seams/fillets.
                joint.arms.forEach { arm ->
                    arm.pipeId?.let { trims[it to node.id] = joint.center + arm.axis * (joint.reach * .5f) }
                }
                return@forEach
            }
        }
        if (incident.size != 2) return@forEach
        val p = points[node.id] ?: return@forEach
        val a = points[network.other(incident[0], node.id)] ?: return@forEach
        val b = points[network.other(incident[1], node.id)] ?: return@forEach
        val va = a - p; val vb = b - p
        val la = va.getDistance(); val lb = vb.getDistance()
        if (la < 1f || lb < 1f) return@forEach
        val ua = va / la; val ub = vb / lb
        // Straight couplings retain a seam; elbows get a rounded, continuous wall.
        if (ua.x * ub.x + ua.y * ub.y < -.98f) {
            collars += Triple(p, ub, width(incident[0])); return@forEach
        }
        // The model angle and the angle seen on the paper differ (a right angle can
        // project to 60° or 120°). Project a circular fillet with tangent cubic handles.
        val first = network.directionFrom(incident[0], node.id) ?: return@forEach
        val second = network.directionFrom(incident[1], node.id) ?: return@forEach
        val scaleA = projection.project(first).length.toFloat().coerceAtLeast(.001f)
        val scaleB = projection.project(second).length.toFloat().coerceAtLeast(.001f)
        val trim = min(min(la / scaleA, lb / scaleB) * .28f, width(incident[0]) * 1.65f)
        val start = p + ua * (trim * scaleA)
        val end = p + ub * (trim * scaleB)
        trims[incident[0].id to node.id] = start
        trims[incident[1].id to node.id] = end
        val turn = kotlin.math.acos((-first.dot(second)).coerceIn(-1.0, 1.0))
        val fraction = if (turn < 1e-6) 2f / 3 else
            (4.0 / 3 * kotlin.math.tan(turn / 4) / kotlin.math.tan(turn / 2)).toFloat()
        val h1 = start + (p - start) * fraction
        val h2 = end + (p - end) * fraction
        val path = Path().apply { moveTo(start.x, start.y); cubicTo(h1.x, h1.y, h2.x, h2.y, end.x, end.y) }
        bodies += Body(path, start, end, width(incident[0]), color(incident[0]), incident.any { it.id in selection.pipeIds })
        collars += Triple(start, ua, width(incident[0])); collars += Triple(end, ub, width(incident[1]))
    }
    val crossings = IsoCrossings.of(sheet)
    sheet.pipes.forEach { pipe ->
        val a = trims[pipe.id to pipe.from] ?: points[pipe.from] ?: return@forEach
        val b = trims[pipe.id to pipe.to] ?: points[pipe.to] ?: return@forEach
        val originalA = points[pipe.from] ?: return@forEach
        val originalB = points[pipe.to] ?: return@forEach
        val length = (originalB - originalA).getDistance().toDouble()
        val startTrim = (a - originalA).getDistance() / length
        val endTrim = 1 - (b - originalB).getDistance() / length
        IsoCrossings.visibleRanges(pipe.id, length, crossings) { crossing ->
            (network.pipesById[crossing.over]?.let(::width) ?: width(pipe)).toDouble() / 2 + width(pipe) / 2 + 5.dp.toPx()
        }.forEach { (from, to) ->
            val lo = maxOf(from, startTrim); val hi = minOf(to, endTrim)
            if (hi > lo) {
                val p = originalA + (originalB - originalA) * lo.toFloat()
                val q = originalA + (originalB - originalA) * hi.toFloat()
                bodies += Body(Path().apply { moveTo(p.x,p.y); lineTo(q.x,q.y) }, p, q, width(pipe), color(pipe), pipe.id in selection.pipeIds)
            }
        }
    }
    // Draw all outlines first: tee junctions stay connected without a line across their bore.
    bodies.forEach { body ->
        if (body.selected) drawPath(body.path, Color(0xFF0057FF).copy(alpha = .22f), style = Stroke(body.width + 9.dp.toPx(), cap = StrokeCap.Round))
        drawPath(body.path, Color(0xFF0057FF), style = Stroke(body.width + 2.dp.toPx(), cap = StrokeCap.Round))
    }
    bodies.forEach { drawPipeContour(it.path, it.width, it.color, it.a, it.b, outline = false) }
    collars.forEach { (p, u, w) ->
        val normal = Offset(-u.y, u.x) * (w * .48f)
        drawLine(Color(0xFF377FD1), p - normal, p + normal, 1.dp.toPx())
    }
    sheet.nodes.forEach { node ->
        val pipes = network.incident[node.id].orEmpty()
        if (pipes.size == 1) {
            val pipe = pipes.single()
            if (trims.containsKey(pipe.id to node.id)) return@forEach
            val p = points[node.id] ?: return@forEach
            val other = points[network.other(pipe, node.id)] ?: return@forEach
            val ratio = pipe.spec.let { spec ->
                val wall = spec.wallThicknessMm
                val outside = spec.outsideDiameterMm
                if (wall != null && outside != null && outside > 0) (wall / outside).toFloat() else .16f
            }
            drawPipeMouth(p, p - other, width(pipe), color(pipe), ratio)
        }
    }
    joints.forEach { drawJoint(it) }
}
