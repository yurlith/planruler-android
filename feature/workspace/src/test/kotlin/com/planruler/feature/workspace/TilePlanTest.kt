package com.planruler.feature.workspace

import com.planruler.document.api.RenderedTile
import com.planruler.model.DocumentId
import com.planruler.model.ViewportState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TilePlanTest {
    // An A1 sheet in PDF points.
    private val pageWidth = 2384.0
    private val pageHeight = 1684.0

    @Test
    fun `visible area is rendered at the exact display scale and fully covered`() {
        val viewport = ViewportState(zoom = 3.0, centerX = 1200.0, centerY = 800.0)
        val plan = viewportTilePlan(viewport, 1080, 2200, pageWidth, pageHeight)!!
        assertEquals(3.0, plan.scale, 1e-9)
        // Screen 1080x2200 px at zoom 3 shows 360x733 pt; with the margin every screen pixel is covered.
        val left = plan.cells.minOf { it.left }
        val right = plan.cells.maxOf { it.right }
        val top = plan.cells.minOf { it.top }
        val bottom = plan.cells.maxOf { it.bottom }
        assertTrue(left <= 1200.0 - 180.0 && right >= 1200.0 + 180.0)
        assertTrue(top <= 800.0 - 366.0 && bottom >= 800.0 + 366.0)
        plan.cells.forEach { cell ->
            assertTrue((cell.right - cell.left) * plan.scale <= 1024.0 + 1e-6)
            assertTrue((cell.bottom - cell.top) * plan.scale <= 1024.0 + 1e-6)
        }
        assertTrue(plan.cells.size <= 24)
    }

    @Test
    fun `huge zoom keeps the cell count bounded by lowering the scale`() {
        val plan = viewportTilePlan(
            ViewportState(zoom = 3.0, centerX = 1200.0, centerY = 800.0),
            4000, 4000, pageWidth, pageHeight, maxCells = 6,
        )!!
        assertTrue(plan.cells.size <= 6)
        assertTrue(plan.scale < 3.0)
    }

    @Test
    fun `off page viewport renders nothing`() {
        assertNull(viewportTilePlan(ViewportState(2.0, -5000.0, -5000.0), 1080, 2200, pageWidth, pageHeight))
    }

    @Test
    fun `zoom steps that used to run out of tiles cover the whole screen at display scale`() {
        for (zoom in listOf(2.05, 2.5, 4.1, 6.0, 12.0, 40.0, 64.0)) {
            val plan = viewportTilePlan(ViewportState(zoom, 1200.0, 800.0), 1080, 1700, pageWidth, pageHeight)!!
            assertEquals(zoom, plan.scale, 1e-9)
            assertTrue(plan.cells.minOf { it.left } <= 1200.0 - 540.0 / zoom)
            assertTrue(plan.cells.maxOf { it.right } >= 1200.0 + 540.0 / zoom)
            assertTrue(plan.cells.minOf { it.top } <= 800.0 - 850.0 / zoom)
            assertTrue(plan.cells.maxOf { it.bottom } >= 800.0 + 850.0 / zoom)
        }
    }

    @Test
    fun `interrupted renders keep only visible tiles and never pile up`() {
        val plan = viewportTilePlan(ViewportState(3.0, 1200.0, 800.0), 1080, 1700, pageWidth, pageHeight)!!
        fun tile(left: Double) =
            RenderedTile(DocumentId("d"), 0, left, 700.0, left + 100.0, 800.0, 1, 1, IntArray(1))
        val visible = List(30) { tile(1150.0 + it) }
        val kept = tilesToKeepUnder(listOf(tile(0.0)) + visible, plan, limit = 12)
        assertEquals(visible.takeLast(12), kept)
    }

    @Test
    fun `detected document type wins over a guessed one`() {
        assertEquals("application/pdf", documentMimeType("application/pdf", "image/jpeg"))
        assertEquals("image/jpeg", documentMimeType("image/*", "image/jpeg"))
        assertEquals("image/*", documentMimeType("image/*", ""))
    }
}
