package com.planruler.feature.pipecalculator

import com.planruler.fabrication3d.ChainPlan3D
import com.planruler.fabrication3d.ChainStep3D
import com.planruler.fabrication3d.ElbowGeometry3D
import com.planruler.fabrication3d.Fabrication3DResult
import com.planruler.fabrication3d.FabricationPartKind
import com.planruler.fabrication3d.ParametricAssembly3D
import com.planruler.fabrication3d.catalog.toAssemblyProfile3D
import com.planruler.fabrication3d.engine.DefaultFabrication3DEngine
import com.planruler.pipecalculator.FlangedOffsetAssemblyInput
import com.planruler.pipecalculator.calculateFlangedOffsetAssembly
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PartDimensions3DTest {
    private val profile = calculateFlangedOffsetAssembly(
        FlangedOffsetAssemblyInput(dn = 50, pn = 16, targetOffsetMm = 500.0, overallFaceToFaceMm = 1_600.0),
    ).toAssemblyProfile3D()

    private val riser = assembly(
        ChainStep3D.Pipe(300.0),
        ChainStep3D.Elbow(45.0, 90.0),
        ChainStep3D.Pipe(400.0),
        ChainStep3D.Elbow(-45.0),
        ChainStep3D.Pipe(300.0),
    )

    @Test
    fun `an elbow lists its angle Z and radius first`() {
        val elbow = riser.parts.first { it.definition.geometry is ElbowGeometry3D }
        val geometry = elbow.definition.geometry as ElbowGeometry3D
        val z = geometry.centerlineRadiusMm * kotlin.math.tan(Math.toRadians(22.5))

        assertEquals(
            "∠ 45.0° · Z ${sceneNumber(z)} · R ${sceneNumber(geometry.centerlineRadiusMm)} mm",
            exactPartDimensions(elbow).first(),
        )
    }

    @Test
    fun `the axes cross at the same Z from both weld ends in the world`() {
        riser.parts.filter { it.definition.geometry is ElbowGeometry3D }.forEach { elbow ->
            val crossing = requireNotNull(elbowAxesCrossing(elbow))
            val z = requireNotNull(elbowRealDimensions(elbow.definition.geometry as ElbowGeometry3D).centerToEndMm)
            assertEquals(z, crossing.distanceTo(elbow.worldPort("start").frame.position), 1e-6)
            assertEquals(z, crossing.distanceTo(elbow.worldPort("end").frame.position), 1e-6)
        }
    }

    @Test
    fun `every elbow has angle and Z in the scene and the riser its height without a selection`() {
        val labels = sceneFittingDimensions3D(riser, selectedPartId = null, showHeight = true)

        assertEquals(2, labels.count { !it.drawn && it.label.startsWith("45.0° · Z ") })
        val height = labels.single { it.label.startsWith("H ") }
        assertEquals(requireNotNull(centerlineHeight3D(riser)).heightMm, height.end.z - height.start.z, 1e-6)
        assertEquals(height.start.x, height.end.x, 1e-9)
        assertEquals(height.start.y, height.end.y, 1e-9)
    }

    @Test
    fun `the selected elbow gets Z on both legs`() {
        val elbow = riser.parts.first { it.definition.geometry is ElbowGeometry3D }
        val drawn = sceneFittingDimensions3D(riser, elbow.id, showHeight = false).filter { it.drawn }

        assertEquals(2, drawn.size)
        assertTrue(drawn.all { it.label.startsWith("Z ") })
    }

    @Test
    fun `a tee lists Z of the run and of the branch`() {
        val tee = assembly(ChainStep3D.Tee()).parts.first { it.definition.kind == FabricationPartKind.TEE }

        assertTrue(exactPartDimensions(tee).any { it.startsWith("Z ") && it.contains("Z⊥ ") })
    }

    private fun assembly(vararg steps: ChainStep3D): ParametricAssembly3D =
        when (val result = DefaultFabrication3DEngine().chains.fromPlan(profile, ChainPlan3D(steps = steps.toList()))) {
            is Fabrication3DResult.Ok -> result.value.assembly
            is Fabrication3DResult.Failure -> error("fixture failed: ${result.error}")
        }
}
