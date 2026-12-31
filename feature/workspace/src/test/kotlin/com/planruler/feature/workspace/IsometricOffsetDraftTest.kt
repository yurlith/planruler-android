package com.planruler.feature.workspace

import com.planruler.isometric.IsoAxis
import com.planruler.isometric.Vec3
import com.planruler.model.IsoPipeSpec
import com.planruler.model.IsoOffsetRequest
import com.planruler.model.IsoPipeSystem
import com.planruler.model.SwissPipeLibrary
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sqrt

class IsometricOffsetDraftTest {
    @Test fun importedRollKeepsThreeAxesTheActualTravelAndTheManualCut() {
        val request = IsoOffsetRequest(300.0, 400.0, 45.0, takeoutMm = 25.55, gapMm = 1.1)
        val draft = IsometricOffsetDraft.fromRequest(request, IsoAxis.EAST)
        assertEquals(IsoAxis.NORTH, draft.sideAxis)
        val plan = requireNotNull(draft.plan())
        assertEquals(500.0, plan.geometry.offsetMm, 1e-8)
        assertEquals(500.0 * sqrt(2.0) - 2 * (25.55 + 1.1), plan.cuts[1], 1e-8)
        val middle = plan.deltas[1]
        assertEquals(500.0, middle.x, 1e-8)
        assertEquals(400.0, middle.y, 1e-8)
        assertEquals(300.0, middle.z, 1e-8)
        assertEquals(-400.0, draft.copy(reverseRoll = true).plan()!!.deltas[1].y, 1e-8)
        assertEquals(OffsetIssue.ROLL, draft.copy(roll = "-1").calculate(true).issue)
    }

    @Test fun importedGeometryNeverAddsFittingDeductionsAndPreservesExactAngle() {
        val request = IsoOffsetRequest(0.0, 400.125, 29.5271245)
        val draft = IsometricOffsetDraft.fromRequest(request, IsoAxis.UP)
        assertEquals(request.angleDeg, draft.angle, 0.0)
        val plan = requireNotNull(draft.calculate(false).plan)
        assertTrue(plan.cuts.isEmpty())
        assertEquals(400.125, plan.geometry.offsetMm, 1e-8)
        assertEquals(0.0, draft.sideAxis.unit.dot(draft.forward.unit), 0.0)
        val large = IsometricOffsetDraft.fromRequest(request.copy(takeoutMm = 300.0), IsoAxis.EAST)
        assertEquals("400", large.lead)
        assertEquals("400", large.tail)
    }

    @Test fun pieceBetweenTwoPressElbowsRespectsThePublishedMinimum() {
        val press = IsometricOffsetDraft(height = "98", angle = 90.0, takeout = "26")
        assertEquals(46.0, press.calculate(true, 46.0).plan!!.cuts[1], 1e-9)
        assertEquals(OffsetIssue.BELOW_MINIMUM, press.copy(height = "80").calculate(true, 46.0).issue)
        assertEquals(28.0, press.copy(height = "80").calculate(true).plan!!.cuts[1], 1e-9)
        assertNotNull(press.copy(height = "80").calculate(false, 46.0).plan)
    }

    private val welded = IsometricOffsetDraft(radius = "76", gap = "2")

    @Test fun `45 degree offset distinguishes centre lengths from three cuts`() {
        val plan = requireNotNull(welded.plan())
        val takeout = 76.0 * (sqrt(2.0) - 1)
        assertEquals(500.0 * sqrt(2.0), plan.geometry.travelMm, 1e-8)
        assertEquals(500.0, plan.geometry.advanceMm, 1e-8)
        assertEquals(500.0 * sqrt(2.0) - 2 * takeout - 4, plan.cuts[1], 1e-8)
        assertEquals(300.0 - takeout - 2, plan.cuts[0], 1e-8)
        assertEquals(plan.cuts[0], plan.cuts[2], 0.0)
        assertEquals(1100.0, plan.deltas.sumOf { it.x }, 1e-8)
        assertEquals(500.0, plan.deltas.sumOf { it.z }, 1e-8)
    }

