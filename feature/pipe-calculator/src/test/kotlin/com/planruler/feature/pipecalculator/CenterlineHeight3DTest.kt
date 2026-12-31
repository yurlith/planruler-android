package com.planruler.feature.pipecalculator

import com.planruler.fabrication3d.ChainPath3D
import com.planruler.fabrication3d.ChainPlan3D
import com.planruler.fabrication3d.ChainStep3D
import com.planruler.fabrication3d.Fabrication3DResult
import com.planruler.fabrication3d.catalog.toAssemblyProfile3D
import com.planruler.fabrication3d.engine.DefaultFabrication3DEngine
import com.planruler.pipecalculator.FlangedOffsetAssemblyInput
import com.planruler.pipecalculator.calculateFlangedOffsetAssembly
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CenterlineHeight3DTest {
    private val engine = DefaultFabrication3DEngine()
    private val profile = calculateFlangedOffsetAssembly(
        FlangedOffsetAssemblyInput(dn = 50, pn = 16, targetOffsetMm = 500.0, overallFaceToFaceMm = 1_600.0),
    ).toAssemblyProfile3D()

    @Test
    fun `vertical 45 degree elbow reports inlet to outlet center height on world Z`() {
        val editor = editor(
            ChainPlan3D(
                steps = listOf(
                    ChainStep3D.Pipe(300.0),
                    ChainStep3D.Elbow(45.0, 90.0),
                ),
            ),
        )
        val elbowId = requireNotNull(editor.partIdAt(ChainPath3D(listOf(1))))

        val measurement = requireNotNull(centerlineHeight3D(editor.assembly, elbowId))

        assertEquals(76.0 * (1.0 - kotlin.math.cos(Math.toRadians(45.0))), measurement.heightMm, 1e-6)
        assertFalse(measurement.usesParallelPipeAxes)
        assertTrue(measurement.lowerCode.isNotBlank())
        assertTrue(measurement.upperCode.isNotBlank())
    }

    @Test
    fun `two elbow offset uses lower and upper parallel pipe axes`() {
        val editor = editor(
            ChainPlan3D(
                steps = listOf(
                    ChainStep3D.Pipe(300.0),
                    ChainStep3D.Elbow(45.0, 90.0),
                    ChainStep3D.Pipe(400.0),
                    ChainStep3D.Elbow(-45.0, 0.0),
                    ChainStep3D.Pipe(300.0),
                ),
            ),
        )
        val selected = requireNotNull(editor.partIdAt(ChainPath3D(listOf(3))))

        val measurement = requireNotNull(centerlineHeight3D(editor.assembly, selected))

        assertTrue(measurement.usesParallelPipeAxes)
        assertTrue(measurement.heightMm > 300.0)
        assertEquals(measurement.heightMm, measurement.axisOffsetMm, 1e-6)
    }

    @Test
    fun `horizontal offset keeps zero elevation but reports full axis distance`() {
        val editor = editor(
            ChainPlan3D(
                steps = listOf(
                    ChainStep3D.Pipe(300.0),
                    ChainStep3D.Elbow(45.0, 0.0),
                    ChainStep3D.Pipe(400.0),
                    ChainStep3D.Elbow(-45.0, 0.0),
                    ChainStep3D.Pipe(300.0),
                ),
            ),
        )

        val measurement = requireNotNull(centerlineHeight3D(editor.assembly, editor.partIdAt(ChainPath3D(listOf(3)))))

        assertEquals(0.0, measurement.heightMm, 1e-6)
        assertTrue(measurement.axisOffsetMm > 300.0)
    }

    @Test
    fun `dimensions remain available without a selected element in a rolling offset`() {
        val editor = editor(
            ChainPlan3D(
                steps = listOf(
                    ChainStep3D.Pipe(240.0),
                    ChainStep3D.Elbow(45.0, 37.0),
                    ChainStep3D.Pipe(520.0),
                    ChainStep3D.Elbow(-45.0, 0.0),
                    ChainStep3D.Pipe(310.0),
                ),
            ),
        )

        val dimensions = requireNotNull(assemblyDimensions3D(editor.assembly, selectedPartId = null))

        assertTrue(dimensions.deltaXmm > 0.0)
        assertTrue(dimensions.deltaYmm > 0.0)
        assertTrue(dimensions.deltaZmm > 0.0)
        assertTrue(dimensions.directDistanceMm > dimensions.deltaXmm)
        assertTrue(requireNotNull(dimensions.centerlineHeight).heightMm > 0.0)
    }

    private fun editor(plan: ChainPlan3D) = engine.chains.fromPlan(profile, plan).value()

    private fun <T> Fabrication3DResult<T>.value(): T = when (this) {
        is Fabrication3DResult.Ok -> value
        is Fabrication3DResult.Failure -> error("fixture failed: $error")
    }
}
