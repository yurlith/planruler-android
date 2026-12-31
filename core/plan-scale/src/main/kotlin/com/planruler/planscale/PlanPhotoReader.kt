package com.planruler.planscale

import com.planruler.model.DocPoint
import java.util.stream.Collectors
import java.util.stream.IntStream
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Reads dimensions and printed ratios inside a frame of a photo. CPU work: call it off the main thread. */
object PlanPhotoReader {
    private const val MAX_EDGE = 4096.0
    private const val MIN_CONFIDENCE = .55
    private val number = Regex("""\d{1,3}\.\d{1,3}|\d{2,5}""")
    private val printed = Regex("""(?:^|#)1[:/](\d{1,4})$""")
    private val usualRatios = setOf(1, 2, 5, 10, 15, 20, 25, 30, 33, 40, 50, 75, 100, 125, 150, 200, 250, 300, 400, 500, 1000)

    /**
     * @param around also read what lies outside the frame. A frame found from the walls is the largest
     * rectangle inside the photo and may cut off the dimension chains next to it.
     * @return the reading and the number of clockwise quarter turns that put the drawing upright. */
    fun read(photo: GrayImage, corners: List<DocPoint>, around: Boolean = false, cancelled: () -> Boolean = { false }): Pair<PlanReading, Int>? {
        val map = PlaneMap.of(corners) ?: return null
        fun edge(i: Int, j: Int) = hypot((corners[i].x - corners[j].x) * photo.width, (corners[i].y - corners[j].y) * photo.height)
        val sides = if (around) wider(map) else doubleArrayOf(.0, .0, 1.0, 1.0)
        val spanU = sides[2] - sides[0]
        val spanV = sides[3] - sides[1]
        val across = max(edge(0, 1), edge(2, 3)) * spanU
        val down = max(edge(0, 3), edge(1, 2)) * spanV
        val k = min(1.0, MAX_EDGE / max(across, down))
        var image = photo.straightened(max(32, (across * k).roundToInt()), max(32, (down * k).roundToInt())) { u, v ->
            map.toPhoto(sides[0] + u * spanU, sides[1] + v * spanV)
        }
        val counts = IntArray(4)
        val dimensions = mutableListOf<PlanDimension>()
        val ratios = mutableListOf<Int>()
        for (turn in 0..3) {
            // A drawing is read from below and from the right; the other two turns serve a photo taken sideways.
            if (turn == 2 && counts[0] + counts[1] >= 6) break
            if (cancelled()) return null
            val (found, scales) = pass(image) { x, y ->
                var u = x / image.width
                var v = y / image.height
                repeat(turn) { val before = u; u = v; v = 1 - before }
                map.toPhoto(sides[0] + u * spanU, sides[1] + v * spanV)
            }
            counts[turn] = found.size
            dimensions += found
            ratios += scales
            if (turn < 3) image = image.turned()
        }
        // Numbers of an upright drawing appear at turn t, those along vertical lines at t + 1.
        val best = (0..3).maxBy { t -> 4 * (counts[t] + counts[(t + 1) % 4]) - if (t == 0) 0 else 1 }
        return PlanReading(dimensions, ratios.distinct()) to best
    }

    /** Moves every side of the unit square outwards while a good part of it still shows the photo. */
    private fun wider(map: PlaneMap): DoubleArray {
        val sides = doubleArrayOf(.0, .0, 1.0, 1.0)
        fun seen(i: Int): Boolean = (0..12).count { n ->
            val t = n / 12.0
            val p = if (i % 2 == 0) map.toPhoto(sides[i], t) else map.toPhoto(t, sides[i])
            val back = map.toPlane(p)
            p.x in .0..1.0 && p.y in .0..1.0 && back.x.isFinite() && back.y.isFinite()
        } >= 2
        for (i in 0..3) for (step in 0 until 25) {
            val before = sides[i]
            sides[i] += if (i < 2) -.02 else .02
            if (!seen(i)) { sides[i] = before; break }
        }
        return sides
    }

    private fun pass(image: GrayImage, place: (Double, Double) -> DocPoint): Pair<List<PlanDimension>, List<Int>> {
        val layers = InkMap.of(image)
        val hair = layers.hairlines
        val limit = max(24, min(image.width, image.height) / 18)
        val lines = layers.glyphs.flatMap { TextLines.find(it.withoutRules().blobs(limit * 4), limit) }
            .distinctBy { listOf(it.left, it.top, it.right, it.bottom) }
        val reader = DigitReader.shared
        val texts = IntStream.range(0, lines.size).parallel().mapToObj { i ->
            val l = lines[i]
            reader.read(image, l.left.toDouble(), l.top.toDouble(), l.right + 1.0, l.bottom + 1.0)
        }.collect(Collectors.toList())
        val ratios = mutableListOf<Int>()
        val kept = mutableListOf<Pair<TextLine, ReadText>>()
        for (i in lines.indices.sortedByDescending { texts[it]?.confidence ?: .0 }) {
            val line = lines[i]
            val read = texts[i] ?: break
            if (read.confidence < MIN_CONFIDENCE) break
            printed.find(read.text)?.let { m ->
                m.groupValues[1].toInt().takeIf(usualRatios::contains)?.let(ratios::add)
            }
            // Both layers usually show the same number, the surer reading wins.
            if (kept.any { (other, _) -> other.overlaps(line) }) continue
            if (number.matches(read.text) && read.text.toDouble() > 0) kept += line to read
        }
        // Digits near a dimension line must not look like its end marks.
        for ((line, _) in kept) hair.erase(line)
        val finder = DimensionFinder(hair)
        val dimensions = kept.mapNotNull { (line, read) ->
            val spans = finder.spans(line).ifEmpty { return@mapNotNull null }
            PlanDimension(read.text, read.confidence, spans.map { PhotoSegment(place(it.x0, it.y0), place(it.x1, it.y1)) })
        }
        return dimensions to ratios
    }
}
