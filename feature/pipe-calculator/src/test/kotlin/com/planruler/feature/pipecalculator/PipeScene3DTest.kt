package com.planruler.feature.pipecalculator

import com.planruler.fabrication3d.*
import com.planruler.fabrication3d.catalog.toAssemblyProfile3D
import com.planruler.fabrication3d.engine.DefaultFabrication3DEngine
import com.planruler.model.AppLanguage
import com.planruler.pipecalculator.FlangedOffsetAssemblyInput
import com.planruler.pipecalculator.calculateFlangedOffsetAssembly
import org.junit.Assert.*
import org.junit.Test

class PipeScene3DTest {
    private val engine = DefaultFabrication3DEngine()
    private val profile = calculateFlangedOffsetAssembly(
        FlangedOffsetAssemblyInput(dn = 50, pn = 16, targetOffsetMm = 500.0, overallFaceToFaceMm = 1600.0),
    ).toAssemblyProfile3D()
    private fun plan(y: Double = 0.0, length: Double = 1000.0) = ChainPlan3D(
        start = ChainStart3D(position = Vec3(0.0, y, 0.0), terminal = ChainTerminal3D.OPEN_END),
        steps = listOf(ChainStep3D.Pipe(length), ChainStep3D.Flange()),
    )
    private fun assembly(plan: ChainPlan3D) = requireNotNull(engine.chains.fromPlan(profile, plan).getOrNull()).assembly
    private fun mesh(assembly: ParametricAssembly3D) = requireNotNull(engine.mesh.build(assembly, MeshQuality3D.DRAFT).getOrNull())

    @Test fun sceneRoundTripAndActiveEditsPreserveEveryOtherPipeline() {
        val recipes = (0 until 100).map { encodeChainPlan(plan(it * 600.0)) }
        val original = PipeSceneRecipe(37, recipes).encode()
        assertEquals(PipeSceneRecipe(37, recipes), decodePipeScene(original))
        assertEquals(plan(37 * 600.0), decodeChainPlan(original))
        val next = encodeChainPlan(plan(37 * 600.0, 1250.0))
        val changed = requireNotNull(decodePipeScene(updateActiveSceneRecipe(original, next)))
        assertEquals(next, changed.recipes[37])
        assertEquals(recipes.filterIndexed { i, _ -> i != 37 }, changed.recipes.filterIndexed { i, _ -> i != 37 })
        assertNull(decodePipeScene(encodeChainPlan(plan())))
        assertNull(decodePipeScene("SCENE1\n200\ninvalid"))
    }

    @Test fun mergedSceneHasUniquePartIdsAndValidConnectionsAndFlangeLengths() {
        val active = assembly(plan())
        val layers = (1..10).map { index ->
            val a = assembly(plan(index * 600.0, 1000.0 + index * 10.0))
            SceneLayer3D(index, a, mesh(a))
        }
        val combined = mergeSceneAssembly(active, 0, layers)
        assertEquals(active.parts.size * 11, combined.parts.size)
        combined.connections.forEach {
            assertNotNull(combined.worldPortOrNull(it.first))
            assertNotNull(combined.worldPortOrNull(it.second))
        }
        val combinedMesh = mergeSceneMesh(mesh(active), layers)
        combinedMesh.triangles.forEach { assertNotNull(combined.partOrNull(it.partId)) }
        assertTrue(combinedMesh.bounds.contains(Vec3(0.0, 6000.0, 0.0)))
        for (language in listOf(AppLanguage.POLISH, AppLanguage.GERMAN)) {
            val flanges = buildAssemblyPartFieldRows(combined, language).filter { it.kind == FabricationPartKind.FLANGE }
            assertEquals(11, flanges.size)
            assertTrue(flanges.all { it.primaryValue == "L 45 mm" })
        }
        assertEquals(11550.0, buildAssemblyMaterialFieldSummary(combined).totalPipeLengthMm, 1e-6)
    }

    @Test fun lengthEditsKeepWorldPointsFixedOnScreenUntilExplicitFit() {
        val first = mesh(assembly(plan()))
        val changed = mesh(assembly(plan(length = 2500.0)))
        for (perspective in listOf(true, false)) {
            val before = SceneProjector3D(first, 1000f, 700f, -32f, 24f, 1.15f, perspective)
            val after = SceneProjector3D(changed, 1000f, 700f, -32f, 24f, 1.15f, perspective, framingBounds = first.bounds)
            for (point in listOf(Vec3.ZERO, Vec3(500.0, 0.0, 0.0), Vec3(1000.0, 0.0, 0.0))) {
                assertEquals(before.project(point).screen, after.project(point).screen)
            }
        }
    }
}

