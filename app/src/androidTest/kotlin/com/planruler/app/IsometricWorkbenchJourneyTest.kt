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

/** Runs on the dedicated disposable PlanRuler emulator. */
class IsometricWorkbenchJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val repository get() = FileProjectRepository(context.filesDir.resolve("projects"))

    @Before fun home() {
        bringPlanRulerToForeground()
        context.getSharedPreferences("planruler-ui-state", 0).edit().clear().commit()
        context.getSharedPreferences("planruler-settings", 0).edit().clear().putString("language", "ENGLISH").commit()
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        context.filesDir.resolve("projects").apply { deleteRecursively(); mkdirs() }
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("new-isometric").performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(10_000) { stored()?.isometrics?.size == 1 }
    }

    @Test fun typedRunsOffsetUndoAndSavedSquarePaper() {
        shot("workbench-empty.png")
        compose.onNodeWithTag("iso-add-run").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 1 }
        compose.onNodeWithTag("iso-direction-UP").performClick()
        compose.onNodeWithTag("iso-run-length").performTextReplacement("700")
        device.pressBack()
        compose.onNodeWithTag("iso-add-run").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 2 }
        assertTrue(sheet()!!.nodes.any { it.position == IsoPoint(1000.0, 0.0, 700.0) })
        compose.onNodeWithTag("iso-direction-EAST").performClick()
        compose.onNodeWithText("Offset", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("iso-offset-travel").assertTextContains("707.1", substring = true)
        compose.onNodeWithTag("iso-offset-cuts").performClick()
        compose.onNodeWithTag("iso-offset-add").assertIsNotEnabled()
        compose.onNodeWithTag("iso-offset-radius").performScrollTo().performTextReplacement("76")
        compose.onNodeWithTag("iso-offset-gap").performScrollTo().performTextReplacement("2")
        device.pressBack()
        compose.onNodeWithTag("iso-offset-cut").assertTextContains("640.1", substring = true)
        shot("workbench-offset.png")
        compose.onNodeWithTag("iso-offset-add").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 5 }
        assertTrue(sheet()!!.nodes.any { kotlin.math.abs(it.position.x - 2100.0) < 1e-6 && it.position.z == 1200.0 })
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 2 }
        compose.onNodeWithContentDescription("Redo").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 5 }
        compose.onNodeWithTag("iso-grid-settings").performClick()
        compose.onNodeWithTag("iso-grid-SQUARE").performClick()
        device.pressBack()
        compose.waitUntil(10_000) { sheet()?.gridStyle == IsoGridStyle.SQUARE }
        shot("workbench-drawing.png")
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(5, sheet()!!.pipes.size)
        assertEquals(IsoGridStyle.SQUARE, sheet()!!.gridStyle)
        assertTrue(context.getSharedPreferences("planruler-ui-state", 0).getBoolean("isometric_open", false))
        compose.onNodeWithText("Pipe", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("iso-direction-EAST").performClick()
        compose.onNodeWithTag("iso-run-length").performTextReplacement("400")
        device.pressBack()
        compose.onNodeWithTag("iso-add-run").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 6 }
        assertTrue(sheet()!!.nodes.any { kotlin.math.abs(it.position.x - 2500.0) < 1e-6 && it.position.z == 1200.0 })
    }

    @Test fun offsetOnFlowFitNeedsNoAssumedFittingForGeometry() {
        compose.onNodeWithTag("iso-pipe-settings").performClick()
        compose.onNodeWithTag("library-family-flowfit").performClick()
        compose.onNodeWithTag("library-size-32-2.8").performClick()
        compose.onNodeWithTag("library-z-45.0").performScrollTo().assertTextContains("620.063.00.1", substring = true)
        compose.onNodeWithTag("library-z-90.0").performScrollTo().assertTextContains("620.073.00.1", substring = true)
        shot("flowfit-elbows.png")
        compose.onNodeWithTag("library-use").performClick()
        compose.onNodeWithText("Offset", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("iso-offset-travel").assertIsDisplayed().assertTextContains("707.1", substring = true)
        compose.onNodeWithTag("iso-offset-add").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithTag("iso-offset-cut").assertDoesNotExist()
        shot("offset-flowfit-geometry.png")
        compose.onNodeWithTag("iso-offset-cuts").performClick()
        compose.onNodeWithTag("iso-offset-steel").assertDoesNotExist()
        compose.onNodeWithTag("iso-offset-z").assertTextContains("23")
        compose.onNodeWithTag("iso-offset-cut").assertTextContains("661.1", substring = true)
        compose.onNodeWithTag("iso-offset-z").performScrollTo().performTextReplacement("25,5")
        compose.onNodeWithTag("iso-offset-cut").assertTextContains("656.1", substring = true)
        device.pressBack()
        compose.onNodeWithTag("iso-offset-angle-90").performScrollTo().performClick()
        // Z is angle-specific. Return to the matching article instead of carrying a custom value across angles.
        compose.onNodeWithTag("iso-offset-z").assertTextContains("34")
        compose.onNodeWithTag("iso-offset-cut").assertTextContains("432", substring = true)
        compose.onNodeWithTag("iso-offset-geometry").performScrollTo().performClick()
        compose.onNodeWithTag("iso-offset-travel").assertTextContains("500 mm")
        compose.onNodeWithTag("iso-offset-add").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 3 }
        val inserted = requireNotNull(sheet())
        assertTrue(inserted.pipes.all { it.spec.libraryFamilyId == "flowfit" && it.spec.nominalDiameter == null })
        assertTrue(inserted.nodes.any { it.position == IsoPoint(600.0, 0.0, 500.0) })
    }

    @Test fun fingerRunWorksAlongTheVisibleAxes() {
        compose.onNodeWithTag("isometric-canvas").performTouchInput {
            swipe(center, center + Offset(width * .3f, -width * .1732f), 500)
        }
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 1 }
        assertTrue(sheet()!!.nodes.last().position.x > sheet()!!.nodes.first().position.x)
        assertEquals(0.0, sheet()!!.nodes.last().position.z, 0.0)
        shot("workbench-finger.png")
    }

    private fun stored(): PlanProject? = runBlocking {
        val id = context.getSharedPreferences("planruler-ui-state", 0).getString("project_id", null) ?: return@runBlocking null
        (repository.load(ProjectId(id)) as? ProjectResult.Ok)?.value
    }
    private fun sheet() = stored()?.isometrics?.singleOrNull()
    private fun shot(name: String) {
        compose.waitForIdle()
        device.waitForIdle()
        device.takeScreenshot(File(context.getExternalFilesDir(null), name))
    }
}
