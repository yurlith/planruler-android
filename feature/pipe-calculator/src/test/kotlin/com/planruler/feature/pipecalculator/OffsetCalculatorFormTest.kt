package com.planruler.feature.pipecalculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.planruler.model.SwissPipeLibrary

class OffsetCalculatorFormTest {
    @Test fun catalogueChangeRecomputesZAndNeverTreatsOutsideAsDn() {
        val family = SwissPipeLibrary.catalog.filter { it.familyId == "flowfit" }
        val d32 = family.single { it.size.outsideMm == 32.0 }
        val form = OffsetForm(fittings = OffsetFittings.CATALOGUE, pipeKey = d32.key, gap = "0")
        assertEquals(661.10678, ready(form).result.cutLengthMm, .001)
        val switched = form.copy(pipeKey = family.single { it.size.outsideMm == 40.0 }.key, angle = "90")
        assertEquals(422.0, ready(switched).result.cutLengthMm, .001)
        val request = requireNotNull(switched.drawingRequest())
        assertEquals(switched.pipeKey, request.pipeKey)
        assertNull(request.weldedDn)
        assertTrue(request.useCatalogueZ)
        assertEquals(39.0, request.takeoutMm!!, 0.0)
        assertNull(form.copy(angle = "44.99").drawingRequest())
        assertNull(form.copy(fittings = OffsetFittings.WELDED_3D).drawingRequest())
        assertNull(form.copy(pipeKey = null).drawingRequest())
    }

    /** Optipress d22 at 90°, Z 26: the piece is H − 52 and the press tool needs 46 mm between joints. */
    @Test fun pressPieceShorterThanTheToolAllowsIsNotOfferedAsACut() {
        val pipe = SwissPipeLibrary.sizes("optipress", "Aquaplus 1.4401/1.4404").single { it.size.outsideMm == 22.0 }
        val form = OffsetForm(offset = "98", angle = "90", fittings = OffsetFittings.CATALOGUE, pipeKey = pipe.key, gap = "0")
        val limit = ready(form)
        assertEquals(46.0, limit.result.cutLengthMm, 1e-9)
        assertEquals(46.0, limit.minimumCutMm!!, 0.0)
        assertTrue(limit.hasUsableCut)
        assertEquals(98.0, form.drawingRequest()!!.heightMm, 0.0)
        val short = form.copy(offset = "80")
        assertEquals(28.0, ready(short).result.cutLengthMm, 1e-9)
        assertTrue(ready(short).belowMinimum)
        assertFalse(ready(short).hasUsableCut)
        assertNull(short.drawingRequest())
        val manual = short.copy(fittings = OffsetFittings.CUSTOM, takeout = "26", takeoutAngleDeg = 90.0)
        assertFalse(ready(manual).hasUsableCut)
        assertNull(ready(OffsetForm()).minimumCutMm)
    }

    private fun ready(form: OffsetForm): OffsetOutcome.Ready {
        val outcome = form.calculate()
        assertTrue("expected a result, got $outcome", outcome is OffsetOutcome.Ready)
        return outcome as OffsetOutcome.Ready
    }

    @Test
    fun `default form gives the DN50 45 degree cut at once`() {
        val outcome = ready(OffsetForm())
        assertEquals(640.146, outcome.result.cutLengthMm, 0.001)
        assertEquals(76.0, outcome.radiusMm!!, 0.0)
        assertNull(outcome.nearestStockAngle)
    }

    @Test
    fun `decimal comma and spaces are accepted`() {
        val outcome = ready(OffsetForm(offset = "1 000,5", angle = "22,5", fittings = OffsetFittings.CUSTOM,
            takeout = "12,5", gap = "0", takeoutAngleDeg = 22.5))
        assertEquals(1000.5, outcome.result.offsetMm, 1e-9)
        assertEquals(22.5, outcome.result.angleDeg, 1e-9)
        assertEquals(12.5, outcome.result.takeoutMm, 1e-9)
        assertNull(outcome.radiusMm)
    }

    @Test
    fun `manual Z follows the actual elbow angle including angle from run`() {
        val manual = OffsetForm(fittings = OffsetFittings.CUSTOM, takeout = "40", takeoutAngleDeg = 45.0, gap = "0")
        val missing = OffsetOutcome.Invalid(OffsetField.TAKEOUT)
        assertEquals(627.107, ready(manual).result.cutLengthMm, 0.001)
        assertEquals(40.0, ready(manual.copy(offset = "700")).result.takeoutMm, 0.0)
        assertEquals(missing, manual.copy(angle = "90").calculate())
        val byRun = manual.copy(mode = OffsetMode.BY_ADVANCE, advance = "500")
        assertEquals(40.0, ready(byRun).result.takeoutMm, 0.0)
        assertEquals(missing, byRun.copy(advance = "800").calculate())
        assertEquals(missing, byRun.copy(offset = "501").calculate())
        assertEquals(missing, byRun.copy(advance = "500.01").calculate())
        assertEquals(420.0, ready(byRun.copy(advance = "0", takeoutAngleDeg = 90.0)).result.cutLengthMm, 0.001)
    }

