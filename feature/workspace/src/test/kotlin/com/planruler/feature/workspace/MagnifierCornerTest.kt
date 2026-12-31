package com.planruler.feature.workspace

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.planruler.model.MagnifierPlacement
import com.planruler.model.ScreenPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MagnifierCornerTest {
    private val canvas = IntSize(1179, 1800)

    private fun corner(x: Double, y: Double, placement: MagnifierPlacement = MagnifierPlacement.AUTO) =
        magnifierCorner(ScreenPoint(x, y), canvas, window = 396f, gap = 132f, placement = placement)

    @Test
    fun `sits above the finger when there is room`() {
        assertEquals(IntOffset(372, 472), corner(900.0, 1000.0))
    }

    @Test
    fun `never covers the finger's level near the top or bottom edge`() {
        MagnifierPlacement.entries.forEach { placement ->
            listOf(0.0, 200.0, 527.0, 528.0, 1000.0, 1800.0).forEach { y ->
                val top = corner(900.0, y, placement).y
                assertTrue("$placement at $y", y < top || y > top + 396)
            }
        }
    }
}
