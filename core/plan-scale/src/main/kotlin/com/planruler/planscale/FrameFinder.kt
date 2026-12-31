package com.planruler.planscale

import com.planruler.model.DocPoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A frame for a close-up without sheet edges. Walls and dimension lines of a plan run in two
 * perpendicular directions; their vanishing points define the tilt of the camera.
 */
object FrameFinder {
    internal class Segment(val x0: Double, val y0: Double, val x1: Double, val y1: Double) {
        val length = hypot(x1 - x0, y1 - y0)
        val angle = atan2(y1 - y0, x1 - x0)
    }

    fun find(photo: GrayImage): List<DocPoint>? {
        val small = photo.reduced(max(1, max(photo.width, photo.height) / 1400))
        val segments = segments(small)
        if (segments.size < 12) return null
        // The strongest direction, then the one roughly across it.
        val bins = DoubleArray(90)
        for (s in segments) bins[(((Math.toDegrees(s.angle) % 180 + 180) % 180) / 2).toInt().coerceIn(0, 89)] += s.length
        fun mass(bin: Int, r: Int) = (-r..r).sumOf { bins[((bin + it) % 90 + 90) % 90] }
        val first = (0 until 90).maxBy { mass(it, 3) }
        val second = (first + 25..first + 65).maxBy { mass(it, 3) } % 90
        fun near(bin: Int) = segments.filter {
            val d = abs((((Math.toDegrees(it.angle) - bin * 2 - 1) % 180) + 270) % 180 - 90)
            d < 16
        }
        val cx = small.width / 2.0
        val cy = small.height / 2.0
        val scale = max(cx, cy)
        val a = vanishing(near(first), cx, cy, scale) ?: return null
        val b = vanishing(near(second), cx, cy, scale) ?: return null
        // The flatter direction at the photo centre becomes horizontal.
        val (hor, ver) = if (slope(a) <= slope(b)) a to b else b to a
        return frame(hor, ver, cx / scale, cy / scale)
    }

    private fun slope(v: DoubleArray) = abs(v[1]) / (abs(v[0]) + 1e-12)

    /** Homogeneous vanishing point in coordinates centred on the photo and divided by [scale]. */
    private fun vanishing(segments: List<Segment>, cx: Double, cy: Double, scale: Double): DoubleArray? {
        if (segments.size < 5) return null
        val s = segments.sortedByDescending { it.length }.take(160)
        class L(val n: DoubleArray, val mx: Double, val my: Double, val dx: Double, val dy: Double, val w: Double)
        val lines = s.map {
            val x0 = (it.x0 - cx) / scale; val y0 = (it.y0 - cy) / scale
            val x1 = (it.x1 - cx) / scale; val y1 = (it.y1 - cy) / scale
            val n = doubleArrayOf(y0 - y1, x1 - x0, x0 * y1 - x1 * y0)
            val k = hypot(n[0], n[1])
            L(DoubleArray(3) { i -> n[i] / k }, (x0 + x1) / 2, (y0 + y1) / 2, (x1 - x0) / k, (y1 - y0) / k, k)
        }
        fun error(v: DoubleArray, l: L): Double {
            val dx = v[0] - v[2] * l.mx
            val dy = v[1] - v[2] * l.my
            return abs(dx * l.dy - dy * l.dx) / (hypot(dx, dy) + 1e-12)
        }
        var best: DoubleArray? = null
        var bestScore = .0
        val top = lines.take(45)
        for (i in top.indices) for (j in 0 until i) {
            val v = cross(top[i].n, top[j].n)
            val norm = sqrt(v.sumOf { it * it })
            if (norm < 1e-7) continue
            for (k in 0..2) v[k] /= norm
            var score = .0
            for (l in lines) { val e = error(v, l); if (e < .008) score += l.w * (1 - e / .008) }
            if (score > bestScore) { bestScore = score; best = v }
        }
        var v = best ?: return null
        var inliers = lines
        repeat(4) {
            inliers = lines.filter { l -> error(v, l) < .008 }
            if (inliers.size < 5) return null
            v = smallest(inliers.map { it.n to it.w }) ?: return null
        }
        if (inliers.sumOf { it.w } < .45 * lines.sumOf { it.w }) return null
        return v
    }

    private fun cross(a: DoubleArray, b: DoubleArray) =
        doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

    /** Unit vector closest to all weighted planes: inverse iteration on the 3x3 normal matrix. */
    private fun smallest(planes: List<Pair<DoubleArray, Double>>): DoubleArray? {
        val m = Array(3) { DoubleArray(3) }
        for ((n, w) in planes) for (i in 0..2) for (j in 0..2) m[i][j] += w * w * n[i] * n[j]
        val trace = m[0][0] + m[1][1] + m[2][2]
        for (i in 0..2) m[i][i] += 1e-10 * trace
        val r0 = cross(m[1], m[2])
        val r1 = cross(m[2], m[0])
        val r2 = cross(m[0], m[1])
        var v = doubleArrayOf(.5, .6, .62)
        repeat(60) {
            val next = DoubleArray(3) { i -> r0[i] * v[0] + r1[i] * v[1] + r2[i] * v[2] }
            val k = sqrt(next.sumOf { it * it })
            if (!(k > 0)) return null
            v = DoubleArray(3) { i -> next[i] / k }
        }
        return v
    }

