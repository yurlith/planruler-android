package com.planruler.feature.workspace

import com.planruler.isometric.IsoAxis
import com.planruler.isometric.Vec3
import com.planruler.pipecalculator.PipeOffsetInput
import com.planruler.pipecalculator.PipeOffsetResult
import com.planruler.pipecalculator.bendTakeoutMm
import com.planruler.pipecalculator.pipeOffset

internal data class IsometricOffsetDraft(
    val height: String = "500",
    val angle: Double = 45.0,
    val radius: String = "76",
    val gap: String = "2",
    val lead: String = "300",
    val tail: String = "300",
    val forward: IsoAxis = IsoAxis.EAST,
    val towards: IsoAxis = IsoAxis.UP,
) {
    fun plan(): IsometricOffsetPlan? = runCatching {
        require(kotlin.math.abs(forward.unit.dot(towards.unit)) < 1e-9)
        fun parse(value: String) = value.trim().replace(',', '.').toDouble().also {
            require(it.isFinite() && it in 0.0..500_000.0)
        }
        val h = parse(height)
        val r = parse(radius)
        val g = parse(gap)
        val before = parse(lead)
        val after = parse(tail)
        val result = pipeOffset(PipeOffsetInput(h, angleDeg = angle, takeoutMm = bendTakeoutMm(r, angle), jointGapMm = g))
        val cuts = listOf(before - result.takeoutMm - g, result.cutLengthMm, after - result.takeoutMm - g)
        require(cuts.all { it.isFinite() && it >= 1.0 })
        IsometricOffsetPlan(
            listOf(forward.unit * before, forward.unit * result.advanceMm + towards.unit * h, forward.unit * after),
            cuts, result,
        )
    }.getOrNull()
}

internal data class IsometricOffsetPlan(val deltas: List<Vec3>, val cuts: List<Double>, val geometry: PipeOffsetResult)

/** Numeric entry has the same physical limit at every zoom level. */
internal fun isometricTypedLength(value: String): Double? = value.trim().replace(',', '.').toDoubleOrNull()
    ?.takeIf { it.isFinite() && it in 1.0..500_000.0 }
