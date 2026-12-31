package com.planruler.feature.pipecalculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ElbowRealDimensions3DTest {
    @Test
    fun `45 degree elbow reports full fitting dimensions`() {
        val dimensions = elbowRealDimensions(angleDeg = 45.0, centerlineRadiusMm = 76.0, outsideDiameterMm = 60.3)

        assertEquals(76.0 * kotlin.math.tan(Math.toRadians(22.5)), dimensions.centerToEndMm!!, 1e-9)
        assertEquals(76.0 * kotlin.math.sin(Math.toRadians(45.0)), dimensions.endAdvanceMm, 1e-9)
        assertEquals(76.0 * (1.0 - kotlin.math.cos(Math.toRadians(45.0))), dimensions.endOffsetMm, 1e-9)
        assertEquals(76.0 * Math.toRadians(45.0), dimensions.centerlineArcMm, 1e-9)
        assertEquals(152.0 * kotlin.math.sin(Math.toRadians(22.5)), dimensions.centerlineChordMm, 1e-9)
        assertEquals((76.0 + 30.15) * kotlin.math.sin(Math.toRadians(45.0)), dimensions.outsideEnvelopeXmm, 1e-9)
        assertEquals(60.3, dimensions.outsideEnvelopeZmm, 1e-9)
    }

    @Test
    fun `90 degree center to end equals radius and inverse input is exact`() {
        val dimensions = elbowRealDimensions(angleDeg = 90.0, centerlineRadiusMm = 80.0, outsideDiameterMm = 48.3)

        assertEquals(80.0, dimensions.centerToEndMm!!, 1e-9)
        assertEquals(80.0, dimensions.endAdvanceMm, 1e-9)
        assertEquals(80.0, dimensions.endOffsetMm, 1e-9)
        assertEquals(80.0, elbowRadiusFromCenterToEnd(90.0, 80.0)!!, 1e-9)
    }

    @Test
    fun `negative and nonstandard angles retain positive shop dimensions`() {
        val positive = elbowRealDimensions(37.25, 111.7, 88.9)
        val negative = elbowRealDimensions(-37.25, 111.7, 88.9)

        assertEquals(positive, negative)
        assertEquals(111.7, elbowRadiusFromCenterToEnd(-37.25, positive.centerToEndMm!!)!!, 1e-9)
    }

    @Test
    fun `180 degree return bend has finite envelope and no tangent takeout`() {
        val dimensions = elbowRealDimensions(180.0, 100.0, 50.0)

        assertNull(dimensions.centerToEndMm)
        assertEquals(0.0, dimensions.endAdvanceMm, 1e-9)
        assertEquals(200.0, dimensions.endOffsetMm, 1e-9)
        assertEquals(250.0, dimensions.outsideEnvelopeYmm, 1e-9)
        assertNull(elbowRadiusFromCenterToEnd(180.0, 100.0))
    }
}
