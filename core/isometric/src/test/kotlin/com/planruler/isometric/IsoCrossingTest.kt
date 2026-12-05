package com.planruler.isometric

import com.planruler.model.IsoPipeSpec
import org.junit.Assert.*
import org.junit.Test

class IsoCrossingTest {
    private val spec = IsoPipeSpec()
    private fun engine() = IsometricEngine(IsometricEngine.newSheet("crossing", "Crossing", 0))
    private fun IsometricEngine.run(start: RunStart, delta: Vec3, join: Boolean = true) =
        (addRun(start, delta, spec, join) as IsoResult.Ok).value

    @Test fun crossingThroughAnExistingJointDoesNotSplitOrCreateATeeWhenDisabled() {
        val e = engine()
        val pipe = e.run(RunStart.Point(Vec3(-1000.0, 0.0, 0.0)), Vec3.X * 2000.0)
        e.splitPipe(pipe.pipeId, 1000.0)
        val before = e.sheet
        val cross = e.run(RunStart.Point(Vec3(0.0, -1000.0, 0.0)), Vec3.Y * 2000.0, false)
        assertEquals(1, cross.pipeIds.size)
        assertFalse(cross.joinedExisting)
        assertEquals(0, IsoNetwork(e.sheet).fittings().count { it.kind == IsoFittingKind.TEE || it.kind == IsoFittingKind.CROSS })
        assertEquals(4000.0, IsoTakeoff.of(e.sheet).totalLengthMm, 0.0)
        assertEquals(2, IsoCrossings.of(e.sheet).size) // both sides of the original split are interrupted
        e.undo(); assertEquals(before, e.sheet)
        e.redo(); assertEquals(3, e.sheet.pipes.size)
    }

    @Test fun unjoinedStartAndEndStaySeparateButAnExplicitContinuationStaysConnected() {
        val e = engine()
        val host = e.run(RunStart.Point(Vec3.ZERO), Vec3.X * 2000.0)
        val start = e.run(RunStart.OnPipe(host.pipeId, 1000.0), Vec3.Y * 1000.0, false)
        assertEquals(2, e.sheet.pipes.size) // no split of the host
        val continuation = e.run(RunStart.Node(start.endNodeId), Vec3.Y * -500.0 + Vec3.Z * 500.0, false)
        assertEquals(start.endNodeId, continuation.startNodeId)
        val end = e.run(RunStart.Point(Vec3(2000.0, -1000.0, 0.0)), Vec3.Y * 1000.0, false)
        assertNotEquals(host.endNodeId, end.endNodeId)
        assertEquals(IsoNetwork(e.sheet).position(host.endNodeId), IsoNetwork(e.sheet).position(end.endNodeId))
    }

    @Test fun ordinaryEndJoinStillCreatesATee() {
        val e = engine()
        e.run(RunStart.Point(Vec3.ZERO), Vec3.X * 2000.0)
        val joined = e.run(RunStart.Point(Vec3(1000.0, -1000.0, 0.0)), Vec3.Y * 1000.0)
        assertTrue(joined.joinedExisting)
        assertEquals(1, IsoNetwork(e.sheet).fittings().count { it.kind == IsoFittingKind.TEE })
    }

    @Test fun bypassCannotDuplicateAnExistingPipe() {
        val e = engine()
        e.run(RunStart.Point(Vec3.ZERO), Vec3.X * 2000.0)
        val before = e.sheet
        assertTrue(e.addRun(RunStart.Point(Vec3.ZERO), Vec3.X * 2000.0, spec, false) is IsoResult.Error)
        assertEquals(before, e.sheet)
    }

    @Test fun screenAndExportsShowBreakAtUnconnectedCrossingOnly() {
        val e = engine()
        val host = e.run(RunStart.Point(Vec3(-1000.0, 0.0, 0.0)), Vec3.X * 2000.0)
        e.run(RunStart.Point(Vec3(0.0, -1000.0, 0.0)), Vec3.Y * 2000.0, false)
        assertEquals(1, IsoCrossings.of(e.sheet).size)
        val scene = IsoSceneBuilder.build(e.sheet, IsoSceneStyle.forPaper(10.0))
        assertEquals(2, scene.strokes.count { it.role == IsoRole.PIPE && it.pipeId == host.pipeId })
        e.deletePipe(e.sheet.pipes.last().id)
        assertTrue(IsoCrossings.of(e.sheet).isEmpty())
    }
}
