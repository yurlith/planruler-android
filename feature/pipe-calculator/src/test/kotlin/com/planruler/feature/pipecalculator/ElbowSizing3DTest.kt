package com.planruler.feature.pipecalculator

import com.planruler.fabrication3d.ChainPath3D
import com.planruler.fabrication3d.ChainPlan3D
import com.planruler.fabrication3d.ChainStep3D
import com.planruler.fabrication3d.ElbowGeometry3D
import com.planruler.fabrication3d.Fabrication3DError
import com.planruler.fabrication3d.Fabrication3DResult
import com.planruler.fabrication3d.ParameterRule3D
import com.planruler.fabrication3d.catalog.toAssemblyProfile3D
import com.planruler.fabrication3d.engine.DefaultFabrication3DEngine
import com.planruler.pipecalculator.FlangedOffsetAssemblyInput
import com.planruler.pipecalculator.calculateFlangedOffsetAssembly
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElbowSizing3DTest {
    private val engine = DefaultFabrication3DEngine()
    private val profile = calculateFlangedOffsetAssembly(
        FlangedOffsetAssemblyInput(dn = 50, pn = 16, targetOffsetMm = 500.0, overallFaceToFaceMm = 1_600.0),
    ).toAssemblyProfile3D()
    private val plan = ChainPlan3D(
        steps = listOf(
            ChainStep3D.Pipe(300.0),
            ChainStep3D.Elbow(45.0, 0.0, centerlineRadiusMm = 190.5),
            ChainStep3D.Pipe(300.0),
            ChainStep3D.Elbow(-45.0),
        ),
    )

    @Test
    fun `one elbow takes its own radius and the others keep the route's`() {
        val editor = (engine.chains.fromPlan(profile, plan) as Fabrication3DResult.Ok).value
        fun elbow(index: Int) = editor.assembly.parts.first { it.id == editor.partIdAt(ChainPath3D(listOf(index))) }

        assertEquals(190.5, (elbow(1).definition.geometry as ElbowGeometry3D).centerlineRadiusMm, 1e-9)
        assertNull(elbow(1).definition.catalogId)
        assertEquals(profile.elbow.centerlineRadiusMm, (elbow(3).definition.geometry as ElbowGeometry3D).centerlineRadiusMm, 1e-9)
        assertEquals(profile.elbow.catalogId, elbow(3).definition.catalogId)
    }

    @Test
    fun `a radius inside the pipe is refused`() {
        val refused = engine.chains.fromPlan(profile, ChainPlan3D(steps = listOf(ChainStep3D.Elbow(45.0, 0.0, 20.0))))
        val error = (refused as Fabrication3DResult.Failure).error as Fabrication3DError.InvalidParameter

        assertEquals(ParameterRule3D.RADIUS_TOO_SMALL, error.rule)
    }

    @Test
    fun `a typed Z gives the radius for the typed angle`() {
        val sizing = elbowSizing(ChainStep3D.Elbow(90.0), routeRadiusMm = 76.0)
        assertEquals(76.0, sizing.radiusMm(90.0)!!, 1e-9)

        sizing.mode = ElbowSizingMode.TAKE_OUT
        sizing.takeOut = "120,5"
        assertEquals(120.5, sizing.radiusMm(90.0)!!, 1e-9)
        assertEquals(120.5, elbowTakeOutMm(45.0, sizing.radiusMm(45.0)!!)!!, 1e-9)

        sizing.takeOut = ""
        assertNull(sizing.radiusMm(90.0))
    }

    @Test
    fun `an own radius survives saving and older plans open without one`() {
        assertEquals(plan, decodeChainPlan(encodeChainPlan(plan)))
        val header = encodeChainPlan(ChainPlan3D()).substringBefore('|')
        assertEquals(listOf(ChainStep3D.Elbow(45.0, 30.0)), decodeChainPlan("$header|E,45.0,30.0").steps)
    }

    @Test
    fun `a thicker pipe drops only the radii it cannot take instead of the route`() {
        val thick = profile.copy(elbow = profile.elbow.copy(outsideDiameterMm = 114.3))
        val steps = listOf(
            ChainStep3D.Elbow(45.0, 0.0, 50.0),
            ChainStep3D.Tee(branch = listOf(ChainStep3D.Elbow(45.0, 0.0, 40.0), ChainStep3D.Elbow(45.0, 0.0, 200.0))),
        )
        val fitted = ChainPlan3D(steps = steps).withElbowRadiiFitting(thick).steps

        assertNull((fitted[0] as ChainStep3D.Elbow).centerlineRadiusMm)
        val branch = (fitted[1] as ChainStep3D.Tee).branch.map { (it as ChainStep3D.Elbow).centerlineRadiusMm }
        assertEquals(listOf(null, 200.0), branch)
        assertTrue(ChainPlan3D(steps = steps).withElbowRadiiFitting(profile).steps == steps)
    }

    @Test
    fun `editable numbers keep what was typed`() {
        assertEquals("300.0", editableNumber(300.0))
        assertEquals("11.25", editableNumber(11.25))
        assertEquals("31.48", editableNumber(31.4802))
        assertEquals("-45.0", editableNumber(-45.0))
    }
}
