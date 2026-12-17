package com.planruler.feature.workspace

import com.planruler.document.api.*
import com.planruler.model.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class PhotoPlaneTest {
    private val unit = listOf(DocPoint(0.0, 0.0), DocPoint(1.0, 0.0), DocPoint(1.0, 1.0), DocPoint(0.0, 1.0))
    private val camera = PhotoMetadataInput(4000, 3000, 1, cameraIntrinsicFxPixels = 3200.0, cameraIntrinsicFyPixels = 3100.0,
        cameraPrincipalPointX = 1960.0, cameraPrincipalPointY = 1580.0)
    private fun capture(m: PhotoMetadataInput = camera) =
        PhotoMetadataAnalyzer.analyze(m, CaptureContainerInput(), "test", 123L)

    // Physical board 800 x 400 at 1.2 m. Independent pinhole projection, rotations about two axes.
    private fun project(p: DocPoint, a: Double, b: Double): DocPoint {
        val x = (p.x - .5) * 800
        val y = (p.y - .5) * 400
        val z = 1200 - sin(a) * x + cos(a) * sin(b) * y
        return DocPoint(
            (1960 + 3200 * (cos(a) * x + sin(a) * sin(b) * y) / z) / 4000,
            (1580 + 3100 * cos(b) * y / z) / 3000,
        )
    }

    @Test fun projectiveLatticeAndCalibratedAspectAtDifferentTilts() {
        for (i in -8..8) for (j in -5..5) {
            val a = i * .1
            val b = j * .1
            val plane = PhotoPlane.from(unit.map { project(it, a, b) })!!
            assertEquals(2.0, plane.aspectFromCamera(capture())!!, 1e-10)
            for (x in 0..10) for (y in 0..10) {
                val p = DocPoint(x / 10.0, y / 10.0)
                assertEquals(0.0, plane.sample(p.x, p.y).distanceTo(project(p, a, b)), 1e-10)
            }
        }
    }

    @Test fun allExifRotationsAndMirrorsPreserveMetricProportions() {
        for (orientation in 1..8) {
            val raw = unit.map { project(it, .6, .25) }
            val turned = raw.map { (x, y) -> when (orientation) {
                2 -> DocPoint(1 - x, y)
                3 -> DocPoint(1 - x, 1 - y)
                4 -> DocPoint(x, 1 - y)
                5 -> DocPoint(y, x)
                6 -> DocPoint(1 - y, x)
                7 -> DocPoint(1 - y, 1 - x)
                8 -> DocPoint(y, 1 - x)
                else -> DocPoint(x, y)
            } }
            val order = listOf("0123", "1032", "2301", "3210", "0321", "3012", "2103", "1230")[orientation - 1]
            val plane = PhotoPlane.from(order.map { turned[it.digitToInt()] })!!
            assertEquals(if (orientation < 5) 2.0 else .5, plane.aspectFromCamera(capture(camera.copy(orientation = orientation)))!!, 1e-10)
        }
    }

    @Test fun noGuessForMissingMetadataConflictsZoomOrNonRectangle() {
        val plane = PhotoPlane.from(unit)!!
        val bare = PhotoMetadataInput(4000, 3000, 1, subjectDistanceMeters = 1.2)
        assertNull(plane.aspectFromCamera(capture(bare)))
        assertNull(plane.aspectFromCamera(capture(camera.copy(digitalZoomRatio = 2.0))))
        assertNull(plane.aspectFromCamera(capture().copy(warnings = setOf(CaptureWarning.FOCAL_PLANE_AND_35MM_ESTIMATES_DISAGREE))))
        assertNull(PhotoPlane.from(unit.map { DocPoint(it.x * .6 + .35 * it.y, it.y) })!!.aspectFromCamera(capture()))
        val focal35 = bare.copy(focalLength35Mm = 28.0)
        assertEquals(4.0/3, plane.aspectFromCamera(capture(focal35))!!, 1e-10)
        assertEquals(plane.aspectFromCamera(capture(focal35)), plane.aspectFromCamera(capture(focal35.copy(subjectDistanceMeters = 99.0))))
    }

    @Test fun rejectInvalidQuadrilateralsAndInvalidScale() {
        assertNull(PhotoPlane.from(unit.reversed()))
        assertNull(PhotoPlane.from(unit.take(3)))
        assertNull(PhotoPlane.from(listOf(unit[0], unit[2], unit[1], unit[3])))
        assertNull(PhotoPlane.from(unit.map { DocPoint(it.x * .001, it.y) }))
        assertNull(PhotoPlane.from(unit.dropLast(1) + DocPoint(Double.NaN, 1.0)))
        assertNull(PhotoPlane.from(unit.dropLast(1) + DocPoint(-.01, .8)))
        val plane = PhotoPlane.from(unit)!!
        assertNull(plane.output(0.0, 80.0, 50.0, 900, 670))
        assertNull(plane.output(100.0, 80.0, Double.NaN, 900, 670))
        assertNull(plane.output(100.0, 80.0, 0.0, 900, 670))
    }

    @Test fun bothAxesHaveIdenticalMetricScaleRegardlessOfRoundingAndRasterLimit() {
        for (size in listOf(991, 2048, 8064, 16000)) {
            val r = PhotoPlane.from(unit)!!.output(297.0, 210.0, 50.0, size, size)!!
            assertTrue(r.width <= 4096 && r.height <= 4096 && r.width * r.height < 6_010_000)
            assertEquals(14.85, r.exactWidth * r.metersPerPixel, 1e-10)
            assertEquals(10.50, r.exactHeight * r.metersPerPixel, 1e-10)
        }
    }

    @Test fun sheetDetectorFollowsStraightEdgesAndRejectsBlankLowContrastAndClippedFrames() {
        fun page(inside: Int, start: Int = 70): RenderedPage {
            val pixels = IntArray(800 * 600) { i ->
                val x = i % 800
                val y = i / 800
                val level = when {
                    x !in start until 730 || y !in 100 until 500 -> 58
                    y in 185..190 && x in 100..600 -> 20
                    else -> inside
                } + i % 9
                0xff000000.toInt() or (level * 0x10101)
            }
            return RenderedPage(DocumentId("x"), 0, 800, 600,
                PageMetadata(0, 800.0, 600.0, PageMetadata.CoordinateUnit.IMAGE_PIXEL), pixels)
        }
        val corners = PhotoSheetEdges.detect(page(244))!!
        for ((index, p) in corners.withIndex()) {
            assertEquals(if (index == 0 || index == 3) 70.0 else 730.0, p.x * 800, .5)
            assertEquals(if (index < 2) 100.0 else 500.0, p.y * 600, .5)
        }
        assertNull(PhotoSheetEdges.detect(page(58)))
        assertNull(PhotoSheetEdges.detect(page(75)))
        assertNull(PhotoSheetEdges.detect(page(244, start = 0)))
    }

    @Test fun independentVerificationRequiredForRectifiedPhoto() {
        val audit = CalibrationAudit(1L, "test", 0, photoPlane = PhotoPlaneReference(ProjectId("a"), unit, 100.0, 100.0, true))
        val c = Calibration.reference(100.0, 1.0, LengthUnit.METER, audit)
        assertEquals(ScaleConfidence.NEEDS_CHECK, scaleConfidence(c, false))
        val v = CalibrationVerification(1L, 0, 100.0, 1.0, 1.0, LengthUnit.METER)
        assertEquals(ScaleConfidence.CONFIRMED, scaleConfidence(c.copy(audit = audit.copy(verification = v)), false))
        assertEquals(ScaleConfidence.NEEDS_CHECK, scaleConfidence(c.copy(audit = audit.copy(verification = v.copy(measuredLength = .97))), false))
    }
}