    @Test fun `all perpendicular orientations preserve the offset and cuts`() {
        for (forward in IsoAxis.entries) for (towards in IsoAxis.entries) {
            val draft = welded.copy(forward = forward, towards = towards)
            if (forward.unit.dot(towards.unit) != 0.0) {
                assertNull(draft.plan())
            } else {
                val plan = requireNotNull(draft.plan())
                val total = plan.deltas.fold(Vec3.ZERO) { a, b -> a + b }
                assertEquals(500.0, total.dot(towards.unit), 1e-8)
                assertEquals(1100.0, total.dot(forward.unit), 1e-8)
            }
        }
    }

    @Test fun `right angle and decimal comma have exact dimensions`() {
        val plan = requireNotNull(welded.copy(height = "500,5", angle = 90.0).plan())
        assertEquals(500.5, plan.geometry.travelMm, 1e-8)
        assertEquals(0.0, plan.geometry.advanceMm, 1e-8)
        assertEquals(344.5, plan.cuts[1], 1e-8)
    }

    @Test fun `impossible parts and nonfinite values cannot be inserted`() {
        listOf(
            welded.copy(height = "0"), welded.copy(height = "10"),
            welded.copy(radius = "NaN"), welded.copy(gap = "-1"),
            welded.copy(lead = "20"), welded.copy(tail = "0"),
            welded.copy(angle = 0.0), welded.copy(angle = Double.NaN),
        ).forEach { assertNull(it.toString(), it.plan()) }
        listOf("NaN", "Infinity", "0", "-1", "500001", "", "1e3", "1m50", "1,2.3", "15f").forEach {
            assertNull(isometricTypedLength(it))
        }
        assertEquals(1000.5, isometricTypedLength("1000,5")!!, 0.0)
    }

    @Test fun `no radius permits drawing without claiming a cut length`() {
        val draft = IsometricOffsetDraft()
        val drawn = requireNotNull(draft.calculate(withCuts = false).plan)
        assertTrue(drawn.cuts.isEmpty())
        assertEquals(500.0 * sqrt(2.0), drawn.geometry.travelMm, 1e-8)
        assertEquals(OffsetIssue.RADIUS, draft.calculate(withCuts = true).issue)
        assertEquals(OffsetIssue.HEIGHT, draft.copy(height = "0").calculate(withCuts = false).issue)
        assertEquals(OffsetIssue.TAIL, draft.copy(tail = "0").calculate(withCuts = false).issue)
    }

    @Test fun `measured fitting takeout is deducted directly without converting it as a radius`() {
        val draft = IsometricOffsetDraft(takeout = "25,5", gap = "1")
        val cuts = requireNotNull(draft.plan()).cuts
        assertEquals(273.5, cuts.first(), 1e-8)
        assertEquals(500.0 * sqrt(2.0) - 53.0, cuts[1], 1e-8)
        assertEquals(OffsetIssue.TAKEOUT, draft.copy(takeout = "").calculate(true).issue)
        assertEquals(OffsetIssue.TOO_SHORT, draft.copy(height = "25").calculate(true).issue)
    }

    @Test fun `press pipe and unspecified DN never inherit a welded steel radius`() {
        fun spec(family: String) = SwissPipeLibrary.spec(
            SwissPipeLibrary.catalog.first { it.familyId == family }, IsoPipeSystem.HEATING_SUPPLY,
        )
        assertNull(offsetSteelReference(spec("flowfit")))
        assertNull(offsetSteelReference(spec("pex")))
        assertNull(offsetSteelReference(spec("mapress")))
        assertNull(offsetSteelReference(IsoPipeSpec(nominalDiameter = 50)))
        assertNotNull(offsetSteelReference(spec("steel")))
        assertNull(offsetSteelReference(spec("steel").copy(outsideDiameterMm = 12.0)))
    }
}
