package com.planruler.isometric

import com.planruler.model.*
import com.planruler.pipecalculator.EQUAL_TEE_CATALOG
import com.planruler.pipecalculator.ELBOW_45_3D_CATALOG
import com.planruler.pipecalculator.bendTakeoutMm
import java.util.Locale
import kotlin.math.abs

/**
 * Deductions of welded steel, from the same butt-weld tables and formula as the offset calculator.
 * Z runs from the axis intersection to the fitting's welding end; the weld gap is separate.
 */
object IsoWeld {
    const val MAX_GAP_MM = 10.0

    /** DN of a pipe chosen as steel. A DN alone never makes a pipe steel. */
    fun dn(spec: IsoPipeSpec): Int? = ELBOW_45_3D_CATALOG.firstOrNull {
        spec.libraryFamilyId == "steel" && it.dn == spec.nominalDiameter && it.outsideDiameterMm == spec.outsideDiameterMm
    }?.dn

    /** End of [pipe] at [node], or null when the joint is not made of equal welded steel pipes. */
    internal fun end(network: IsoNetwork, pipe: IsoPipe, node: IsoNodeId): IsoEndCut? {
        val dn = dn(pipe.spec) ?: return null
        val pipes = network.incident[node].orEmpty()
        if (pipes.any { it.spec.system != pipe.spec.system || dn(it.spec) != dn }) return null
        val gap = network.sheet.weldGapMm
        val directions = pipes.map { network.directionFrom(it, node) ?: return null }
        return when (pipes.size) {
            2 -> {
                val fitting = network.fittingAt(node) ?: return null
                // Two pipes butt welded in line share the one gap between them.
                if (fitting.kind == IsoFittingKind.COUPLING) {
                    return IsoEndCut(zMm = 0.0, automatic = true, kind = FittingKind.COUPLING, gapMm = gap / 2.0)
                }
                val angle = fitting.angleDeg?.takeIf { it in 1.0..90.0 + 1e-6 }?.coerceAtMost(90.0) ?: return null
                val radius = ELBOW_45_3D_CATALOG.first { it.dn == dn }.centerlineRadiusMm
                IsoEndCut("3D · DN $dn · R " + String.format(Locale.US, "%.1f", radius).removeSuffix(".0"),
                    bendTakeoutMm(radius, angle), automatic = true, gapMm = gap)
            }
            3 -> {
                val dots = listOf(0 to 1, 0 to 2, 1 to 2).map { (i, j) -> directions[i].dot(directions[j]) }.sorted()
                if (abs(dots[0] + 1.0) > 1e-7 || abs(dots[1]) > 1e-7 || abs(dots[2]) > 1e-7) return null
                val tee = EQUAL_TEE_CATALOG.firstOrNull { it.dn == dn } ?: return null
                IsoEndCut("T · DN $dn", tee.centerToEndMm, automatic = true, kind = FittingKind.TEE, gapMm = gap)
            }
            else -> null
        }
    }
}