    /** The largest rectangle of the plane, seen as a quadrilateral, that fits into the photo. */
    private fun frame(hor: DoubleArray, ver: DoubleArray, halfW: Double, halfH: Double): List<DocPoint>? {
        fun oriented(v: DoubleArray, axis: Int): DoubleArray {
            val k = hypot(v[0], v[1]) * if (v[axis] < 0) -1 else 1
            return if (abs(k) < 1e-9) v else DoubleArray(3) { v[it] / k }
        }
        val h = oriented(hor, 0)
        val v = oriented(ver, 1)
        // Plane point (s, t) is seen at centre + s * h + t * v in homogeneous coordinates.
        fun see(s: Double, t: Double): DoubleArray? {
            val z = 1 + s * h[2] + t * v[2]
            if (z < .15) return null
            return doubleArrayOf((s * h[0] + t * v[0]) / z, (s * h[1] + t * v[1]) / z)
        }
        fun inside(s: Double, t: Double) = see(s, t)?.let { abs(it[0]) <= halfW * .998 && abs(it[1]) <= halfH * .998 } == true
        val sides = doubleArrayOf(-.05, -.05, .05, .05)
        fun fits() = inside(sides[0], sides[1]) && inside(sides[2], sides[1]) && inside(sides[2], sides[3]) && inside(sides[0], sides[3])
        if (!fits()) return null
        val open = BooleanArray(4) { true }
        while (open.any { it }) for (i in 0..3) if (open[i]) {
            val before = sides[i]
            sides[i] += if (i < 2) -.01 else .01
            if (abs(sides[i]) > 6 || !fits()) { sides[i] = before; open[i] = false }
        }
        return listOf(0 to 1, 2 to 1, 2 to 3, 0 to 3).map { (i, j) ->
            val p = see(sides[i], sides[j]) ?: return null
            DocPoint((p[0] / halfW + 1) / 2, (p[1] / halfH + 1) / 2)
        }
    }

    /** Straight edges by region growing over the gradient direction. */
    internal fun segments(image: GrayImage): List<Segment> {
        val w = image.width
        val h = image.height
        val angle = FloatArray(w * h)
        val strength = IntArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val gx = image.at(x + 1, y) - image.at(x - 1, y)
            val gy = image.at(x, y + 1) - image.at(x, y - 1)
            val s = abs(gx) + abs(gy)
            if (s < 26) continue
            strength[y * w + x] = min(s, 511)
            angle[y * w + x] = atan2(gy.toDouble(), gx.toDouble()).toFloat()
        }
        val order = Array(8) { mutableListOf<Int>() }
        for (i in strength.indices) if (strength[i] > 0) order[7 - strength[i] / 64] += i
        val used = BooleanArray(w * h)
        val queue = IntArray(w * h)
        val out = mutableListOf<Segment>()
        val least = .035 * max(w, h)
        for (bucket in order) for (seed in bucket) {
            if (used[seed]) continue
            var n = 0
            queue[n++] = seed
            used[seed] = true
            var sx = cos(angle[seed].toDouble())
            var sy = sin(angle[seed].toDouble())
            var direction = angle[seed].toDouble()
            var i = 0
            while (i < n) {
                val p = queue[i++]
                for (dy in -1..1) for (dx in -1..1) {
                    val q = p + dy * w + dx
                    if (q < 0 || q >= used.size || used[q] || strength[q] == 0) continue
                    var d = abs(angle[q] - direction) % (2 * PI)
                    if (d > PI) d = 2 * PI - d
                    if (d > PI / 9) continue
                    used[q] = true
                    queue[n++] = q
                    sx += cos(angle[q].toDouble())
                    sy += sin(angle[q].toDouble())
                    direction = atan2(sy, sx)
                }
            }
            if (n < least) continue
            var mx = .0; var my = .0; var mass = .0
            for (k in 0 until n) { val g = strength[queue[k]]; mass += g; mx += g * (queue[k] % w).toDouble(); my += g * (queue[k] / w).toDouble() }
            mx /= mass; my /= mass
            var xx = .0; var yy = .0; var xy = .0
            for (k in 0 until n) {
                val g = strength[queue[k]]; val x = queue[k] % w - mx; val y = queue[k] / w - my
                xx += g * x * x; yy += g * y * y; xy += g * x * y
            }
            val theta = .5 * atan2(2 * xy, xx - yy)
            val ux = cos(theta); val uy = sin(theta)
            var lo = .0; var hi = .0; var wide = .0
            for (k in 0 until n) {
                val x = queue[k] % w - mx; val y = queue[k] / w - my
                val t = x * ux + y * uy
                lo = min(lo, t); hi = max(hi, t); wide = max(wide, abs(x * uy - y * ux))
            }
            if (hi - lo < least || wide > max(2.5, .02 * (hi - lo))) continue
            out += Segment(mx + lo * ux + .5, my + lo * uy + .5, mx + hi * ux + .5, my + hi * uy + .5)
        }
        return out
    }
}
