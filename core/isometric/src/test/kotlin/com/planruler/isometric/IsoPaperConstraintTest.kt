package com.planruler.isometric

import com.planruler.model.IsoPipeSpec
import com.planruler.model.IsoProjectionStyle
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class IsoPaperConstraintTest {
    private val iso = IsoProjection.of(IsoProjectionStyle.ISOMETRIC)
    private val engine = IsometricEngine(IsometricEngine.newSheet("axes", "Axes", 0))
    private val spec = IsoPipeSpec()
    private fun add(start: RunStart, delta: Vec3): RunAdded =
        (engine.addRun(start, delta, spec) as IsoResult.Ok).value

    @Test fun everyFingerDirectionLandsOnAnAxisAndVisibleIntersection() {
        for (zoom in listOf(.01, .04, .12, .4, 1.5)) {
            val step = IsoGrid.spec(100.0, zoom, 22.0).minorStepMm
            for (i in 0 until 360) {
                val angle = Math.toRadians(i.toDouble())
                val tip = P2(cos(angle), sin(angle)) * (step * 5.35)
                val plan = IsoRunPlanner.plan(engine.sheet, iso, Vec3.ZERO, tip, RunPlanOptions(step, followPaper = true))!!
                assertNotNull(plan.direction.axis)
                assertEquals(0.0, iso.project(plan.end).distanceTo(IsoGrid.nearestNode(iso, iso.project(plan.end), step)), 1e-7)
                assertEquals(1, listOf(plan.delta.x, plan.delta.y, plan.delta.z).count { abs(it) > 1e-8 })
            }
        }
    }

    @Test fun tapsChooseTheNearestVisibleTriangleVertexAtEveryElevation() {
        for (level in listOf(-123.0, 0.0, 2777.5)) for (x in -120..120 step 7) for (y in -120..120 step 7) {
            val point = P2(x.toDouble(), y + level)
            val model = IsoGrid.modelPointOnBase(iso, point, 100.0, level)!!
            val actual = iso.project(model).distanceTo(point)
            for (i in -3..3) for (j in -3..3) {
                val alternative = iso.project(Vec3(i * 100.0, j * 100.0, level))
                assertTrue(actual <= alternative.distanceTo(point) + 1e-8)
            }
        }
    }

    @Test fun aSmallWobbleKeepsTheAxisButDeliberateTurnsAndOptionalOffsetsWork() {
        assertEquals(IsoAxis.EAST, iso.matchRun(P2(100.0, -2.0), false, IsoAxis.EAST)!!.run.axis)
        assertEquals(IsoAxis.SOUTH, iso.matchRun(P2(100.0, -40.0), false, IsoAxis.EAST)!!.run.axis)
        assertEquals(IsoAxis.UP, iso.matchRun(P2(1.0, 100.0), false, IsoAxis.EAST)!!.run.axis)
        assertNull(iso.matchRun(P2(100.0, 0.0), true, IsoAxis.EAST)!!.run.axis)
    }

    @Test fun frontalDepthSpansWholeSquares() {
        val p = IsoProjection.of(IsoProjectionStyle.FRONTAL)
        val plan = IsoRunPlanner.plan(engine.sheet, p, Vec3.ZERO, P2(306.0, 303.0), RunPlanOptions(100.0, followPaper = true))!!
        assertEquals(IsoAxis.NORTH, plan.direction.axis)
        assertEquals(300 * sqrt(2.0), plan.lengthMm, 1e-7)
        assertEquals(0.0, p.project(plan.end).distanceTo(P2(300.0, 300.0)), 1e-7)
    }

    @Test fun separateStartDoesNotSplitOrReconnectAnExistingRun() {
        add(RunStart.Point(Vec3.ZERO), Vec3.X * 1000.0)
        val at = RunStart.Point(Vec3.X * 500.0)
        val added = (engine.addRun(at, Vec3.Z * 600.0, spec, separateStart = true) as IsoResult.Ok).value
        assertEquals(2, engine.sheet.pipes.size)
        assertEquals(4, engine.sheet.nodes.size)
        assertEquals(1, IsoNetwork(engine.sheet).incident[added.startNodeId]!!.size)
        assertTrue(engine.addRun(at, Vec3.X * 200.0, spec, separateStart = true) is IsoResult.Error)
    }

    @Test fun movingAnElbowKeepsARectangularLoopSquareAndUndoIsAtomic() {
        val a = add(RunStart.Point(Vec3.ZERO), Vec3.X * 1000.0)
        val b = add(RunStart.Node(a.endNodeId), Vec3.Z * 600.0)
        val c = add(RunStart.Node(b.endNodeId), -Vec3.X * 1000.0)
        add(RunStart.Node(c.endNodeId), -Vec3.Z * 600.0)
        val original = engine.sheet
        val drag = IsoNodeDrag(a.endNodeId, Vec3.X * 1000.0, P2.ZERO)
        val target = Vec3.X * 1400.0
        val preview = drag.preview(original, target)
        engine.stretchAtJoint(drag, target)
        assertEquals(preview.nodes, engine.sheet.nodes)
        val net = IsoNetwork(engine.sheet)
        assertEquals(listOf(1400.0, 600.0, 1400.0, 600.0), engine.sheet.pipes.map(net::length))
        assertEquals(original.pipes, engine.sheet.pipes)
        engine.undo()
        assertEquals(original.nodes, engine.sheet.nodes)
        assertEquals(original, drag.preview(original, -Vec3.X * 400.0))
    }

    @Test fun movingATeeDoesNotBendItsBranchOrTurnALegInsideOut() {
        val a = add(RunStart.Point(Vec3.ZERO), Vec3.X * 500.0)
        add(RunStart.Node(a.endNodeId), Vec3.X * 500.0)
        val branch = add(RunStart.Node(a.endNodeId), Vec3.Z * 600.0)
        val drag = IsoNodeDrag(a.endNodeId, Vec3.X * 500.0, P2.ZERO)
        val net = IsoNetwork(drag.preview(engine.sheet, Vec3.X * 700.0))
        assertEquals(Vec3(700.0, 0.0, 600.0), net.position(branch.endNodeId))
        assertEquals(listOf(700.0, 300.0, 600.0), net.sheet.pipes.map(net::length))
        assertEquals(engine.sheet, drag.preview(engine.sheet, Vec3.X * 1100.0))
    }
}
