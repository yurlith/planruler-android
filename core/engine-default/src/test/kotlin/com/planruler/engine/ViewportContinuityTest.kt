package com.planruler.engine

import com.planruler.model.*
import org.junit.Assert.*
import org.junit.Test

class ViewportContinuityTest {
    @Test fun hugePlanFitAndRepeatedPinchPanKeepTheSameAnchor() {
        val width = 1080.0
        val height = 1600.0
        var state = ViewportState(0.00001, 45_000_000.0, 32_000_000.0)
        val start = ViewportTransform(width, height, state)
        val corner = DocPoint(0.0, 0.0)
        val rendered = start.documentToScreen(corner)
        assertEquals(90.0, rendered.x, 1e-8)
        assertEquals(corner.x, start.screenToDocument(rendered).x, 1e-6)
        repeat(2000) { frame ->
            val previousCentroid = ScreenPoint(450.0 + frame % 100, 620.0)
            val currentCentroid = ScreenPoint(previousCentroid.x + 2.5, previousCentroid.y - 1.5)
            val transform = ViewportTransform(width, height, state)
            val anchor = transform.screenToDocument(previousCentroid)
            val zoomed = transform.zoomAt(if (frame % 2 == 0) 1.02 else 1.0 / 1.02, previousCentroid)
            state = ViewportTransform(width, height, zoomed).panBy(2.5, -1.5)
            val actual = ViewportTransform(width, height, state).documentToScreen(anchor)
            assertEquals(currentCentroid.x, actual.x, 1e-7)
            assertEquals(currentCentroid.y, actual.y, 1e-7)
        }
    }

    @Test fun photoReferenceScaleIsIndependentOfDisplayZoomAndImageResolution() {
        val scale = Calibration.reference(2400.0, 6.0, LengthUnit.METER)
        val downsampled = Calibration.reference(600.0, 6.0, LengthUnit.METER)
        assertEquals(2.0, 800.0 * scale.metersPerDocumentUnit, 1e-12)
        assertEquals(2.0, 200.0 * downsampled.metersPerDocumentUnit, 1e-12)
        val start = DocPoint(1200.0, 1800.0)
        val end = DocPoint(2000.0, 1800.0)
        for (zoom in listOf(0.00001, 0.01, 0.1, 1.0, 32.0)) {
            val transform = ViewportTransform(1080.0, 1600.0, ViewportState(zoom, 1600.0, 1500.0))
            val p = transform.screenToDocument(transform.documentToScreen(start))
            val q = transform.screenToDocument(transform.documentToScreen(end))
            assertEquals(2.0, p.distanceTo(q) * scale.metersPerDocumentUnit, 1e-7)
        }
    }
}

