package com.planruler.isometric

import com.planruler.model.IsoGridStyle
import com.planruler.model.IsoPipeSpec
import org.junit.Assert.*
import org.junit.Test

class IsometricPathTest {
    private var id = 0
    private fun engine() = IsometricEngine(IsometricEngine.newSheet("test", "test", 0),
        clock = { 1L }, idGenerator = { "part-${id++}" })

    @Test fun `complete offset is one undo and redo operation`() {
        val engine = engine()
        val original = engine.sheet
        val result = engine.addPath(RunStart.Point(Vec3.ZERO), listOf(
            Vec3(300.0, 0.0, 0.0), Vec3(500.0, 0.0, 500.0), Vec3(300.0, 0.0, 0.0)), IsoPipeSpec())
        assertTrue(result is IsoResult.Ok)
        assertEquals(3, engine.sheet.pipes.size)
        assertEquals(2, IsoNetwork(engine.sheet).fittings().count { it.kind == IsoFittingKind.ELBOW })
        val complete = engine.sheet
        engine.undo()
        assertEquals(original.nodes, engine.sheet.nodes)
        assertEquals(original.pipes, engine.sheet.pipes)
        engine.redo()
        assertEquals(complete, engine.sheet)
    }

    @Test fun `late rejection rolls back host splitting and preserves redo`() {
        val engine = engine()
        val host = (engine.addRun(RunStart.Point(Vec3.ZERO), Vec3(1000.0, 0.0, 0.0), IsoPipeSpec()) as IsoResult.Ok).value
        engine.setGridStyle(IsoGridStyle.SQUARE)
        engine.undo()
        val original = engine.sheet
        val result = engine.addPath(RunStart.OnPipe(host.pipeId, 500.0), listOf(
            Vec3(0.0, 0.0, 500.0), Vec3(0.0, 0.0, -500.0)), IsoPipeSpec())
        assertTrue(result is IsoResult.Error)
        assertEquals(original, engine.sheet)
        assertTrue(engine.state.value.canRedo)
        engine.redo()
        assertEquals(IsoGridStyle.SQUARE, engine.sheet.gridStyle)
    }

    @Test fun `square paper stays on world multiples after panning`() {
        val lines = IsoGrid.squareLines(Rect2(-175.0, -225.0, 325.0, 275.0), GridSpec(100.0, 5))
        assertEquals(10, lines.size)
        lines.forEach {
            val coordinate = if (it.start.x == it.end.x) it.start.x else it.start.y
            assertEquals(0.0, coordinate % 100.0, 0.0)
            assertEquals(coordinate == 0.0, it.major)
        }
        assertTrue(IsoGrid.squareLines(Rect2(-1e9, -1e9, 1e9, 1e9), GridSpec(1.0, 5)).isEmpty())
    }
}
