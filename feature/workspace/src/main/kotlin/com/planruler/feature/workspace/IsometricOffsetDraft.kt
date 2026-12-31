package com.planruler.feature.workspace

import com.planruler.isometric.IsoAxis
import com.planruler.isometric.Vec3
import com.planruler.model.IsoOffsetRequest
import com.planruler.model.IsoPipeSpec
import com.planruler.pipecalculator.ELBOW_45_3D_CATALOG
import com.planruler.pipecalculator.PipeOffsetInput
import com.planruler.pipecalculator.PipeOffsetResult
import com.planruler.pipecalculator.bendTakeoutMm
import com.planruler.pipecalculator.pipeOffset
import java.math.BigDecimal
import kotlin.math.ceil
import kotlin.math.hypot

internal data class IsometricOffsetDraft(
    val height: String = "500",
    val angle: Double = 45.0,
    val radius: String = "",
    val gap: String = "0",
    val lead: String = "300",
    val tail: String = "300",
    val forward: IsoAxis = IsoAxis.EAST,
    val towards: IsoAxis = IsoAxis.UP,
    /** A measured Z value on a press or socket fitting replaces the bend-radius model. */
    val takeout: String? = null,
    val roll: String = "0",
    val reverseRoll: Boolean = false,
) {
    /** The third direction remains perpendicular when either primary direction changes. */
    val sideAxis: IsoAxis
        get() {
            val axis = IsoAxis.entries.first { it.unit.dot(forward.unit) == 0.0 && it.unit.dot(towards.unit) == 0.0 }
            return if (reverseRoll) axis.opposite else axis
        }

    companion object {
        /** Display rounding must never change the geometry or the cut when passing between tools. */
        fun fromRequest(initial: IsoOffsetRequest?, forward: IsoAxis): IsometricOffsetDraft {
            fun raw(value: Double) = if (value.isFinite()) BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
                else value.toString()
            val angle = initial?.angleDeg ?: 45.0
            val allowance = initial?.takeoutMm ?: initial?.radiusMm
                ?.takeIf { it.isFinite() && it > 0 && angle in 1.0..90.0 }
                ?.let { bendTakeoutMm(it, angle) } ?: 0.0
            val deduction = allowance + (initial?.gapMm ?: 0.0)
            // A and B belong to the drawing, not the quick calculation. Keep a usable straight
            // at each end when the selected fitting itself would consume the normal 300 mm.
            val straight = if (deduction > 299.0) raw(ceil(deduction + 100.0).coerceAtMost(500_000.0)) else "300"
            return IsometricOffsetDraft(
                height = raw(initial?.heightMm ?: 500.0),
                angle = angle,
                radius = initial?.radiusMm?.let(::raw).orEmpty(),
                gap = raw(initial?.gapMm ?: 0.0),
                lead = straight,
                tail = straight,
                forward = forward,
                towards = if (forward.vertical) IsoAxis.EAST else IsoAxis.UP,
                takeout = initial?.takeoutMm?.let(::raw),
                roll = raw(initial?.rollMm ?: 0.0),
            )
        }
    }

    fun plan(): IsometricOffsetPlan? = calculate(withCuts = true).plan

    /** [minimumMm] is the shortest pipe that can be pressed at both ends, when the system publishes one. */
    fun calculate(withCuts: Boolean, minimumMm: Double? = null): OffsetEvaluation {
        fun invalid(error: OffsetIssue) = OffsetEvaluation(null, error)
        fun parse(value: String) = isoDecimal(value)?.takeIf { it in 0.0..500_000.0 }
        val h = parse(height) ?: return invalid(OffsetIssue.HEIGHT)
        val side = parse(roll) ?: return invalid(OffsetIssue.ROLL)
        if (hypot(h, side) < 1.0) return invalid(OffsetIssue.HEIGHT)
        if (angle !in 1.0..90.0) return invalid(OffsetIssue.ANGLE)
        if (forward.unit.dot(towards.unit) != 0.0) return invalid(OffsetIssue.DIRECTION)
        val before = isometricTypedLength(lead) ?: return invalid(OffsetIssue.LEAD)
        val after = isometricTypedLength(tail) ?: return invalid(OffsetIssue.TAIL)
        val allowance = when {
            !withCuts -> 0.0
            takeout != null -> parse(takeout)?.takeIf { it > 0 } ?: return invalid(OffsetIssue.TAKEOUT)
            else -> {
                val r = parse(radius)?.takeIf { it > 0 } ?: return invalid(OffsetIssue.RADIUS)
                bendTakeoutMm(r, angle)
            }
        }
        val g = if (withCuts) parse(gap) ?: return invalid(OffsetIssue.GAP) else 0.0
        val result = pipeOffset(PipeOffsetInput(h, secondMm = side, angleDeg = angle, takeoutMm = allowance, jointGapMm = g))
        val cuts = if (withCuts) {
            val lengths = listOf(before - allowance - g, result.cutLengthMm, after - allowance - g)
            if (lengths.any { it < 1.0 }) return invalid(OffsetIssue.TOO_SHORT)
            // Only the piece between the two elbows is pressed at both ends here.
            if (minimumMm != null && result.cutLengthMm + 1e-8 < minimumMm) return invalid(OffsetIssue.BELOW_MINIMUM)
            lengths
        } else emptyList()
        return OffsetEvaluation(IsometricOffsetPlan(
            listOf(forward.unit * before, forward.unit * result.advanceMm + towards.unit * h + sideAxis.unit * side, forward.unit * after),
            cuts, result,
        ), null)
    }
}

internal enum class OffsetIssue { HEIGHT, ROLL, ANGLE, DIRECTION, LEAD, TAIL, RADIUS, TAKEOUT, GAP, TOO_SHORT, BELOW_MINIMUM }

internal data class OffsetEvaluation(val plan: IsometricOffsetPlan?, val issue: OffsetIssue?)

/** No cut length is asserted for geometry-only insertion. */
internal data class IsometricOffsetPlan(val deltas: List<Vec3>, val cuts: List<Double>, val geometry: PipeOffsetResult)

/** A matching welded-steel reference may be offered as an explicit choice, never inferred from DN alone. */
internal fun offsetSteelReference(spec: IsoPipeSpec): Double? {
    if (spec.libraryFamilyId != "steel") return null
    return ELBOW_45_3D_CATALOG.firstOrNull {
        it.dn == spec.nominalDiameter && it.outsideDiameterMm == spec.outsideDiameterMm
    }?.centerlineRadiusMm
}

/** Parse the whole entry. Stripping characters can turn -20 into 20 or 1m50 into 150. */
internal fun isoDecimal(value: String): Double? = value.trim()
    .takeIf { it.all { c -> c in '0'..'9' || c == '.' || c == ',' } }
    ?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it.isFinite() }

/** Numeric entry has the same physical limit at every zoom level. */
internal fun isometricTypedLength(value: String): Double? = isoDecimal(value)?.takeIf { it in 1.0..500_000.0 }
