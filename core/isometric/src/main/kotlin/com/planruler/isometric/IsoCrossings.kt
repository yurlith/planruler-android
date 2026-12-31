package com.planruler.isometric

import com.planruler.model.IsoPipeId
import com.planruler.model.IsometricSheet
import kotlin.math.abs

/** A crossing on paper is not a network joint. Later pipes are drawn over earlier ones. */
data class IsoCrossing(val under: IsoPipeId, val over: IsoPipeId, val point: P2, val underFraction: Double, val sine: Double)

object IsoCrossings {
    fun of(sheet: IsometricSheet): List<IsoCrossing> {
        val projection = IsoProjection.of(sheet.projection)
        val points = sheet.nodes.associate { it.id to projection.project(it.position) }
        val result = mutableListOf<IsoCrossing>()
        sheet.pipes.forEachIndexed { i, under ->
            val a = points[under.from] ?: return@forEachIndexed
            val b = points[under.to] ?: return@forEachIndexed
            val u = b - a
            for (j in i + 1 until sheet.pipes.size) {
                val over = sheet.pipes[j]
                if (under.from == over.from || under.from == over.to || under.to == over.from || under.to == over.to) continue
                val c = points[over.from] ?: continue
                val d = points[over.to] ?: continue
                val v = d - c
                val cross = u.cross(v)
                if (abs(cross) < 1e-9) continue
                val t = (c - a).cross(v) / cross
                val s = (c - a).cross(u) / cross
                if (t < -1e-6 || t > 1 + 1e-6 || s < -1e-6 || s > 1 + 1e-6) continue
                result += IsoCrossing(under.id, over.id, a + u * t, t, abs(cross) / (u.length * v.length))
            }
        }
        return result
    }

    /** Visible portions of an underpassing run; works in screen pixels or drawing millimetres. */
    fun visibleRanges(pipeId: IsoPipeId, projectedLength: Double, crossings: List<IsoCrossing>, halfGap: (IsoCrossing) -> Double): List<Pair<Double, Double>> {
        if (projectedLength <= 1e-9) return emptyList()
        val gaps = crossings.filter { it.under == pipeId }.map {
            val half = (halfGap(it) / it.sine.coerceAtLeast(.1) / projectedLength).coerceAtMost(.2)
            (it.underFraction - half).coerceAtLeast(0.0) to (it.underFraction + half).coerceAtMost(1.0)
        }.sortedBy { it.first }
        var cursor = 0.0
        val ranges = mutableListOf<Pair<Double, Double>>()
        gaps.forEach { (from, to) ->
            if (from > cursor) ranges += cursor to from
            cursor = maxOf(cursor, to)
        }
        if (cursor < 1.0) ranges += cursor to 1.0
        return ranges
    }
}
