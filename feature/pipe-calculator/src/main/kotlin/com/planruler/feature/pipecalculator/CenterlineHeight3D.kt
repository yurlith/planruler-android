package com.planruler.feature.pipecalculator

import com.planruler.fabrication3d.ElbowGeometry3D
import com.planruler.fabrication3d.PartInstance3D
import com.planruler.fabrication3d.ParametricAssembly3D
import com.planruler.fabrication3d.PortReference3D
import com.planruler.fabrication3d.StraightPipeGeometry3D
import com.planruler.fabrication3d.Vec3
import kotlin.math.abs

/**
 * An unambiguous centerline measurement for an offset run.
 *
 * [heightMm] is always the elevation difference along world Z. [axisOffsetMm] is the
 * shortest three-dimensional distance between the two reference axes. Keeping both
 * prevents a horizontal offset from being mistaken for a zero-size offset.
 */
internal data class CenterlineHeight3D(
    val lowerCode: String,
    val upperCode: String,
    val lowerCenter: Vec3,
    val upperCenter: Vec3,
    val heightMm: Double,
    val axisOffsetMm: Double,
    val deltaWorld: Vec3,
    val usesParallelPipeAxes: Boolean,
)

private data class PipeAxis3D(
    val index: Int,
    val part: PartInstance3D,
    val point: Vec3,
    val direction: Vec3,
)

/** Finds the lower and upper pipe axes in the complete assembly, with an elbow-port fallback. */
internal fun centerlineHeight3D(
    assembly: ParametricAssembly3D,
    selectedPartId: String? = null,
): CenterlineHeight3D? {
    val selectedIndex = assembly.parts.indexOfFirst { it.id == selectedPartId }.takeIf { it >= 0 }
    val pipes = assembly.parts.mapIndexedNotNull { index, part ->
        if (part.definition.geometry !is StraightPipeGeometry3D) return@mapIndexedNotNull null
        val start = part.worldPort("start").frame.position
        val end = part.worldPort("end").frame.position
        val direction = (end - start).normalizedOrNull() ?: return@mapIndexedNotNull null
        PipeAxis3D(index, part, start, direction)
    }

    val parallelPairs = buildList {
        pipes.forEachIndexed { firstIndex, first ->
            pipes.drop(firstIndex + 1).forEach { second ->
                if (abs(first.direction.dot(second.direction)) >= PARALLEL_AXIS_COSINE) {
                    add(parallelAxisMeasurement(first, second))
                }
            }
        }
    }.filter { it.axisOffsetMm > MEASUREMENT_EPSILON_MM }

    if (parallelPairs.isNotEmpty()) {
        return parallelPairs.maxWithOrNull(
            compareBy<CenterlineHeight3D> { it.heightMm }
                .thenBy { it.axisOffsetMm }
                .thenBy { measurementSelectionScore(it, pipes, selectedIndex) },
        )
    }

    val elbow = assembly.parts
        .filter { it.definition.geometry is ElbowGeometry3D }
        .maxByOrNull { part ->
            val selectedBonus = if (part.id == selectedPartId) 1.0e12 else 0.0
            val start = part.worldPort("start").frame.position
            val end = part.worldPort("end").frame.position
            selectedBonus + abs(end.z - start.z) * 1.0e6 + start.distanceTo(end)
        } ?: return null
    val start = elbow.worldPort("start").frame.position
    val end = elbow.worldPort("end").frame.position
    return orderedMeasurement(
        firstCode = assembly.connectedPartCode(elbow.id, "start") ?: "${elbow.code}:IN",
        secondCode = assembly.connectedPartCode(elbow.id, "end") ?: "${elbow.code}:OUT",
        first = start,
        second = end,
        axisOffsetMm = start.distanceTo(end),
        usesParallelPipeAxes = false,
    )
}

private fun ParametricAssembly3D.connectedPartCode(partId: String, portId: String): String? {
    val own = PortReference3D(partId, portId)
    val connection = connections.firstOrNull { it.first == own || it.second == own } ?: return null
    val other = if (connection.first == own) connection.second else connection.first
    return partOrNull(other.partId)?.code
}

private fun parallelAxisMeasurement(first: PipeAxis3D, second: PipeAxis3D): CenterlineHeight3D {
    val between = second.point - first.point
    val firstClosest = first.point + first.direction * between.dot(first.direction)
    val secondClosest = second.point
    val perpendicular = secondClosest - firstClosest
    return orderedMeasurement(
        firstCode = first.part.code,
        secondCode = second.part.code,
        first = firstClosest,
        second = secondClosest,
        axisOffsetMm = perpendicular.length,
        usesParallelPipeAxes = true,
    )
}

private fun orderedMeasurement(
    firstCode: String,
    secondCode: String,
    first: Vec3,
    second: Vec3,
    axisOffsetMm: Double,
    usesParallelPipeAxes: Boolean,
): CenterlineHeight3D {
    val firstIsLower = first.z <= second.z
    val lower = if (firstIsLower) first else second
    val upper = if (firstIsLower) second else first
    return CenterlineHeight3D(
        lowerCode = if (firstIsLower) firstCode else secondCode,
        upperCode = if (firstIsLower) secondCode else firstCode,
        lowerCenter = lower,
        upperCenter = upper,
        heightMm = abs(upper.z - lower.z),
        axisOffsetMm = axisOffsetMm,
        deltaWorld = upper - lower,
        usesParallelPipeAxes = usesParallelPipeAxes,
    )
}

private fun measurementSelectionScore(
    measurement: CenterlineHeight3D,
    pipes: List<PipeAxis3D>,
    selectedIndex: Int?,
): Int {
    if (selectedIndex == null) return 0
    val first = pipes.firstOrNull { it.part.code == measurement.lowerCode }?.index ?: return 0
    val second = pipes.firstOrNull { it.part.code == measurement.upperCode }?.index ?: return 0
    val low = minOf(first, second)
    val high = maxOf(first, second)
    return if (selectedIndex in low..high) 1_000 - (high - low) else -minOf(abs(selectedIndex - low), abs(selectedIndex - high))
}

private const val PARALLEL_AXIS_COSINE = 0.999
private const val MEASUREMENT_EPSILON_MM = 1e-4