    @Test
    fun `zero manual takeout is invalid but centreline and zero gap stay available`() {
        val manual = OffsetForm(fittings = OffsetFittings.CUSTOM, takeout = "0", takeoutAngleDeg = 45.0, gap = "0")
        assertEquals(OffsetOutcome.Invalid(OffsetField.TAKEOUT), manual.calculate())
        assertEquals(OffsetOutcome.Invalid(OffsetField.TAKEOUT), manual.copy(takeout = "25", takeoutAngleDeg = null).calculate())
        val geometry = ready(manual.copy(fittings = null, gap = "bad"))
        assertNull(geometry.radiusMm)
        assertEquals(707.107, geometry.result.travelMm, 0.001)
        assertEquals(0.0, geometry.result.jointGapMm, 0.0)
        assertFalse(ready(OffsetForm(offset = "156", angle = "90")).result.hasDisplayableCut)
        assertTrue(ready(OffsetForm(offset = "156.1", angle = "90")).result.hasDisplayableCut)
    }

    @Test
    fun `drawing keeps original height and roll and never assumes fittings`() {
        val rolling = OffsetForm(mode = OffsetMode.ROLLING, offset = "300,125", second = "400.075",
            angle = "22,5", fittings = null, gap = "12")
        val request = requireNotNull(rolling.drawingRequest())
        assertEquals(300.125, request.heightMm, 0.0)
        assertEquals(400.075, request.rollMm, 0.0)
        assertEquals(22.5, request.angleDeg, 0.0)
        assertNull(request.weldedDn)
        assertNull(request.radiusMm)
        assertNull(request.takeoutMm)
        assertEquals(0.0, request.gapMm, 0.0)
        val sideways = requireNotNull(rolling.copy(offset = "0").drawingRequest())
        assertEquals(0.0, sideways.heightMm, 0.0)
        assertEquals(400.075, sideways.rollMm, 0.0)
    }

    @Test
    fun `drawing keeps exact angle by run and only the chosen elbow data`() {
        val byRun = OffsetForm(mode = OffsetMode.BY_ADVANCE, offset = "500", advance = "800", angle = "90")
        val welded = requireNotNull(byRun.drawingRequest())
        assertEquals(Math.toDegrees(kotlin.math.atan2(500.0, 800.0)), welded.angleDeg, 1e-10)
        assertEquals(0.0, welded.rollMm, 0.0)
        assertEquals(50, welded.weldedDn!!)
        assertEquals(76.0, welded.radiusMm!!, 0.0)
        assertNull(welded.takeoutMm)
        assertEquals(2.0, welded.gapMm, 0.0)
        val manual = byRun.copy(fittings = OffsetFittings.CUSTOM, takeout = "33,75",
            takeoutAngleDeg = welded.angleDeg, gap = "0.85")
        val measured = requireNotNull(manual.drawingRequest())
        assertNull(measured.weldedDn)
        assertNull(measured.radiusMm)
        assertEquals(33.75, measured.takeoutMm!!, 0.0)
        assertEquals(0.85, measured.gapMm, 0.0)
        assertNull(manual.copy(advance = "500").drawingRequest())
        assertNull(manual.copy(gap = "").drawingRequest())
    }

    @Test
    fun `drawing excludes out of range geometry and impossible cuts`() {
        val roll = OffsetForm(mode = OffsetMode.ROLLING, offset = "0.6", second = "0.8", fittings = null)
        assertEquals(0.6, requireNotNull(roll.drawingRequest()).heightMm, 0.0)
        assertNull(roll.copy(second = "0.7").drawingRequest())
        assertNull(roll.copy(offset = "500000.1").drawingRequest())
        assertNull(roll.copy(second = "500001").drawingRequest())
        assertNull(roll.copy(angle = "91").drawingRequest())
        assertNull(roll.copy(offset = "").drawingRequest())
        assertNull(OffsetForm(offset = "156.5", angle = "90").drawingRequest())
        assertNull(OffsetForm(offset = "10", angle = "90").drawingRequest())
        assertNull(OffsetForm(offset = "500000", angle = "1", gap = "500000").drawingRequest())
    }

