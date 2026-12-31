package com.planruler.feature.pipecalculator

import com.planruler.fabrication3d.CapGeometry3D
import com.planruler.fabrication3d.ElbowGeometry3D
import com.planruler.fabrication3d.EqualTeeGeometry3D
import com.planruler.fabrication3d.ParametricAssembly3D
import com.planruler.fabrication3d.PartInstance3D
import com.planruler.fabrication3d.ReducerGeometry3D
import com.planruler.fabrication3d.StraightPipeGeometry3D
import com.planruler.fabrication3d.Vec3
import com.planruler.fabrication3d.WeldNeckFlangeGeometry3D
import kotlin.math.abs

/** A value written in the 3D scene, beside its line or, when it is not [drawn], beside a part. */
internal data class SceneDimension3D(
    val start: Vec3,
    val end: Vec3,
    val label: String,
    val drawn: Boolean = true,
)

/**
 * Shop dimensions of one part, a line each. Z is always the distance from the crossing of the
 * axes to the weld end (take-out), R the centreline radius, X/Y the outlet's displacement along
 * and across the incoming axis.
 */
internal fun exactPartDimensions(part: PartInstance3D): List<String> = when (val geometry = part.definition.geometry) {
    is StraightPipeGeometry3D -> listOf(
        "L ${sceneNumber(geometry.lengthMm)} mm",
        tube(geometry.outsideDiameterMm, geometry.wallThicknessMm),
    )
    is ElbowGeometry3D -> {
        val real = elbowRealDimensions(geometry)
        listOf(
            "∠ ${sceneNumber(abs(geometry.angleDeg))}° · Z ${real.centerToEndMm?.let(::sceneNumber) ?: "—"} · R ${sceneNumber(geometry.centerlineRadiusMm)} mm",
            "X ${sceneNumber(real.endAdvanceMm)} · Y ${sceneNumber(real.endOffsetMm)} · ⌒ ${sceneNumber(real.centerlineArcMm)} mm",
            tube(geometry.outsideDiameterMm, geometry.wallThicknessMm),
        )
    }
    is EqualTeeGeometry3D -> listOf(
        "L ${sceneNumber(geometry.overallRunMm)} mm",
        "Z ${sceneNumber(geometry.overallRunMm / 2.0)} · Z⊥ ${sceneNumber(geometry.branchCenterToEndMm)} mm",
        tube(geometry.outsideDiameterMm, geometry.wallThicknessMm),
    )
    is ReducerGeometry3D -> buildList {
        add("L ${sceneNumber(geometry.lengthMm)} mm")
        add("${tube(geometry.largeOutsideDiameterMm, geometry.largeWallThicknessMm)} →")
        add(tube(geometry.smallOutsideDiameterMm, geometry.smallWallThicknessMm))
        if (geometry.eccentric) {
            add("e ${sceneNumber(abs(geometry.largeOutsideDiameterMm - geometry.smallOutsideDiameterMm) / 2.0)} mm")
        }
    }
    is WeldNeckFlangeGeometry3D -> listOf(
        "L ${sceneNumber(geometry.faceToWeldMm)} · t ${sceneNumber(geometry.thicknessMm)} mm",
        "Ø ${sceneNumber(geometry.outsideDiameterMm)} · PCD ${sceneNumber(geometry.boltCircleDiameterMm)} mm",
        "${geometry.boltHoleCount} × Ø ${sceneNumber(geometry.boltHoleDiameterMm)} mm",
    )
    is CapGeometry3D -> listOf(
        "H ${sceneNumber(geometry.heightMm)} mm",
        tube(geometry.outsideDiameterMm, geometry.wallThicknessMm),
    )
}

/** Text such as "Z 31.5" for drawings and part lists; a 180° return bend has none. */
internal fun elbowTakeOutLabel(geometry: ElbowGeometry3D): String =
    elbowRealDimensions(geometry).centerToEndMm?.let { "Z ${sceneNumber(it)}" } ?: "Z —"

private fun tube(outsideMm: Double, wallMm: Double) = "Ø ${sceneNumber(outsideMm)} × ${sceneNumber(wallMm)} mm"

/** Where the incoming and outgoing axes of an elbow cross; null for a 180° return bend. */
internal fun elbowAxesCrossing(part: PartInstance3D): Vec3? {
    val geometry = part.definition.geometry as? ElbowGeometry3D ?: return null
    val z = elbowRealDimensions(geometry).centerToEndMm ?: return null
    val start = part.worldPort("start").frame
    return start.position - start.forward * z
}

/**
 * The fitting values shown in the scene without any input: Z on both legs of the selected elbow,
 * the height between the pipe axes, and angle with Z beside every elbow. Most important first.
 */
internal fun sceneFittingDimensions3D(
    assembly: ParametricAssembly3D,
    selectedPartId: String?,
    showHeight: Boolean,
): List<SceneDimension3D> = buildList {
    val selected = assembly.parts.firstOrNull { it.id == selectedPartId }
    val crossing = selected?.let(::elbowAxesCrossing)
    if (selected != null && crossing != null) {
        listOf("start", "end").forEach { port ->
            val end = selected.worldPort(port).frame.position
            add(SceneDimension3D(crossing, end, "Z ${sceneNumber(crossing.distanceTo(end))}"))
        }
    }
    if (showHeight) centerlineHeight3D(assembly.activeRun(), selectedPartId)?.let { height ->
        if (height.heightMm > SHOWN_MM) {
            val upper = height.upperCenter
            add(SceneDimension3D(Vec3(upper.x, upper.y, height.lowerCenter.z), upper, "H ${sceneNumber(height.heightMm)} mm"))
        } else if (height.usesParallelPipeAxes && height.axisOffsetMm > SHOWN_MM) {
            add(SceneDimension3D(height.lowerCenter, height.upperCenter, "D ${sceneNumber(height.axisOffsetMm)} mm"))
        }
    }
    assembly.parts.forEach { part ->
        val geometry = part.definition.geometry as? ElbowGeometry3D ?: return@forEach
        val at = elbowAxesCrossing(part) ?: return@forEach
        val z = elbowRealDimensions(geometry).centerToEndMm ?: return@forEach
        add(SceneDimension3D(at, at, "${sceneNumber(abs(geometry.angleDeg))}° · Z ${sceneNumber(z)}", drawn = false))
    }
}

internal const val SHOWN_MM = 0.05
