package com.planruler.planscale

import kotlin.math.max
import kotlin.math.min

/** Dark strokes of the sheet, separated from paper by comparing with the local brightness. */
internal class InkMap(val width: Int, val height: Int, val ink: BooleanArray) {
    /** Takes thin horizontal lines out: in a blurred photo a number often touches its dimension line. */
    fun withoutRules(): InkMap {
        val out = ink.copyOf()
        for (y in 0 until height) {
            var x = 0
            while (x < width) {
                if (!ink[y * width + x]) { x++; continue }
                val from = x
                while (x < width && ink[y * width + x]) x++
                val length = x - from
                if (length < 28) continue
                // Median thickness over a few probes: digits standing on the line do not count.
                val probes = IntArray(9) { k ->
                    val px = from + length * (k + 1) / 10
                    var a = y
                    var b = y
                    while (y - a < 24 && dark(px, a - 1)) a--
                    while (b - y < 24 && dark(px, b + 1)) b++
                    b - a + 1
                }
                probes.sort()
                val thick = probes[3]
                if (length < 12 * thick) continue
                java.util.Arrays.fill(out, y * width + from, y * width + x, false)
            }
        }
        return InkMap(width, height, out)
    }

    /** Clears the box of a number together with the blur around it. */
    fun erase(line: TextLine) {
        val pad = max(1, line.height / 12)
        for (y in max(0, line.top - pad)..min(height - 1, line.bottom + pad)) {
            java.util.Arrays.fill(ink, y * width + max(0, line.left - pad), y * width + min(width - 1, line.right + pad) + 1, false)
        }
    }

    fun dark(x: Int, y: Int) = x in 0 until width && y in 0 until height && ink[y * width + x]

    class Layers(val glyphs: List<InkMap>, val hairlines: InkMap)

    companion object {
        /**
         * Glyphs and hairlines. Thin lines lose most of their contrast in a photo. A light smoothing and
         * a small window keep them, and the threshold follows the measured noise of the photo.
         */
        fun of(image: GrayImage): Layers {
            val w = image.width
            val h = image.height
            val soft = GrayImage(w, h)
            for (y in 0 until h) {
                val a = max(0, y - 1)
                val b = min(h - 1, y + 1)
                for (x in 0 until w) {
                    val l = max(0, x - 1)
                    val r = min(w - 1, x + 1)
                    val sum = image.at(l, a) + 2 * image.at(x, a) + image.at(r, a) +
                        2 * image.at(l, y) + 4 * image.at(x, y) + 2 * image.at(r, y) +
                        image.at(l, b) + 2 * image.at(x, b) + image.at(r, b)
                    soft.pixels[y * w + x] = ((sum + 8) / 16).toByte()
                }
            }
            val histogram = IntArray(256)
            var n = 0
            for (y in 4 until h - 4 step 5) for (x in 4 until w - 4 step 5) {
                histogram[kotlin.math.abs(soft.at(x, y) - (soft.at(x - 4, y) + soft.at(x + 4, y)) / 2)]++
                n++
            }
            var noise = 0
            var seen = histogram[0]
            while (noise < 255 && seen < n / 2) seen += histogram[++noise]
            val glyphs = threshold(soft, max(8, max(w, h) / 160), .95, max(3.0, 2.0 * noise))
            // Small print needs the untouched pixels, faint print the smoothed ones.
            val crisp = threshold(image, max(8, max(w, h) / 160), .88, 3.0)
            return Layers(listOf(crisp, glyphs), threshold(soft, 9, 1.0, max(4.0, 2.6 * noise)))
        }

        /** A shadow or a lamp changes the paper slowly, so the window mean follows it. Memory is one row. */
        private fun threshold(image: GrayImage, r: Int, factor: Double, offset: Double): InkMap {
            val w = image.width
            val h = image.height
            val out = BooleanArray(w * h)
            val columns = IntArray(w)
            for (y in 0 until min(r, h)) for (x in 0 until w) columns[x] += image.at(x, y)
            for (y in 0 until h) {
                if (y + r < h) for (x in 0 until w) columns[x] += image.at(x, y + r)
                if (y - r - 1 >= 0) for (x in 0 until w) columns[x] -= image.at(x, y - r - 1)
                val rows = min(h - 1, y + r) - max(0, y - r) + 1
                var sum = 0L
                for (x in 0 until min(r, w)) sum += columns[x]
                for (x in 0 until w) {
                    if (x + r < w) sum += columns[x + r]
                    if (x - r - 1 >= 0) sum -= columns[x - r - 1]
                    val count = rows * (min(w - 1, x + r) - max(0, x - r) + 1)
                    val mean = sum.toDouble() / count
                    out[y * w + x] = image.at(x, y) < mean * factor - offset
                }
            }
            return InkMap(w, h, out)
        }
    }
}

/** An 8-connected blob. [runs] holds y, first x, last x triples. */
internal class Blob(val left: Int, val top: Int, val right: Int, val bottom: Int, val area: Int, val runs: IntArray) {
    val width get() = right - left + 1
    val height get() = bottom - top + 1
}

/** Connected blobs no larger than [limit] in either direction; long lines are not of interest here. */
internal fun InkMap.blobs(limit: Int): List<Blob> {
    var runs = IntArray(3 * 4096)
    var n = 0
    var parent = IntArray(4096)
    fun find(i: Int): Int {
        var a = i
        while (parent[a] != a) { parent[a] = parent[parent[a]]; a = parent[a] }
        return a
    }
    var previousStart = 0
    var previousEnd = 0
    for (y in 0 until height) {
        val start = n
        var x = 0
        val row = y * width
        var p = previousStart
        while (x < width) {
            if (!ink[row + x]) { x++; continue }
            val from = x
            while (x < width && ink[row + x]) x++
            val to = x - 1
            if (3 * n + 3 > runs.size) runs = runs.copyOf(runs.size * 2)
            if (n == parent.size) parent = parent.copyOf(n * 2)
            runs[3 * n] = y; runs[3 * n + 1] = from; runs[3 * n + 2] = to
            parent[n] = n
            while (p < previousEnd && runs[3 * p + 2] < from - 1) p++
            var q = p
            while (q < previousEnd && runs[3 * q + 1] <= to + 1) {
                val a = find(q)
                val b = find(n)
                if (a != b) parent[max(a, b)] = min(a, b)
                q++
            }
            n++
        }
        previousStart = start
        previousEnd = n
    }
    val count = IntArray(n)
    val left = IntArray(n) { Int.MAX_VALUE }
    val right = IntArray(n) { -1 }
    val top = IntArray(n) { Int.MAX_VALUE }
    val bottom = IntArray(n) { -1 }
    val area = IntArray(n)
    for (i in 0 until n) {
        val r = find(i)
        count[r]++
        left[r] = min(left[r], runs[3 * i + 1]); right[r] = max(right[r], runs[3 * i + 2])
        top[r] = min(top[r], runs[3 * i]); bottom[r] = max(bottom[r], runs[3 * i])
        area[r] += runs[3 * i + 2] - runs[3 * i + 1] + 1
    }
    val own = arrayOfNulls<IntArray>(n)
    val filled = IntArray(n)
    for (i in 0 until n) {
        val r = find(i)
        if (right[r] - left[r] >= limit || bottom[r] - top[r] >= limit || area[r] < 2) continue
        val target = own[r] ?: IntArray(3 * count[r]).also { own[r] = it }
        System.arraycopy(runs, 3 * i, target, filled[r], 3)
        filled[r] += 3
    }
    return (0 until n).mapNotNull { r -> own[r]?.let { Blob(left[r], top[r], right[r], bottom[r], area[r], it) } }
}
