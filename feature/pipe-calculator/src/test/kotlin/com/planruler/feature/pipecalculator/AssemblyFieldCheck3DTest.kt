package com.planruler.feature.pipecalculator

import com.planruler.fabrication3d.AssemblyIssue3D
import com.planruler.fabrication3d.AssemblyIssueCode
import com.planruler.fabrication3d.ChainPlan3D
import com.planruler.fabrication3d.ChainStart3D
import com.planruler.fabrication3d.ChainStep3D
import com.planruler.fabrication3d.ChainTerminal3D
import com.planruler.fabrication3d.Fabrication3DResult
import com.planruler.fabrication3d.MeshQuality3D
import com.planruler.fabrication3d.StraightPipeGeometry3D
import com.planruler.fabrication3d.catalog.toAssemblyProfile3D
import com.planruler.fabrication3d.engine.DefaultFabrication3DEngine
import com.planruler.fabrication3d.getOrNull
import com.planruler.pipecalculator.FlangedOffsetAssemblyInput
import com.planruler.pipecalculator.calculateFlangedOffsetAssembly
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssemblyFieldCheck3DTest {
    private val profile = calculateFlangedOffsetAssembly(
        FlangedOffsetAssemblyInput(dn = 50, pn = 16, targetOffsetMm = 500.0, overallFaceToFaceMm = 1_600.0),
    ).toAssemblyProfile3D()

    private fun assembly(terminal: ChainTerminal3D, vararg steps: ChainStep3D) =
        (DefaultFabrication3DEngine().chains.fromPlan(
            profile,
            ChainPlan3D(start = ChainStart3D(terminal = terminal), steps = steps.toList()),
        ) as Fabrication3DResult.Ok).value.assembly

    @Test
    fun `it lists welds open ends and equal cuts together`() {
        val route = assembly(
            ChainTerminal3D.OPEN_END,
            ChainStep3D.Pipe(250.0), ChainStep3D.Elbow(45.0, 90.0), ChainStep3D.Pipe(500.0), ChainStep3D.Pipe(250.0),
        )
        val check = buildAssemblyFieldCheck3D(route, profile, emptyList())

        assertTrue(check.ready)
        assertEquals(3, check.weldCount)
        assertEquals(2, check.openEnds.size)
        assertEquals(0, check.flangeEnds)
        assertEquals(1_000.0, check.totalPipeLengthMm, 1e-9)
        assertEquals(listOf(500.0, 250.0), check.cuts.map { it.lengthMm })
        assertEquals(2, check.cuts[1].codes.size)
    }

    @Test
    fun `a flange face is not an open end`() {
        val check = buildAssemblyFieldCheck3D(
            assembly(ChainTerminal3D.FLANGE, ChainStep3D.Pipe(300.0)), profile, emptyList(),
        )

        assertEquals(1, check.flangeEnds)
        assertEquals(1, check.openEnds.size)
    }

    @Test
    fun `a short cut or a clash stops it and a running check is not a pass`() {
        val route = assembly(ChainTerminal3D.OPEN_END, ChainStep3D.Pipe(100.0))
        val part = route.parts.single()
        val pipe = part.definition.geometry as StraightPipeGeometry3D
        val short = route.copy(
            parts = listOf(part.copy(definition = part.definition.copy(geometry = pipe.copy(lengthMm = 1.0)))),
        )
        val clash = listOf(AssemblyIssue3D("P1/P1", AssemblyIssueCode.SELF_INTERSECTION))

        assertEquals(1, buildAssemblyFieldCheck3D(short, profile, emptyList()).shortCuts.size)
        assertFalse(buildAssemblyFieldCheck3D(short, profile, emptyList()).ready)
        assertFalse(buildAssemblyFieldCheck3D(route, profile, clash).ready)
        val running = buildAssemblyFieldCheck3D(route, profile, null)
        assertFalse(running.ready)
        assertNull(running.clashes)
    }

    @Test
    fun `other pipelines in the scene do not count`() {
        val route = assembly(ChainTerminal3D.OPEN_END, ChainStep3D.Pipe(100.0), ChainStep3D.Elbow(45.0))
        val other = SceneLayer3D(1, route, DefaultFabrication3DEngine().mesh.build(route, MeshQuality3D.DRAFT).getOrNull()!!)
        val active = mergeSceneAssembly(route, 0, listOf(other)).activeRun()

        assertEquals(route.parts.map { it.id }, active.parts.map { it.id })
        assertEquals(route.connections, active.connections)
    }
}
