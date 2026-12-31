package com.planruler.feature.pipecalculator

import com.planruler.model.IsoOffsetRequest
import com.planruler.model.ElbowCatalog
import com.planruler.model.PipeCatalogSize
import com.planruler.model.PressSpacing
import com.planruler.model.SwissPipeLibrary
import com.planruler.pipecalculator.CalculationException
import com.planruler.pipecalculator.ELBOW_45_3D_CATALOG
import com.planruler.pipecalculator.PipeOffsetInput
import com.planruler.pipecalculator.PipeOffsetResult
import com.planruler.pipecalculator.bendTakeoutMm
import com.planruler.pipecalculator.nearestStandardOffsetAngle
import com.planruler.pipecalculator.offsetAngleForAdvanceDeg
import com.planruler.pipecalculator.pipeOffset
import kotlin.math.abs
import kotlin.math.sin

/** How the offset is given: one plane, two planes, or offset plus the room along the run. */
internal enum class OffsetMode { PLAIN, ROLLING, BY_ADVANCE }

/** Welded long-radius elbows take their take-out from the DN; anything else is typed in. */
internal enum class OffsetFittings { WELDED_3D, CUSTOM, CATALOGUE }

internal enum class OffsetField { OFFSET, SECOND, ADVANCE, ANGLE, TAKEOUT, GAP }

/** Which leg of an elbow with two different legs faces the piece to cut. */
internal enum class ElbowLeg { SHORT, LONG }

internal const val OFFSET_WELD_GAP_MM = "2"
internal val OFFSET_DIAMETERS: List<Int> = ELBOW_45_3D_CATALOG.map { it.dn }

/**
 * Everything the quick offset page edits, kept as typed text so a half-typed number never
 * throws. [calculate] is the single place that turns it into a result.
 */
