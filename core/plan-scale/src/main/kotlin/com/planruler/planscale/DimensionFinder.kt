package com.planruler.planscale

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A possible dimension line in the pixels of the analysed image. */
internal class Span(val x0: Double, val y0: Double, val x1: Double, val y1: Double)

/** Finds the dimension line above, below or on both sides of a horizontal number and its end marks. */
internal class DimensionFinder(private val ink: InkMap) {
    private class Trace(val y: DoubleArray, val across: IntArray, val full: BooleanArray, val length: Int)

    fun spans(text: TextLine): List<Span> {
        val h = text.height
        val cx = text.centreX.toInt()
        val out = mutableListOf<Span>()
        val rows = mutableListOf<Int>()
        fun scan(range: IntProgression) {
            var skip = 0
            for (y in range) {
                if (skip > 0) { skip--; continue }
                if (!ink.dark(cx, y) || !longRun(cx, y, (1.1 * h).toInt())) continue
                rows += y
                skip = max(2, h / 4)
            }
        }
        scan(text.bottom + 1..text.bottom + (1.5 * h).toInt())
        scan(text.top - 1 downTo text.top - (1.5 * h).toInt())
        for (y in rows) out += segment(text, cx, cx, y, h)
        if (rows.isEmpty()) {
            // The number interrupts its own line.
            val mid = (text.top + text.bottom) / 2
            val l = text.left - (.45 * h).toInt()
            val r = text.right + (.45 * h).toInt()
            for (dy in 0..h / 4) for (y in setOf(mid - dy, mid + dy)) {
                if (out.isEmpty() && ink.dark(l, y) && (ink.dark(r, y) || ink.dark(r, y - 1) || ink.dark(r, y + 1))) {
                    out += segment(text, l, r, y, h)
                }
            }
        }
        return out
    }

    private fun longRun(cx: Int, y: Int, need: Int): Boolean {
        var total = 0
        for (dir in intArrayOf(-1, 1)) {
            var yy = y
            var gap = 0
            var x = cx
            while (total < 2 * need && abs(x - cx) < need) {
                x += dir
                when {
                    ink.dark(x, yy) -> gap = 0
                    ink.dark(x, yy - 1) -> { yy--; gap = 0 }
                    ink.dark(x, yy + 1) -> { yy++; gap = 0 }
                    else -> if (++gap > 2) break
                }
                total++
            }
        }
        return total >= need
    }

    private fun trace(startX: Int, startY: Int, dir: Int, h: Int): Trace {
        val limit = if (dir > 0) ink.width - startX else startX + 1
        val ys = DoubleArray(limit)
        val across = IntArray(limit)
        val full = BooleanArray(limit)
        val thick = max(3, (.3 * h).toInt())
        val reach = max(4, (.5 * h).toInt())
        val maxGap = max(3, h / 4)
        var centre = startY.toDouble()
        var gap = 0
        var n = 0
        val widths = IntArray(limit)
        var measured = 0
        for (i in 0 until limit) {
            val x = startX + i * dir
            var y = centre.toInt()
            if (!ink.dark(x, y)) y = if (ink.dark(x, y + 1)) y + 1 else if (ink.dark(x, y - 1)) y - 1 else Int.MIN_VALUE
            if (y == Int.MIN_VALUE) {
                if (++gap > maxGap) break
            } else {
                gap = 0
                var a = y
                var b = y
                while (y - a <= thick && ink.dark(x, a - 1)) a--
                while (b - y <= thick && ink.dark(x, b + 1)) b++
                widths[measured++] = b - a + 1
                // Follow the line centre only where nothing crosses it.
                if (b - a < thick) centre += ((a + b) / 2.0 + .5 - centre).coerceIn(-1.0, 1.0) * .25
            }
            ys[i] = centre
            n = i + 1
        }
        // Ink counts as crossing only beyond the stroke itself, whose edges are jagged on a tilted line.
        val stroke = widths.copyOf(measured).also { it.sort() }.let { if (it.isEmpty()) 1 else it[it.size / 2] }
        val clear = stroke / 2 + 2
        for (i in 0 until n) {
            val x = startX + i * dir
            val c = ys[i].toInt()
            var count = 0
            var runUp = 0
            var runDown = 0
            for (d in clear..clear + reach) {
                if (ink.dark(x, c - d)) { count++; if (runUp == d - clear) runUp++ }
                if (ink.dark(x, c + d)) { count++; if (runDown == d - clear) runDown++ }
            }
            across[i] = count
            full[i] = max(runUp, runDown) >= .8 * reach
        }
        return Trace(ys, across, full, n)
    }

    /** End marks along a trace: extension lines, slashes, dots and arrows leave ink across the line. */
    private fun marks(t: Trace, h: Int, limit: Int): List<Pair<Double, Double>> {
        val r = max(1, (.32 * h).toInt())
        val need = max(4.0, .5 * h)
        val out = mutableListOf<Pair<Double, Double>>()
        var i = 0
        fun sum(at: Int): Int { var s = 0; for (k in max(0, at - r)..min(t.length - 1, at + r)) s += t.across[k]; return s }
        while (i < t.length && out.size < limit) {
            if (sum(i) < need) { i++; continue }
            // Climb to the local maximum, then take the centre of the crossing ink.
            var best = i
            var bestSum = sum(i)
            var k = i + 1
            while (k < t.length && k <= best + r) { val s = sum(k); if (s > bestSum) { best = k; bestSum = s }; k++ }
            var weight = .0
            var moment = .0
            val span = max(0, best - r)..min(t.length - 1, best + r)
            val strong = span.any { t.full[it] }
            for (x in span) {
                val v = if (strong) (if (t.full[x]) 1.0 else .0) else t.across[x].toDouble()
                weight += v
                moment += v * x
            }
            if (weight > 0) out += moment / weight to t.y[best]
            i = best + 2 * r + 1
        }
        return out
    }

    private fun segment(text: TextLine, leftStart: Int, rightStart: Int, y: Int, h: Int): List<Span> {
        val lefts = marks(trace(leftStart, y, -1, h), h, 5)
        val rights = marks(trace(rightStart, y, 1, h), h, 5)
        val out = mutableListOf<Span>()
        for ((l, ly) in lefts) for ((r, ry) in rights) {
            val x0 = leftStart - l + .5
            val x1 = rightStart + r + .5
            val length = x1 - x0
            if (length < max(.85 * text.width, 1.5 * h)) continue
            // The number stands near the middle of its own segment.
            if (abs((x0 + x1) / 2 - text.centreX) > .1 * length + .35 * h) continue
            out += Span(x0, ly, x1, ry)
        }
        return out.take(8)
    }
}
