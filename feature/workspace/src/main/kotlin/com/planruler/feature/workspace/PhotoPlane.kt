package com.planruler.feature.workspace

import com.planruler.document.api.CaptureEvidence
import com.planruler.document.api.CaptureWarning
import com.planruler.model.DocPoint
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.sqrt

/** Unit rectangle -> oriented source image. Both frames use continuous edge coordinates in [0,1]. */
internal class PhotoPlane private constructor(
    val corners: List<DocPoint>,
    private val a: Double, private val b: Double, private val c: Double,
    private val d: Double, private val e: Double, private val f: Double,
    private val g: Double, private val h: Double,
) {
    fun sample(u: Double, v: Double): DocPoint {
        val z = 1 + g * u + h * v
        return DocPoint((a * u + b * v + c) / z, (d * u + e * v + f) / z)
    }

    /**
     * For a rectangle, the first two columns of K^-1 H are perpendicular 3D vectors
     * scaled by the physical side lengths and a common unknown distance factor.
     * Focus distance is not the measured distance to this plane.
     */
    fun aspectFromCamera(evidence: CaptureEvidence): Double? {
        val m = evidence.metadata
        val optics = evidence.opticalEstimate
        if (CaptureWarning.FOCAL_PLANE_AND_35MM_ESTIMATES_DISAGREE in evidence.warnings ||
            (m.digitalZoomRatio ?: 1.0) > 1.01 || m.pixelWidth <= 0 || m.pixelHeight <= 0
        ) return null
        val fx = optics.focalLengthPixels ?: optics.focalLengthPixelsFromFocalPlane ?: return null
        val fy = m.cameraIntrinsicFyPixels ?: fx
        if (!fx.isFinite() || !fy.isFinite() || fx <= 0 || fy <= 0) return null
        val rawX = (m.cameraPrincipalPointX ?: (m.pixelWidth * .5)) / m.pixelWidth
        val rawY = (m.cameraPrincipalPointY ?: (m.pixelHeight * .5)) / m.pixelHeight
        if (rawX !in 0.0..1.0 || rawY !in 0.0..1.0) return null
        // Carry the optical centre through all eight EXIF rotations/reflections.
        val swapped = m.orientation in 5..8
        val x = if (swapped) rawY else rawX
        val y = if (swapped) rawX else rawY
        val cx = if (m.orientation in listOf(2, 3, 6, 7)) 1 - x else x
        val cy = if (m.orientation in listOf(3, 4, 7, 8)) 1 - y else y
        val sx = if (swapped) m.pixelHeight / fy else m.pixelWidth / fx
        val sy = if (swapped) m.pixelWidth / fx else m.pixelHeight / fy
        val ux = (a - cx * g) * sx
        val uy = (d - cy * g) * sy
        val vx = (b - cx * h) * sx
        val vy = (e - cy * h) * sy
        val u = hypot(hypot(ux, uy), g)
        val v = hypot(hypot(vx, vy), h)
        val cos = (ux * vx + uy * vy + g * h) / (u * v)
        // Reject a discrepancy over ~3 degrees. Passing this gate does not certify the scale.
        if (!cos.isFinite() || abs(cos) > .05) return null
        return (u / v).takeIf { it in .05..20.0 }
    }

    fun output(widthMm: Double, heightMm: Double, ratio: Double, sourceW: Int, sourceH: Int): PlaneRaster? {
        if (widthMm !in .01..1e7 || heightMm !in .01..1e7 || ratio !in 1.0..1e6 ||
            sourceW <= 0 || sourceH <= 0
        ) return null
        fun edge(i: Int, j: Int): Double = hypot(
            (corners[i].x - corners[j].x) * sourceW, (corners[i].y - corners[j].y) * sourceH,
        )
        val across = maxOf(edge(0, 1), edge(2, 3))
        val down = maxOf(edge(0, 3), edge(1, 2))
        // A single sampling density for both axes. Bound transient memory on phones.
        val ppm = minOf(
            maxOf(across / widthMm, down / heightMm),
            4096.0 / maxOf(widthMm, heightMm), sqrt(6_000_000.0 / (widthMm * heightMm)),
        )
        val width = widthMm * ppm
        val height = heightMm * ppm
        if (minOf(width, height) < 32.0) return null
        return PlaneRaster(width, height, ratio / (1000 * ppm))
    }

    companion object {
        fun from(points: List<DocPoint>): PhotoPlane? {
            if (points.size != 4 || points.any { it.x !in 0.0..1.0 || it.y !in 0.0..1.0 }) return null
            var areaTwice = 0.0
            for (i in points.indices) {
                val p = points[i]
                val q = points[(i + 1) % 4]
                val r = points[(i + 2) % 4]
                val turn = (q.x - p.x) * (r.y - q.y) - (q.y - p.y) * (r.x - q.x)
                if (turn < .002 || p.distanceTo(q) < .025) return null
                areaTwice += p.x * q.y - p.y * q.x
            }
            if (areaTwice < .02) return null
            val (p, q, r, s) = points
            val dx1 = q.x - r.x
            val dx2 = s.x - r.x
            val dx3 = p.x - q.x + r.x - s.x
            val dy1 = q.y - r.y
            val dy2 = s.y - r.y
            val dy3 = p.y - q.y + r.y - s.y
            val det = dx1 * dy2 - dx2 * dy1
            val g = (dx3 * dy2 - dx2 * dy3) / det
            val h = (dx1 * dy3 - dx3 * dy1) / det
            val depths = listOf(1.0, 1 + g, 1 + h, 1 + g + h)
            if (depths.min() < .08 * depths.max()) return null
            return PhotoPlane(
                points.toList(), q.x * (1 + g) - p.x, s.x * (1 + h) - p.x, p.x,
                q.y * (1 + g) - p.y, s.y * (1 + h) - p.y, p.y, g, h,
            )
        }
    }
}

internal data class PlaneRaster(val exactWidth: Double, val exactHeight: Double, val metersPerPixel: Double) {
    // Round only the storage extent. Keep the fractional target edges in the projective map.
    val width = ceil(exactWidth - 1e-9).toInt()
    val height = ceil(exactHeight - 1e-9).toInt()
}
