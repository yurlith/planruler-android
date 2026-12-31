package com.planruler.feature.pipecalculator

import com.planruler.fabrication3d.ElbowGeometry3D
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** Shop dimensions of the complete elbow, all measured on the finished fitting in millimetres. */
internal data class ElbowRealDimensions3D(
    /** Z: tangent intersection to either weld end (centre-to-end / take-out). */
    val centerToEndMm: Double?,
    /** X: displacement of the outlet centre along the incoming axis. */
    val endAdvanceMm: Double,
    /** Y: transverse displacement of the outlet centre in the bend plane. */
    val endOffsetMm: Double,
    /** S: developed centreline arc length. */
    val centerlineArcMm: Double,
    /** C: straight chord between both weld-end centres. */
    val centerlineChordMm: Double,
    /** Axis-aligned outside envelope in the elbow's local bend frame. */
    val outsideEnvelopeXmm: Double,
    val outsideEnvelopeYmm: Double,
    val outsideEnvelopeZmm: Double,
)

internal fun elbowRealDimensions(geometry: ElbowGeometry3D): ElbowRealDimensions3D =
    elbowRealDimensions(
        angleDeg = geometry.angleDeg,
        centerlineRadiusMm = geometry.centerlineRadiusMm,
        outsideDiameterMm = geometry.outsideDiameterMm,
    )

internal fun elbowRealDimensions(
    angleDeg: Double,
    centerlineRadiusMm: Double,
    outsideDiameterMm: Double,
): ElbowRealDimensions3D {
    require(angleDeg.isFinite() && abs(angleDeg) > 0.0 && abs(angleDeg) <= 180.0)
    require(centerlineRadiusMm.isFinite() && centerlineRadiusMm > 0.0)
    require(outsideDiameterMm.isFinite() && outsideDiameterMm > 0.0)
    val radians = Math.toRadians(abs(angleDeg))
    val half = radians / 2.0
    val outsideRadius = outsideDiameterMm / 2.0
    val centerToEnd = if (abs(angleDeg) >= 179.999_999) null else centerlineRadiusMm * tan(half)
    val envelopeAngle = min(radians, Math.PI / 2.0)
    return ElbowRealDimensions3D(
        centerToEndMm = centerToEnd,
        endAdvanceMm = centerlineRadiusMm * sin(radians),
        endOffsetMm = centerlineRadiusMm * (1.0 - cos(radians)),
        centerlineArcMm = centerlineRadiusMm * radians,
        centerlineChordMm = 2.0 * centerlineRadiusMm * sin(half),
        outsideEnvelopeXmm = (centerlineRadiusMm + outsideRadius) * sin(envelopeAngle),
        outsideEnvelopeYmm = centerlineRadiusMm * (1.0 - cos(radians)) +
            outsideRadius * (1.0 + abs(cos(radians))),
        outsideEnvelopeZmm = outsideDiameterMm,
    )
}

/** Inverse of Z = R·tan(α/2), used when a fitter knows the required take-out. */
internal fun elbowRadiusFromCenterToEnd(angleDeg: Double, centerToEndMm: Double): Double? {
    if (!angleDeg.isFinite() || !centerToEndMm.isFinite() || centerToEndMm <= 0.0) return null
    val magnitude = abs(angleDeg)
    if (magnitude <= 0.0 || magnitude >= 179.999_999) return null
    val divisor = tan(Math.toRadians(magnitude / 2.0))
    return (centerToEndMm / divisor).takeIf { it.isFinite() && it > 0.0 }
}

/** Z = R·tan(α/2); null for a 180° return bend or an entry that is no elbow. */
internal fun elbowTakeOutMm(angleDeg: Double, centerlineRadiusMm: Double): Double? {
    val magnitude = abs(angleDeg)
    if (!(magnitude > 0.0 && magnitude < 179.999_999) || !(centerlineRadiusMm > 0.0)) return null
    return centerlineRadiusMm * tan(Math.toRadians(magnitude / 2.0))
}
