package com.planruler.feature.workspace

import com.planruler.document.api.RenderedPage
import com.planruler.model.DocPoint
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Optional bright paper detector. Corners just seed the search. Fit each edge to many independent
 * foreground crossings, then intersect adjacent lines. Reject clipped or poorly supported edges.
 */
internal object PhotoSheetEdges {
    private data class Line(val a: Double, val b: Double, val c: Double) {
        fun intersection(other: Line): DocPoint? {
            val det = a * other.b - b * other.a
            if (abs(det) < .2) return null
            return DocPoint((c * other.b - b * other.c) / det, (a * other.c - c * other.a) / det)
        }
    }

    fun detect(page: RenderedPage): List<DocPoint>? {
        val width = page.pixelWidth
        val height = page.pixelHeight
        if (minOf(width, height) < 96) return null
        fun luma(x: Int, y: Int): Int {
            val rgb = page.argb[y * width + x]
            return ((rgb shr 16 and 255) * 77 + (rgb shr 8 and 255) * 150 + (rgb and 255) * 29) shr 8
        }
        val step = maxOf(1, maxOf(width, height) / 420)
        val border = mutableListOf<Int>()
        for (x in 0 until width step step) {
            border += luma(x, 0)
            border += luma(x, height - 1)
        }
        for (y in 0 until height step step) {
            border += luma(0, y)
            border += luma(width - 1, y)
        }
        border.sort()
        val dark = border[border.size / 2]
        val samples = IntArray(256)
        var count = 0
        for (y in 0 until height step step) for (x in 0 until width step step) {
            samples[luma(x, y)]++
            count++
        }
        var bright = 255
        var remaining = count / 5
        while (bright > 0 && remaining > samples[bright]) remaining -= samples[bright--]
        if (bright - dark < 40) return null
        val threshold = (dark + bright) / 2.0
        val seed = Array(4) { DocPoint(.0, .0) }
        val extreme = DoubleArray(4) { Double.NEGATIVE_INFINITY }
        val signs = listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1)
        for (y in step until height - step step step) for (x in step until width - step step step) {
            if (luma(x, y) < threshold || luma(x - step, y) < threshold || luma(x + step, y) < threshold ||
                luma(x, y - step) < threshold || luma(x, y + step) < threshold
            ) continue
            for (i in signs.indices) {
                val score = x.toDouble() * signs[i].first / width + y.toDouble() * signs[i].second / height
                if (score > extreme[i]) {
                    extreme[i] = score
                    seed[i] = DocPoint(x + .5, y + .5)
                }
            }
        }
        fun fit(p: DocPoint, q: DocPoint): Line? {
            val length = hypot(p.x - q.x, p.y - q.y)
            if (length < .15 * minOf(width, height)) return null
            val ux = (q.x - p.x) / length
            val uy = (q.y - p.y) / length
            val radius = maxOf(6, (minOf(width, height) * .035).roundToInt())
            val crossings = mutableListOf<DocPoint>()
            for (k in 4..96) {
                val along = length * k / 100
                val x = p.x + ux * along
                val y = p.y + uy * along
                var previous = -1
                for (r in -radius..radius) {
                    val px = (x - r * uy).toInt()
                    val py = (y + r * ux).toInt()
                    if (px !in 0 until width || py !in 0 until height) continue
                    val level = luma(px, py)
                    if (previous >= 0 && previous < threshold && level >= threshold) {
                        val edge = r - 1 + (threshold - previous) / (level - previous)
                        crossings += DocPoint(along, edge)
                        break
                    }
                    previous = level
                }
            }
            // Trim outlying crossings from print, shadows and spots, then regress in the edge frame.
            var inliers = crossings.toList()
            var slope = 0.0
            var intercept = 0.0
            for (pass in 0..2) {
                if (inliers.size < 65) return null
                val mx = inliers.sumOf { it.x } / inliers.size
                val my = inliers.sumOf { it.y } / inliers.size
                slope = inliers.sumOf { (it.x - mx) * (it.y - my) } / inliers.sumOf { (it.x - mx) * (it.x - mx) }
                intercept = my - slope * mx
                val tolerance = if (pass == 0) maxOf(2.0, radius * .3) else maxOf(1.5, radius * .1)
                inliers = crossings.filter { abs(it.y - slope * it.x - intercept) < tolerance }
            }
            if (inliers.size < 65 || abs(slope) > .12) return null
            val a = -uy - slope * ux
            val b = ux - slope * uy
            return Line(a, b, a * p.x + b * p.y + intercept)
        }
        val lines = List(4) { i -> fit(seed[i], seed[(i + 1) % 4]) ?: return null }
        val result = List(4) { i ->
            val point = lines[(i + 3) % 4].intersection(lines[i]) ?: return null
            DocPoint(point.x / width, point.y / height)
        }
        return PhotoPlane.from(result)?.corners
    }
}
