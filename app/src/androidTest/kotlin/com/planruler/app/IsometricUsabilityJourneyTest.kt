package com.planruler.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.planruler.model.*
import com.planruler.project.api.ProjectResult
import com.planruler.project.local.FileProjectRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Real touch journeys on a dedicated disposable emulator; no direct engine mutations. */
class IsometricUsabilityJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    @Before fun home() {
        bringPlanRulerToForeground()
        context.getSharedPreferences("planruler-ui-state", 0).edit().clear().commit()
        context.getSharedPreferences("planruler-settings", 0).edit().clear().putString("language", "ENGLISH").commit()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("new-isometric").performScrollTo().performClick()
        compose.waitUntil(10_000) { sheet() != null }
    }

    @Test fun drawCrossSelectDeleteUndoAndReopenWithoutATee() {
        compose.onNodeWithTag("isometric-canvas").performTouchInput {
            swipe(center + Offset(-width * .24f, width * .13856f), center + Offset(width * .24f, -width * .13856f), 650)
        }
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 1 }
        compose.onNodeWithTag("iso-new-run").performClick()
        compose.onNodeWithTag("iso-add-run").assertIsNotEnabled()
        compose.onNodeWithTag("iso-cross-no-join").performClick()
        compose.onNodeWithTag("isometric-canvas").performTouchInput {
            swipe(center + Offset(-width * .24f, -width * .13856f), center + Offset(width * .24f, width * .13856f), 650)
        }
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 2 }
        val crossed = sheet()!!
        assertEquals(4, crossed.nodes.size)
        assertTrue(crossed.pipes[0].from !in listOf(crossed.pipes[1].from, crossed.pipes[1].to))
        assertTrue(crossed.pipes[0].to !in listOf(crossed.pipes[1].from, crossed.pipes[1].to))
        shot("usability-crossing.png")
        // Tap the existing pipe while the drawing tool is still active.
        compose.onNodeWithTag("isometric-canvas").performTouchInput { click(center + Offset(-width * .16f, width * .09238f)) }
        compose.onNodeWithContentDescription("Delete").assertIsDisplayed()
        compose.onNodeWithTag("iso-edit-length").assertIsDisplayed()
        shot("usability-selected.png")
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 1 }
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 2 }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(crossed.pipes, sheet()!!.pipes)
        assertEquals(crossed.nodes, sheet()!!.nodes)
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Actions").assertIsDisplayed()
        compose.onNode(hasText("New run") and hasAnyAncestor(hasTestTag("iso-actions-sheet"))).assertIsDisplayed()
        compose.onNodeWithText("PDF").assertIsDisplayed()
        shot("usability-actions.png")
    }

    @Test fun chooseFlowfitSizeThenEditLengthAndStartASeparateRun() {
        compose.onNodeWithTag("iso-pipe-settings").performClick()
        compose.onNodeWithTag("library-family-flowfit").performClick()
        compose.onNodeWithTag("library-size-32-2.8").performClick()
        compose.onNodeWithTag("library-use").performClick()
        compose.onNodeWithTag("iso-add-run").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 1 }
        val first = sheet()!!.pipes.single()
        assertEquals(32.0, first.spec.outsideDiameterMm!!, 0.0)
        assertEquals(2.8, first.spec.wallThicknessMm!!, 0.0)
        assertNotNull(first.spec.catalogArticle)
        compose.onNodeWithTag("iso-finish-run").performClick()
        compose.onNodeWithContentDescription("Fit all").performClick()
        compose.onNodeWithTag("isometric-canvas").performTouchInput { click(center) }
        compose.onNodeWithTag("iso-edit-length").performClick()
        compose.onNode(hasSetTextAction() and hasText("Length, mm")).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("1600")
        compose.onNodeWithText("Apply").performClick()
        compose.waitUntil(10_000) { sheet()!!.nodes.any { it.position.x == 1600.0 } }
        compose.onNodeWithText("Select", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("isometric-canvas").performTouchInput { click(Offset(width * .1f, height * .15f)) }
        compose.onNodeWithTag("iso-new-run").performClick()
        compose.onNodeWithTag("isometric-canvas").performTouchInput { click(Offset(width * .2f, height * .2f)) }
        compose.onNodeWithTag("iso-add-run").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 2 }
        assertEquals(4, sheet()!!.nodes.size)
        assertEquals(first.spec, sheet()!!.pipes.last().spec)
    }

    @Test fun branchAtTouchedPointKeepsMaterialAndServiceEditsOnlySelectedPipe() {
        compose.onNodeWithTag("iso-pipe-settings").performClick()
        compose.onNodeWithTag("library-family-flowfit").performClick()
        compose.onNodeWithTag("library-size-32-2.8").performClick()
        compose.onNodeWithTag("library-use").performClick()
        compose.onNodeWithTag("iso-add-run").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 1 }
        val originalSpec = sheet()!!.pipes.single().spec
        compose.onNodeWithTag("iso-finish-run").performClick()
        compose.onNodeWithContentDescription("Fit all").performClick()
        compose.onNodeWithTag("isometric-canvas").performTouchInput { click(center) }
        compose.onNodeWithContentDescription("Selected run").performClick()
        compose.onNodeWithTag("iso-branch-here").performClick()
        compose.onNodeWithTag("iso-direction-UP").performClick()
        compose.onNodeWithTag("iso-add-run").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 3 }
        val tee = sheet()!!
        assertEquals(4, tee.nodes.size)
        assertEquals(1, tee.nodes.count { n -> tee.pipes.count { it.from == n.id || it.to == n.id } == 3 })
        assertTrue(tee.pipes.all { it.spec == originalSpec })
        compose.onNodeWithTag("iso-finish-run").performClick()
        compose.onNodeWithContentDescription("Fit all").performClick()
        // Select the first horizontal leg by its stored position and saved viewport.
        val host = tee.pipes.first()
        val a = tee.nodes.first { it.id == host.from }.position
        val b = tee.nodes.first { it.id == host.to }.position
        val drawingY = tee.nodes.map { -(it.position.x + it.position.y) / 2 - it.position.z }
        val fittedCenterY = (drawingY.min() + drawingY.max()) / 2
        compose.waitUntil(10_000) { sheet()?.viewport?.let { kotlin.math.abs(it.centerY - fittedCenterY) < .01 } == true }
        val viewport = sheet()!!.viewport!!
        val modelX = (a.x + b.x) / 2
        val modelY = (a.y + b.y) / 2
        val projectedX = kotlin.math.sqrt(3.0) / 2 * (modelX - modelY)
        val projectedY = -(modelX + modelY) / 2 - (a.z + b.z) / 2
        compose.onNodeWithTag("isometric-canvas").performTouchInput {
            click(center + Offset(((projectedX - viewport.centerX) * viewport.zoom).toFloat(), ((projectedY - viewport.centerY) * viewport.zoom).toFloat()))
        }
        compose.onNodeWithTag("iso-edit-length").assertIsDisplayed()
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Pipe service").performClick()
        compose.onNodeWithText("Cold water", substring = true).performClick()
        device.pressBack()
        compose.waitUntil(10_000) { sheet()!!.pipes.count { it.spec.system == IsoPipeSystem.COLD_WATER } == 1 }
        assertTrue(sheet()!!.pipes.all { it.spec.copy(system = originalSpec.system) == originalSpec })
        shot("usability-tee.png")
    }

    private fun sheet(): IsometricSheet? = runBlocking {
        val id = context.getSharedPreferences("planruler-ui-state", 0).getString("project_id", null) ?: return@runBlocking null
        (FileProjectRepository(context.filesDir.resolve("projects")).load(ProjectId(id)) as? ProjectResult.Ok)?.value?.isometrics?.singleOrNull()
    }
    private fun shot(name: String) {
        compose.waitForIdle(); device.waitForIdle()
        device.takeScreenshot(File(context.getExternalFilesDir(null), name))
    }
}
