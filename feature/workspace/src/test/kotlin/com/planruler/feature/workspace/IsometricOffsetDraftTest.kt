package com.planruler.feature.workspace

import com.planruler.isometric.IsoAxis
import com.planruler.isometric.Vec3
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sqrt

class IsometricOffsetDraftTest {
    @Test fun `45 degree offset distinguishes centre lengths from three cuts`() {
        val plan = requireNotNull(IsometricOffsetDraft().plan())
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
            val draft = IsometricOffsetDraft(forward = forward, towards = towards)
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
        val plan = requireNotNull(IsometricOffsetDraft(height = "500,5", angle = 90.0).plan())
        assertEquals(500.5, plan.geometry.travelMm, 1e-8)
        assertEquals(0.0, plan.geometry.advanceMm, 1e-8)
        assertEquals(344.5, plan.cuts[1], 1e-8)
    }

    @Test fun `impossible parts and nonfinite values cannot be inserted`() {
        listOf(
            IsometricOffsetDraft(height = "0"), IsometricOffsetDraft(height = "10"),
            IsometricOffsetDraft(radius = "NaN"), IsometricOffsetDraft(gap = "-1"),
            IsometricOffsetDraft(lead = "20"), IsometricOffsetDraft(tail = "0"),
            IsometricOffsetDraft(angle = 0.0), IsometricOffsetDraft(angle = Double.NaN),
        ).forEach { assertNull(it.toString(), it.plan()) }
        listOf("NaN", "Infinity", "0", "-1", "500001", "").forEach { assertNull(isometricTypedLength(it)) }
        assertEquals(1000.5, isometricTypedLength("1000,5")!!, 0.0)
    }
}
