package com.planruler.planscale

import com.planruler.model.DocPoint
import kotlin.math.max
import kotlin.math.min

/** One byte of luminance per pixel. Large photos are analysed in this form to keep memory low. */
class GrayImage(val width: Int, val height: Int, val pixels: ByteArray = ByteArray(width * height)) {
    init { require(width > 0 && height > 0 && pixels.size == width * height) }

    fun at(x: Int, y: Int): Int = pixels[y * width + x].toInt() and 255

    /** Bilinear sample; pixel centres are at half coordinates. Points outside repeat the border. */
    fun sample(x: Double, y: Double): Double {
        val sx = (x - .5).coerceIn(.0, width - 1.0)
        val sy = (y - .5).coerceIn(.0, height - 1.0)
        val x0 = min(sx.toInt(), max(0, width - 2))
        val y0 = min(sy.toInt(), max(0, height - 2))
        val x1 = min(x0 + 1, width - 1)
        val y1 = min(y0 + 1, height - 1)
        val fx = sx - x0
        val fy = sy - y0
        return (at(x0, y0) * (1 - fx) + at(x1, y0) * fx) * (1 - fy) + (at(x0, y1) * (1 - fx) + at(x1, y1) * fx) * fy
    }

    /** Clockwise quarter turn. */
    fun turned(): GrayImage {
        val out = GrayImage(height, width)
        for (y in 0 until height) for (x in 0 until width) out.pixels[x * height + (height - 1 - y)] = pixels[y * width + x]
        return out
    }

    /** Box reduction by a whole factor. */
    fun reduced(factor: Int): GrayImage {
        if (factor <= 1) return this
        val w = width / factor
        val h = height / factor
        val out = GrayImage(w, h)
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0
            for (j in 0 until factor) for (i in 0 until factor) sum += at(x * factor + i, y * factor + j)
            out.pixels[y * w + x] = (sum / (factor * factor)).toByte()
        }
        return out
    }

    companion object {
        fun fromArgb(width: Int, height: Int, argb: IntArray): GrayImage {
            val out = GrayImage(width, height)
            for (i in out.pixels.indices) {
                val c = argb[i]
                out.pixels[i] = (((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8).toByte()
            }
            return out
        }
    }
}

/** Projective map of the unit square onto four clockwise photo corners given as fractions of the photo. */
class PlaneMap private constructor(private val m: DoubleArray) {
    private val inverse = invert(m)

    fun toPhoto(u: Double, v: Double): DocPoint = apply(m, u, v)
    fun toPlane(p: DocPoint): DocPoint = apply(inverse, p.x, p.y)

    companion object {
        private fun apply(m: DoubleArray, x: Double, y: Double): DocPoint {
            val z = m[6] * x + m[7] * y + m[8]
            return DocPoint((m[0] * x + m[1] * y + m[2]) / z, (m[3] * x + m[4] * y + m[5]) / z)
        }

        private fun invert(m: DoubleArray): DoubleArray {
            val (a, b, c) = m
            val d = m[3]; val e = m[4]; val f = m[5]; val g = m[6]; val h = m[7]; val i = m[8]
            return doubleArrayOf(
                e * i - f * h, c * h - b * i, b * f - c * e,
                f * g - d * i, a * i - c * g, c * d - a * f,
                d * h - e * g, b * g - a * h, a * e - b * d,
            )
        }

        fun of(corners: List<DocPoint>): PlaneMap? {
            if (corners.size != 4) return null
            val (p, q, r, s) = corners
            val dx1 = q.x - r.x; val dx2 = s.x - r.x; val dx3 = p.x - q.x + r.x - s.x
            val dy1 = q.y - r.y; val dy2 = s.y - r.y; val dy3 = p.y - q.y + r.y - s.y
            val det = dx1 * dy2 - dx2 * dy1
            if (!(kotlin.math.abs(det) > 1e-9)) return null
            val g = (dx3 * dy2 - dx2 * dy3) / det
            val h = (dx1 * dy3 - dx3 * dy1) / det
            if (min(min(1 + g, 1 + h), 1 + g + h) <= .02) return null
            return PlaneMap(
                doubleArrayOf(
                    q.x * (1 + g) - p.x, s.x * (1 + h) - p.x, p.x,
                    q.y * (1 + g) - p.y, s.y * (1 + h) - p.y, p.y, g, h, 1.0,
                ),
            )
        }
    }
}

/** Points outside the photo repeat its border. */
internal fun GrayImage.straightened(w: Int, h: Int, place: (Double, Double) -> DocPoint): GrayImage {
    val out = GrayImage(w, h)
    for (y in 0 until h) for (x in 0 until w) {
        val p = place((x + .5) / w, (y + .5) / h)
        out.pixels[y * w + x] = (sample(p.x * width, p.y * height) + .5).toInt().toByte()
    }
    return out
}
