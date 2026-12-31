package com.planruler.planscale

import com.planruler.model.DocPoint
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class DrawingUnit(val millimetres: Double) { MILLIMETRE(1.0), CENTIMETRE(10.0), METRE(1000.0) }

/** A segment in fractions of the photo. */
data class PhotoSegment(val from: DocPoint, val to: DocPoint)

/** A number read from the plan and the dimension lines it may describe. */
data class PlanDimension(val text: String, val confidence: Double, val segments: List<PhotoSegment>) {
    val value: Double? get() = text.toDoubleOrNull()

    /** Metres carry a decimal point, a single decimal also occurs in centimetres, whole numbers are mm or cm. */
    internal val units: List<DrawingUnit> get() = when {
        '.' !in text -> listOf(DrawingUnit.MILLIMETRE, DrawingUnit.CENTIMETRE)
        text.substringAfter('.').length == 1 -> listOf(DrawingUnit.METRE, DrawingUnit.CENTIMETRE)
        else -> listOf(DrawingUnit.METRE)
    }
}

/** Everything read from the photo. It does not depend on the frame, which the person may still move. */
data class PlanReading(val dimensions: List<PlanDimension>, val ratios: List<Int>)

enum class ScaleTrust {
    /** Several independent dimensions agree in both directions. */
    AGREED,
    /** Few dimensions, one direction only or a noticeable spread. Must be checked. */
    CHECK,
}

data class UsedDimension(val dimension: PlanDimension, val segment: PhotoSegment, val realMm: Double, val measuredMm: Double) {
    val error get() = measuredMm / realMm - 1
}

data class PlanScale(
    /** Real size of the framed area. */
    val widthMm: Double,
    val heightMm: Double,
    val used: List<UsedDimension>,
    val ignored: Int,
    /** Largest deviation of a used dimension after fitting, as a fraction. */
    val spread: Double,
    val trust: ScaleTrust,
    /** The drawing contains whole numbers only, and nothing proves whether they are mm or cm. */
    val unitUncertain: Boolean,
    val unit: DrawingUnit,
    /** Printed ratio that fits a standard paper size, when one was read. */
    val ratio: Int?,
)

object PlanScaleSolver {
    private const val WINDOW = .02
    private const val INLIER = .012
    private val iso = listOf(210.0 to 297.0, 297.0 to 420.0, 420.0 to 594.0, 594.0 to 841.0, 841.0 to 1189.0)

    private class Vote(val dim: Int, val unit: DrawingUnit, val span: Int, val vertical: Boolean, val length: Double, val real: Double) {
        val log = ln(real / length)
    }