internal data class OffsetForm(
    val mode: OffsetMode = OffsetMode.PLAIN,
    val offset: String = "500",
    val second: String = "300",
    val advance: String = "800",
    val angle: String = "45",
    /** No selected fittings means that only centreline dimensions are requested. */
    val fittings: OffsetFittings? = OffsetFittings.WELDED_3D,
    val dn: Int = 50,
    val takeout: String = "",
    val gap: String = OFFSET_WELD_GAP_MM,
    val takeoutAngleDeg: Double? = null,
    val pipeKey: String? = null,
    val leg: ElbowLeg? = null,
) {
    private fun legZ(pipe: PipeCatalogSize?, angleDeg: Double): Double? =
        ElbowCatalog.findTwoLegged(pipe, angleDeg)?.let { elbow ->
            when (leg) {
                ElbowLeg.SHORT -> elbow.shortZMm
                ElbowLeg.LONG -> elbow.zMm
                null -> null
            }
        }

    /** Switching the fitting kind also switches the usual joint allowance. */
    fun withFittings(kind: OffsetFittings): OffsetForm =
        if (kind == fittings) this else copy(fittings = kind, gap = if (kind == OffsetFittings.WELDED_3D) OFFSET_WELD_GAP_MM else "0")

    /** A manual Z is a dimension of that particular elbow, even when the angle comes from H/X. */
    fun manualTakeoutAt(angleDeg: Double): String =
        if (takeoutAngleDeg != null && abs(angleDeg - takeoutAngleDeg) < 1e-9) takeout else ""

    /** Transfer the original two dimensions and the solved angle, never rounded labels or a fallback sketch. */
    fun drawingRequest(): IsoOffsetRequest? {
        val solved = calculate() as? OffsetOutcome.Ready ?: return null
        val result = solved.result
        val height = number(offset)?.takeIf { it in 0.0..500_000.0 } ?: return null
        val roll = if (mode == OffsetMode.ROLLING) {
            number(second)?.takeIf { it in 0.0..500_000.0 } ?: return null
        } else 0.0
        if (result.offsetMm < 1.0 || result.angleDeg !in 1.0..90.0) return null
        // A drawing with cuts needs at least 1 mm of straight pipe on each of its three legs.
        if (fittings != null && (result.cutLengthMm < 1.0 || solved.belowMinimum || result.takeoutMm + result.jointGapMm > 499_999.0)) return null
        return IsoOffsetRequest(
            heightMm = height,
            rollMm = roll,
            angleDeg = result.angleDeg,
            weldedDn = dn.takeIf { fittings == OffsetFittings.WELDED_3D },
            radiusMm = solved.radiusMm,
            takeoutMm = result.takeoutMm.takeIf { fittings == OffsetFittings.CUSTOM || fittings == OffsetFittings.CATALOGUE },
            gapMm = result.jointGapMm,
            pipeKey = pipeKey,
            // The drawing cannot look up which leg was meant, so that Z travels as a plain number.
            useCatalogueZ = fittings == OffsetFittings.CATALOGUE &&
                ElbowCatalog.find(SwissPipeLibrary.entry(pipeKey), result.angleDeg) != null,
        )
    }

    fun calculate(): OffsetOutcome {
        val first = number(offset) ?: return OffsetOutcome.Invalid(OffsetField.OFFSET)
        val side = if (mode == OffsetMode.ROLLING) {
            number(second) ?: return OffsetOutcome.Invalid(OffsetField.SECOND)
        } else {
            0.0
        }
        if (first < 0.0) return OffsetOutcome.Invalid(OffsetField.OFFSET)
        if (side < 0.0) return OffsetOutcome.Invalid(OffsetField.SECOND)
        if (first == 0.0 && side == 0.0) {
            return OffsetOutcome.Invalid(if (mode == OffsetMode.ROLLING) OffsetField.SECOND else OffsetField.OFFSET)
        }
        val angleDeg = when (mode) {
            OffsetMode.BY_ADVANCE -> {
                val run = number(advance)?.takeIf { it >= 0.0 } ?: return OffsetOutcome.Invalid(OffsetField.ADVANCE)
                offsetAngleForAdvanceDeg(first, run)
            }
            else -> number(angle)?.takeIf { it in 1.0..90.0 } ?: return OffsetOutcome.Invalid(OffsetField.ANGLE)
        }
        if (angleDeg < 1.0) return OffsetOutcome.Invalid(OffsetField.ADVANCE)
        val pipe = SwissPipeLibrary.entry(pipeKey)
        val radius = if (fittings == OffsetFittings.WELDED_3D) {
            if (pipeKey != null && (pipe?.familyId != "steel" || pipe.dn != dn)) {
                return OffsetOutcome.Invalid(OffsetField.TAKEOUT)
            }
            ELBOW_45_3D_CATALOG.firstOrNull { it.dn == dn }?.centerlineRadiusMm
                ?: return OffsetOutcome.Invalid(OffsetField.TAKEOUT)
        } else {
            null
        }
        val takeoutMm = when {
            fittings == null -> 0.0
            radius != null -> bendTakeoutMm(radius, angleDeg)
            fittings == OffsetFittings.CATALOGUE -> ElbowCatalog.find(pipe, angleDeg)?.zMm ?: legZ(pipe, angleDeg)
                ?: return OffsetOutcome.Invalid(OffsetField.TAKEOUT)
            else -> number(manualTakeoutAt(angleDeg))?.takeIf { it > 0.0 }
                ?: return OffsetOutcome.Invalid(OffsetField.TAKEOUT)
        }
        val gapMm = if (fittings == null) 0.0 else
            number(gap)?.takeIf { it >= 0.0 } ?: return OffsetOutcome.Invalid(OffsetField.GAP)
        val result = try {
            pipeOffset(PipeOffsetInput(first, side, angleDeg, takeoutMm, gapMm))
        } catch (_: CalculationException) {
            return OffsetOutcome.Invalid(OffsetField.OFFSET)
        }
        return OffsetOutcome.Ready(
            result = result,
            radiusMm = radius,
            minimumCutMm = if (fittings == OffsetFittings.CATALOGUE || fittings == OffsetFittings.CUSTOM)
                PressSpacing.minimumMm(pipe) else null,
            nearestStockAngle = nearestStandardOffsetAngle(angleDeg).takeIf { mode == OffsetMode.BY_ADVANCE },
        )
    }

    private fun number(value: String): Double? =
        value.trim().replace(',', '.').replace(" ", "")
            .takeIf { it.length <= 12 && it.all { c -> c.isDigit() || c == '.' } }
            ?.toDoubleOrNull()?.takeIf { it.isFinite() }
}