    @Test
    fun `rolling offset adds both planes`() {
        val outcome = ready(OffsetForm(mode = OffsetMode.ROLLING, offset = "300", second = "400"))
        assertEquals(500.0, outcome.result.offsetMm, 1e-9)
        assertEquals(53.130, outcome.result.rollDeg, 0.001)
    }

    @Test
    fun `plain mode ignores the sideways field`() {
        val outcome = ready(OffsetForm(mode = OffsetMode.PLAIN, offset = "300", second = "400"))
        assertEquals(300.0, outcome.result.offsetMm, 1e-9)
    }

    @Test
    fun `angle from the run suggests the closest stock elbow`() {
        val exact = ready(OffsetForm(mode = OffsetMode.BY_ADVANCE, offset = "500", advance = "500"))
        assertEquals(45.0, exact.result.angleDeg, 1e-9)
        assertEquals(45.0, exact.nearestStockAngle!!, 0.0)
        val flat = ready(OffsetForm(mode = OffsetMode.BY_ADVANCE, offset = "500", advance = "1000"))
        assertEquals(26.565, flat.result.angleDeg, 0.001)
        assertEquals(30.0, flat.nearestStockAngle!!, 0.0)
        assertEquals(1000.0, flat.result.advanceMm, 1e-6)
        val straightUp = ready(OffsetForm(mode = OffsetMode.BY_ADVANCE, offset = "500", advance = "0"))
        assertEquals(90.0, straightUp.result.angleDeg, 1e-9)
    }

    @Test
    fun `half typed or impossible input points at the field`() {
        assertEquals(OffsetOutcome.Invalid(OffsetField.OFFSET), OffsetForm(offset = "").calculate())
        assertEquals(OffsetOutcome.Invalid(OffsetField.OFFSET), OffsetForm(offset = "0").calculate())
        assertEquals(OffsetOutcome.Invalid(OffsetField.OFFSET), OffsetForm(offset = "-500").calculate())
        assertEquals(OffsetOutcome.Invalid(OffsetField.OFFSET), OffsetForm(offset = "1e307").calculate())
        assertEquals(OffsetOutcome.Invalid(OffsetField.OFFSET), OffsetForm(offset = "1000mm").calculate())
        assertEquals(OffsetOutcome.Invalid(OffsetField.ANGLE), OffsetForm(angle = "0").calculate())
        assertEquals(OffsetOutcome.Invalid(OffsetField.ANGLE), OffsetForm(angle = "95").calculate())
        assertEquals(OffsetOutcome.Invalid(OffsetField.SECOND), OffsetForm(mode = OffsetMode.ROLLING, second = "").calculate())
        assertEquals(
            OffsetOutcome.Invalid(OffsetField.SECOND),
            OffsetForm(mode = OffsetMode.ROLLING, offset = "0", second = "0").calculate(),
        )
        assertEquals(OffsetOutcome.Invalid(OffsetField.ADVANCE), OffsetForm(mode = OffsetMode.BY_ADVANCE, advance = "").calculate())
        assertEquals(
            OffsetOutcome.Invalid(OffsetField.ADVANCE),
            OffsetForm(mode = OffsetMode.BY_ADVANCE, offset = "10", advance = "100000").calculate(),
        )
        assertEquals(OffsetOutcome.Invalid(OffsetField.TAKEOUT), OffsetForm(fittings = OffsetFittings.CUSTOM, takeout = "").calculate())
        assertEquals(OffsetOutcome.Invalid(OffsetField.GAP), OffsetForm(gap = "").calculate())
    }

    @Test
    fun `an offset smaller than the elbows is a result that does not fit`() {
        val outcome = ready(OffsetForm(offset = "30"))
        assertFalse(outcome.result.fits)
        assertTrue(outcome.result.minimumOffsetMm > 30.0)
    }

    @Test
    fun `switching the elbow kind switches the usual joint gap`() {
        val custom = OffsetForm().withFittings(OffsetFittings.CUSTOM)
        assertEquals("0", custom.gap)
        assertEquals(OFFSET_WELD_GAP_MM, custom.withFittings(OffsetFittings.WELDED_3D).gap)
        val typed = OffsetForm(gap = "3")
        assertEquals("3", typed.withFittings(OffsetFittings.WELDED_3D).gap)
    }

    @Test
    fun `stock angles print without a trailing zero`() {
        assertEquals("45", angleText(45.0))
        assertEquals("22.5", angleText(22.5))
    }
}