    /**
     * @param aspect physical width / height of the frame when it is known (a whole ISO sheet or camera data).
     * @param excluded dimensions the person has switched off.
     * @param integers unit the person has chosen for whole numbers.
     */
    fun solve(
        map: PlaneMap, aspect: Double?, sheet: Boolean, reading: PlanReading, photoWidth: Int, photoHeight: Int,
        excluded: Set<Int> = emptySet(), integers: DrawingUnit? = null,
    ): PlanScale? {
        val w = 1000.0
        // Without a known aspect the photo itself gives a first guess, good to some ten per cent.
        fun d(u0: Double, v0: Double, u1: Double, v1: Double): Double {
            val a = map.toPhoto(u0, v0)
            val b = map.toPhoto(u1, v1)
            return hypot((a.x - b.x) * photoWidth, (a.y - b.y) * photoHeight)
        }
        val h = if (aspect != null) w / aspect else w * d(.5, .0, .5, 1.0) / d(.0, .5, 1.0, .5)
        val votes = mutableListOf<Vote>()
        reading.dimensions.forEachIndexed { i, dim ->
            val value = dim.value ?: return@forEachIndexed
            if (i in excluded || value <= 0) return@forEachIndexed
            dim.segments.forEachIndexed { s, segment ->
                val a = map.toPlane(segment.from)
                val b = map.toPlane(segment.to)
                val dx = abs(a.x - b.x) * w
                val dy = abs(a.y - b.y) * h
                if (min(dx, dy) > .06 * max(dx, dy) || max(dx, dy) < 4) return@forEachIndexed
                for (unit in dim.units) {
                    if (integers != null && '.' !in dim.text && unit != integers) continue
                    votes += Vote(i, unit, s, dy > dx, hypot(dx, dy), value * unit.millimetres)
                }
            }
        }
        if (votes.isEmpty()) return null

        fun support(list: List<Vote>, at: Double, window: Double = WINDOW / 2) =
            list.filter { abs(it.log - at) <= window }.groupBy { it.dim }.map { (_, v) -> v.minBy { abs(it.log - at) } }
        fun best(list: List<Vote>): Pair<Double, List<Vote>>? = list
            .map { it.log }.distinct().map { it to support(list, it) }
            .maxWithOrNull(compareBy({ weight(it.second) }, { c -> -c.second.sumOf { abs(it.log - c.first) } }))

        val across = votes.filter { !it.vertical }
        val down = votes.filter { it.vertical }
        // Joint vote when the proportions are known, otherwise each direction finds its own factor.
        var logX: Double
        var logY: Double
        var separate = false
        val joint = best(votes) ?: return null
        logX = joint.first
        logY = joint.first
        var hits = joint.second
        if (aspect == null || hits.none { it.vertical } || hits.none { !it.vertical }) {
            val limit = if (aspect == null) ln(1.6) else ln(1.06)
            var top = weight(hits)
            for (x in across.map { it.log }.distinct()) {
                val sx = support(across, x)
                if (lengths(sx) < 2) continue
                val near = down.filter { abs(it.log - x) < limit }
                val y = best(near) ?: continue
                if (lengths(y.second) < 2) continue
                val total = weight(sx) + weight(y.second)
                if (total > top + 1e-9) {
                    top = total
                    logX = x
                    logY = y.first
                    hits = sx + y.second
                    separate = true
                }
            }
        }

        // Refit by total length: long dimensions fix the scale best.
        fun fit(list: List<Vote>) = ln(list.sumOf { it.real } / list.sumOf { it.length })
        repeat(4) {
            hits = support(across, logX, INLIER) + support(down, logY, INLIER)
            if (hits.size < 2) return null
            val x = hits.filter { !it.vertical }
            val y = hits.filter { it.vertical }
            val ownX = lengths(x) >= 2 && x.sumOf { it.length } >= .2 * w
            val ownY = lengths(y) >= 2 && y.sumOf { it.length } >= .2 * h
            if (separate || (ownX && ownY)) {
                if (x.isNotEmpty()) logX = fit(x)
                if (y.isNotEmpty()) logY = fit(y)
            } else {
                val all = fit(hits)
                logX = all
                logY = all
            }
        }
        val used = hits.sortedBy { it.dim }.map { v ->
            UsedDimension(
                reading.dimensions[v.dim], reading.dimensions[v.dim].segments[v.span], v.real,
                v.length * kotlin.math.exp(if (v.vertical) logY else logX),
            )
        }
        val spread = used.maxOf { abs(it.error) }
        var width = w * kotlin.math.exp(logX)
        var height = h * kotlin.math.exp(logY)

        // Whole numbers alone fit equally well in mm and in cm.
        val factors = hits.map { it.unit }
        val metres = factors.count { it == DrawingUnit.METRE }
        // One misread decimal point must not decide the unit.
        val metric = metres >= 2 && metres * 4 >= hits.size
        var unit = factors.groupingBy { it }.eachCount().maxBy { it.value }.key
        var scaledUsed = used
        var uncertain = false
        var ratio = matchingRatio(width, height, reading.ratios, sheet)
        if (!metric && integers == null) {
            // The vote order decides between the two at random, so start again from millimetres.
            val toMm = if (unit == DrawingUnit.CENTIMETRE) .1 else 1.0
            val asMm = matchingRatio(width * toMm, height * toMm, reading.ratios, sheet)
            val asCm = matchingRatio(width * toMm * 10, height * toMm * 10, reading.ratios, sheet)
            val largest = used.maxOf { requireNotNull(it.dimension.value) }
            val centimetres = when {
                asMm != null && asCm == null -> false
                asCm != null && asMm == null -> true
                else -> { uncertain = true; largest < 1000 }
            }
            val factor = toMm * if (centimetres) 10 else 1
            width *= factor
            height *= factor
            scaledUsed = used.map { it.copy(realMm = it.realMm * factor, measuredMm = it.measuredMm * factor) }
            unit = if (centimetres) DrawingUnit.CENTIMETRE else DrawingUnit.MILLIMETRE
            ratio = if (centimetres) asCm else asMm
        }

        // A second, unrelated factor with similar support means that the match may be a coincidence.
        val others = votes.filter { v -> abs(v.log - (if (v.vertical) logY else logX)) > .03 }
        val rival = others.map { it.log }.distinct().maxOfOrNull { at ->
            if (listOf(ln(10.0), -ln(10.0)).any { abs(at - logX - it) < .03 }) 0
            else support(others, at).size
        } ?: 0
        val distinct = scaledUsed.map { it.realMm }.distinct().size
        val both = hits.any { it.vertical } && hits.any { !it.vertical }
        val proven = lengths(hits.filter { it.vertical }) >= 2 && lengths(hits.filter { !it.vertical }) >= 2
        // With many numbers on a sheet some always agree by chance; a real scale explains most of them.
        val share = hits.size.toDouble() / votes.map { it.dim }.distinct().size
        val proportions = both || (aspect != null && sheet)
        val stretch = aspect?.let { abs(ln(width / height / it)) } ?: .0
        val rms = sqrt(scaledUsed.sumOf { it.error * it.error } / scaledUsed.size)
        val agreed = hits.size >= 4 && distinct >= 3 && (proven || (sheet && both)) && rms < .006 && spread < INLIER &&
            rival * 2 <= hits.size && stretch < .03 && !uncertain
        if (hits.size < when {
                ratio != null -> 3
                aspect == null -> 5
                // The sheet names a ratio, but these dimensions contradict it.
                sheet && reading.ratios.any { it >= 10 } -> 6
                else -> 4
            }
        ) return null
        if (share < (if (aspect == null) .6 else .4) || (hits.size < 6 && spread > .01)) return null
        if (rival >= hits.size || distinct < 3) return null
        if (!proportions && aspect == null) return null
        return PlanScale(width, height, scaledUsed, reading.dimensions.size - used.size, spread, if (agreed) ScaleTrust.AGREED else ScaleTrust.CHECK, uncertain, unit, ratio)
    }