internal data class OffsetTableRow(val offsetMm: Int, val travelMm: Double, val advanceMm: Double, val cutMm: Double?)

private val OFFSET_TABLE_MM = (50..500 step 50) + (600..1_000 step 100) + listOf(1_200, 1_500, 2_000)

/** Ready lengths for the usual offsets with the pipe, elbow, angle and gap of this form. */
internal fun OffsetForm.table(): List<OffsetTableRow> = OFFSET_TABLE_MM.mapNotNull { offsetMm ->
    val ready = copy(mode = OffsetMode.PLAIN, offset = offsetMm.toString()).calculate() as? OffsetOutcome.Ready
        ?: return@mapNotNull null
    OffsetTableRow(offsetMm, ready.result.travelMm, ready.result.advanceMm,
        ready.result.cutLengthMm.takeIf { fittings != null && ready.hasUsableCut })
}

/** The three supplies a fitter chooses between first; the exact series is picked after that. */
internal enum class PipeBrand(private val families: Set<String>, private val start: Pair<String, String>) {
    NUSSBAUM(setOf("optipress", "optiflex", "pex"), "optipress" to "Aquaplus 1.4401/1.4404"),
    GEBERIT(setOf("mapress", "stainless", "flowfit", "mepla-pushfit", "geberit-pe", "silent-db20"), "mapress" to "Edelstahl 1.4401"),
    STEEL(setOf("steel"), "steel" to "EN 10220 · ŽP");

    /** The size of the first series closest to the current pipe, so that changing brand keeps the job. */
    fun closestTo(pipe: PipeCatalogSize?): PipeCatalogSize = SwissPipeLibrary.sizes(start.first, start.second)
        .minBy { abs(it.size.outsideMm - (pipe?.size?.outsideMm ?: 60.3)) }

    companion object {
        fun of(pipe: PipeCatalogSize?): PipeBrand? = entries.firstOrNull { pipe?.familyId in it.families }
    }
}

/** The bend a system sells as its right angle: drainage pipe has 88.5° instead of 90°. */
internal fun rightAngleFor(pipe: PipeCatalogSize?): String {
    val angles = ElbowCatalog.available(pipe).map { it.angleDeg }
    return if (90.0 !in angles && 88.5 in angles) "88.5" else "90"
}

/** The displayed precision is 0.1 mm. A tiny floating-point remainder must not produce a 0.0 mm cut. */
internal val PipeOffsetResult.hasDisplayableCut: Boolean get() = cutLengthMm >= 0.05

internal sealed interface OffsetOutcome {
    data class Ready(
        val result: PipeOffsetResult,
        /** Centreline radius when the take-out came from the welded elbow catalogue. */
        val radiusMm: Double?,
        /** For an offset fitted to the room along the run: the stock angle closest to the exact one. */
        val nearestStockAngle: Double?,
        /** Shortest piece the press tool can join at both ends, when the pipe system publishes one. */
        val minimumCutMm: Double? = null,
    ) : OffsetOutcome {
        val belowMinimum: Boolean get() = minimumCutMm != null && result.cutLengthMm + 1e-8 < minimumCutMm
        /**
         * Smallest offset that can be pressed: (2Z + 2g + shortest piece) × sin α. Null when no shortest
         * piece is published: a zero-length pipe is geometry, not something that can be built.
         */
        val smallestOffsetMm: Double? get() = minimumCutMm?.let {
            result.minimumOffsetMm + it * sin(Math.toRadians(result.angleDeg))
        }
        /** A cut may be shown only when the piece exists and can actually be pressed. */
        val hasUsableCut: Boolean get() = result.hasDisplayableCut && !belowMinimum
    }

    data class Invalid(val field: OffsetField) : OffsetOutcome
}

/** Chip and form text for a stock angle: 45 and 22.5, never 45.0. */
internal fun angleText(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
