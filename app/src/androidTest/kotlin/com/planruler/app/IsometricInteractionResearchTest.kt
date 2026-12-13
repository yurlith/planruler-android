package com.planruler.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.planruler.designsystem.PlanRulerTestTags as Tags
import com.planruler.model.IsoPoint
import com.planruler.model.IsometricSheet
import com.planruler.model.ProjectId
import com.planruler.model.ViewportState
import com.planruler.project.api.ProjectResult
import com.planruler.project.local.FileProjectRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/** End-to-end gestures on a new sheet. Geometry is read back from disk, never injected. */
class IsometricInteractionResearchTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val repository get() = FileProjectRepository(context.filesDir.resolve("projects"))
    private val canvas get() = compose.onNodeWithTag("isometric-canvas")

    @Before fun newDrawing() {
        bringPlanRulerToForeground()
        // Leave the previous project before recreation, including any active chain or selection.
        repeat(5) {
            when {
                compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() -> {
                    device.pressBack()
                    compose.waitForIdle()
                }
                compose.onAllNodesWithTag(Tags.WorkspaceBack).fetchSemanticsNodes().isNotEmpty() ->
                    compose.onNodeWithTag(Tags.WorkspaceBack).performClick()
            }
        }
        context.getSharedPreferences("planruler-ui-state", 0).edit().clear().commit()
        context.getSharedPreferences("planruler-settings", 0).edit().clear().putString("language", "ENGLISH").commit()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("new-isometric").performScrollTo().performClick()
        compose.waitUntil(10_000) { saved() != null }
        canvas.assertIsDisplayed()
    }

    @Test fun panToolPreservesTheChosenStartAndTypedPreviewCommitsOnce() {
        add(1)
        val before = add(2)
        val first = before.pipes.first()
        compose.onNodeWithTag("iso-finish-run").performClick()
        val view = fitDrawing(before)
        // Midpoint of the first run, deliberately away from the last pipe on this sheet.
        tapModel(IsoPoint(500.0, 0.0, 0.0), view)
        compose.onNodeWithTag("iso-continue-to").assertIsDisplayed()
        compose.onNodeWithTag("iso-continue-from").assertIsDisplayed()
        shot("interaction-selected-ends.png")
        compose.onNodeWithTag("iso-continue-from").performClick()
        compose.onNodeWithTag("iso-pan").performClick()
        panOnBlankPaper(view.centerX)
        compose.onNodeWithTag("iso-pan").performClick()

        compose.onNodeWithTag("iso-direction-UP").performClick()
        compose.onNodeWithTag("iso-run-length").performTextReplacement("400")
        compose.onNodeWithTag("iso-run-preview").assertIsDisplayed()
            .assert(hasText("400", substring = true) or hasContentDescription("400", substring = true))
        shot("interaction-preview.png")
        assertEquals("The preview must not edit the project", before.pipes, saved()!!.pipes)
        val after = add(3)
        val extension = after.pipes.last()
        assertEquals(first.from, extension.from)
        assertEquals(IsoPoint(0.0, 0.0, 400.0), after.nodes.single { it.id == extension.to }.position)
        assertEquals(before.nodes.size + 1, after.nodes.size)
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.waitUntil(10_000) { saved()?.pipes == before.pipes }
        assertEquals(before.nodes, saved()!!.nodes)
    }

    @Test fun replaceLengthKeepsBAndItsConnectedPipeInPlace() {
        val first = add(1).pipes.single()
        compose.onNodeWithTag("iso-direction-UP").performClick()
        val before = add(2)
        compose.onNodeWithTag("iso-finish-run").performClick()
        tapModel(IsoPoint(500.0, 0.0, 0.0), fitDrawing(before))
        compose.onNodeWithTag("iso-edit-length").performClick()
        compose.onNodeWithTag("iso-fixed-B").performClick()
        compose.onNodeWithTag("iso-edit-mm").performTextReplacement("-300")
        compose.onNodeWithText("Apply").assertIsNotEnabled()
        compose.onNodeWithTag("iso-edit-mm").performTextReplacement("800,5")
        compose.onNodeWithTag("iso-edit-mm").performImeAction()
        shot("interaction-keep-b.png")
        compose.onNodeWithText("Apply").performClick()
        compose.waitUntil(10_000) { saved()?.nodes?.any { it.id == first.from && it.position.x == 199.5 } == true }
        val after = saved()!!
        assertEquals(before.nodes.filterNot { it.id == first.from }, after.nodes.filterNot { it.id == first.from })
        assertEquals(before.pipes, after.pipes)
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.waitUntil(10_000) { saved()?.nodes == before.nodes }
    }

    @Test fun dragAwayFromActiveEndMovesPaperWithoutCreatingAnotherPipe() {
        canvas.performTouchInput {
            val delta = Offset(width * .2f, -width * .11547f)
            swipe(center - delta, center + delta, 500)
        }
        val first = awaitCount(1)
        val pipe = first.pipes.single()
        compose.onNodeWithTag("iso-finish-run").performClick()
        val view = fitDrawing(first)
        canvas.performTouchInput { click(center) }
        compose.onNodeWithTag("iso-continue-to").assertIsDisplayed().performClick()
        // Neither a tap on Hand nor a request for a new run precedes this gesture.
        panOnBlankPaper(view.centerX)
        val moved = saved()!!
        assertEquals(first.pipes, moved.pipes)
        assertEquals(first.nodes, moved.nodes)
        compose.onNodeWithTag("iso-direction-UP").performClick()
        val after = add(2)
        assertEquals(pipe.to, after.pipes.last().from)
        assertEquals(3, after.nodes.size)
    }

    @Test fun tapReachableOpenEndClosesTheNetworkWithoutCreatingADuplicateNode() {
        add(1)
        compose.onNodeWithTag("iso-direction-UP").performClick()
        add(2)
        compose.onNodeWithTag("iso-direction-WEST").performClick()
        val open = add(3)
        assertEquals(4, open.nodes.size)
        val start = open.pipes.first().from
        val end = open.pipes.last().to
        val view = fitDrawing(open)
        tapModel(open.nodes.single { it.id == start }.position, view)
        val closed = awaitCount(4)
        assertEquals(end, closed.pipes.last().from)
        assertEquals(start, closed.pipes.last().to)
        assertEquals(open.nodes, closed.nodes)
        assertTrue(closed.nodes.all { node ->
            closed.pipes.count { it.from == node.id || it.to == node.id } == 2
        })
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(closed.pipes, saved()!!.pipes)
        shot("interaction-closed.png")
    }

    private fun panOnBlankPaper(originalCenterX: Double) {
        canvas.performTouchInput {
            swipe(Offset(width * .12f, height * .18f), Offset(width * .31f, height * .18f), 350)
        }
        compose.waitUntil(10_000) {
            saved()?.viewport?.let { abs(it.centerX - originalCenterX) * it.zoom > 10.0 } == true
        }
    }

    private fun fitDrawing(sheet: IsometricSheet): ViewportState {
        compose.onNodeWithContentDescription("Fit all").performClick()
        // Wait for the fitted viewport to be saved before converting model points to taps.
        val xs = sheet.nodes.map { (it.position.x - it.position.y) * sqrt(3.0) / 2 }
        val ys = sheet.nodes.map { -(it.position.x + it.position.y) / 2 - it.position.z }
        compose.waitUntil(10_000) {
            saved()?.viewport?.let { view ->
                abs(view.centerX - (xs.min() + xs.max()) / 2) < .01 &&
                    abs(view.centerY - (ys.min() + ys.max()) / 2) < .01
            } == true
        }
        return saved()!!.viewport!!
    }

    private fun tapModel(point: IsoPoint, view: ViewportState) = canvas.performTouchInput {
        val x = (point.x - point.y) * sqrt(3.0) / 2
        val y = -(point.x + point.y) / 2 - point.z
        click(center + Offset(((x - view.centerX) * view.zoom).toFloat(), ((y - view.centerY) * view.zoom).toFloat()))
    }

    private fun add(count: Int): IsometricSheet {
        compose.onNodeWithTag("iso-add-run").assertIsDisplayed().performClick()
        return awaitCount(count)
    }

    private fun awaitCount(count: Int): IsometricSheet {
        compose.waitUntil(10_000) { saved()?.pipes?.size == count }
        return saved()!!
    }

    private fun saved(): IsometricSheet? = runBlocking {
        val id = context.getSharedPreferences("planruler-ui-state", 0).getString("project_id", null) ?: return@runBlocking null
        (repository.load(ProjectId(id)) as? ProjectResult.Ok)?.value?.isometrics?.singleOrNull()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        device.waitForIdle()
        device.takeScreenshot(File(context.getExternalFilesDir(null), name))
    }
}