    /**
     * Tries what is known about the frame, the surest first: a whole ISO sheet, the camera data, a photo
     * taken straight from above, and finally free proportions that the dimensions alone must prove.
     */
    fun best(
        corners: List<DocPoint>, sheet: Boolean, cameraAspect: Double?, reading: PlanReading,
        photoWidth: Int, photoHeight: Int, excluded: Set<Int> = emptySet(), integers: DrawingUnit? = null,
    ): PlanScale? {
        val map = PlaneMap.of(corners) ?: return null
        fun side(i: Int, j: Int) = DocPoint((corners[j].x - corners[i].x) * photoWidth, (corners[j].y - corners[i].y) * photoHeight)
        fun length(p: DocPoint) = hypot(p.x, p.y)
        val top = side(0, 1); val right = side(1, 2); val bottom = side(3, 2); val left = side(0, 3)
        val seen = (length(top) + length(bottom)) / (length(left) + length(right))
        val level = abs(length(top) / length(bottom) - 1) < .004 && abs(length(left) / length(right) - 1) < .004 &&
            abs(top.x * left.x + top.y * left.y) < .006 * length(top) * length(left)
        val tries = buildList {
            if (sheet) add((if ((cameraAspect ?: seen) > 1) sqrt(2.0) else sqrt(.5)) to true)
            if (cameraAspect != null) add(cameraAspect to false)
            if (level) add(seen to false)
            add(null to false)
        }
        var found: PlanScale? = null
        for ((aspect, whole) in tries) {
            val next = solve(map, aspect, whole, reading, photoWidth, photoHeight, excluded, integers) ?: continue
            val old = found
            if (old == null || (next.trust < old.trust && next.used.size >= old.used.size) || next.used.size >= old.used.size + 2) found = next
        }
        return found
    }

    /** The same size repeated on the plan repeats the same mistake, so it counts once. */
    private fun lengths(votes: List<Vote>) = votes.map { it.real }.distinct().size

    private fun weight(votes: List<Vote>) = votes.size + .5 * lengths(votes)

    /** Printed 1:n is confirmed when the sheet would be a standard one at that ratio. */
    private fun matchingRatio(width: Double, height: Double, ratios: List<Int>, sheet: Boolean): Int? {
        if (!sheet) return null
        val short = min(width, height)
        val long = max(width, height)
        return ratios.firstOrNull { n -> iso.any { (s, l) -> abs(short / n / s - 1) < .025 && abs(long / n / l - 1) < .025 } }
    }
}
