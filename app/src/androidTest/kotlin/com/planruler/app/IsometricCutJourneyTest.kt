package com.planruler.app

import androidx.compose.ui.test.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.planruler.designsystem.PlanRulerTestTags as Tags
import com.planruler.model.IsometricSheet
import com.planruler.model.ProjectId
import com.planruler.project.api.ProjectResult
import com.planruler.project.local.FileProjectRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Draw and change real catalogue fittings through the UI, then read back the saved project. */
class IsometricCutJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val repository get() = FileProjectRepository(context.filesDir.resolve("projects"))
    private fun node(tag: String) = compose.onNodeWithTag(tag)
    private fun tap(tag: String) = node(tag).performClick()
    private fun waitFor(tag: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
    private fun saved(): IsometricSheet? = runBlocking {
        val id = context.getSharedPreferences("planruler-ui-state", 0).getString("project_id", null) ?: return@runBlocking null
        (repository.load(ProjectId(id)) as? ProjectResult.Ok)?.value?.isometrics?.singleOrNull()
    }
    private fun shot(name: String) {
        compose.waitForIdle()
        device.waitForIdle()
        device.takeScreenshot(File(context.getExternalFilesDir(null), "$name.png"))
    }
    private fun start(language: String, draw: Boolean = true) {
        bringPlanRulerToForeground()
        repeat(5) {
            when {
                compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() -> {
                    device.pressBack()
                    compose.waitForIdle()
                }
                compose.onAllNodesWithTag(Tags.WorkspaceBack).fetchSemanticsNodes().isNotEmpty() -> tap(Tags.WorkspaceBack)
            }
        }
        context.getSharedPreferences("planruler-ui-state", 0).edit().clear().commit()
        context.getSharedPreferences("planruler-settings", 0).edit().clear()
            .putString("language", language).putString("theme", "LIGHT").commit()
        compose.activityRule.scenario.recreate()
        node("new-isometric").performScrollTo().performClick()
        waitFor("iso-add-run")
        if (!draw) return
        tap("iso-add-run")
        waitFor("iso-fitting-a")
    }
    private fun part(side: String, article: String, plan: Int? = null, detail: Boolean = false) {
        tap("iso-fitting-$side")
        waitFor("fitting-search")
        node("fitting-search").performTextReplacement(article)
        node("fitting-search").performImeAction()
        waitFor("fitting-pick-$article")
        if (detail) {
            tap("fitting-$article")
            node("fitting-apply").assertIsDisplayed().performClick()
        } else tap("fitting-pick-$article")
        if (plan != null) {
            waitFor("iso-placement-$plan")
            if (article == "80010.24") shot("ru-ports")
            node("iso-placement-$plan").performScrollTo().performClick()
        }
        compose.waitUntil(10_000) { saved()?.nodes?.any { it.fitting?.article == article } == true &&
            compose.onAllNodesWithTag("fitting-search").fetchSemanticsNodes().isEmpty() }
    }
    private fun cut(value: String) = node("iso-cut-value").assertIsDisplayed().assertTextContains(value)

    @Test fun millimetreStepsStayIndependentOfPaperAndTypedLength() {
        start("RUSSIAN", draw = false)
        node("iso-snap-step").assertTextContains("1 мм", substring = true)
        tap("iso-snap-step")
        tap("iso-step-500")
        compose.waitUntil(5_000) { saved()?.gridStepMm == 500.0 }
        node("iso-run-length").performTextReplacement("1237")
        tap("iso-add-run")
        waitFor("iso-cut-value")
        cut("1237 мм")
        tap("iso-snap-step")
        shot("ru-steps")
        tap("iso-step-1")
        compose.waitUntil(5_000) { saved()?.gridStepMm == 1.0 }
        part("a", "80049.24", 0)
        part("b", "80049.24")
        cut("1143 мм")
        shot("ru-1237")
        tap("iso-new-run")
        node("isometric-canvas").performTouchInput {
            val p = center + Offset(-width * .25f, height * .26f)
            swipe(p, p + Offset(width * .217f, -width * .1253f), 450)
        }
        compose.waitUntil(10_000) { saved()?.pipes?.size == 2 }
        val sheet = saved()!!
        val pipe = sheet.pipes.last()
        val x = sheet.nodes.single { it.id == pipe.to }.position.x -
            sheet.nodes.single { it.id == pipe.from }.position.x
        assertEquals(kotlin.math.round(x), x, 1e-6)
        org.junit.Assert.assertTrue("Stroke should not round to the display grid, x=$x", x > 0 && x % 10 != 0.0)
        shot("ru-mm-stroke")
    }

    @Test fun nussbaumFlangesThenTeeBranchRemovalAndRestore() {
        start("RUSSIAN")
        part("a", "80049.24", 0)
        cut("953 мм")
        part("b", "80049.24", detail = true)
        cut("906 мм")
        compose.onNodeWithTag("iso-z-a", useUnmergedTree = true).assertTextContains("Z 47 мм")
        compose.onNodeWithTag("iso-z-b", useUnmergedTree = true).assertTextContains("Z 47 мм")
        shot("ru-two-flanges")
        tap("iso-cut-value")
        node("iso-cut-formula").assertTextContains("1000 мм − 47 мм − 47 мм", substring = true)
        shot("ru-cut")
        device.pressBack()
        compose.waitForIdle()
        part("b", "80010.24", 1)
        cut("926 мм")
        shot("ru-tee")
        val sheet = requireNotNull(saved())
        assertEquals(22.0, sheet.pipes.single().spec.outsideDiameterMm)
        compose.activityRule.scenario.recreate()
        waitFor("iso-cut-value")
        cut("926 мм")
        assertEquals(sheet.nodes, saved()!!.nodes)
        tap("iso-cut-value")
        tap("iso-remove-b")
        cut("953 мм")
    }

    @Test fun flowFitTeeBranchAndReducer() {
        start("GERMAN")
        part("a", "620.121.00.1", 1)
        cut("975 mm")
        part("b", "620.031.00.1", 0)
        cut("956 mm")
        shot("de-flowfit")
        tap("iso-cut-value")
        node("iso-cut-formula").assertTextContains("1000 mm − 25 mm − 19 mm", substring = true)
        shot("de-flowfit-cut")
    }

    @Test fun mapressFlangeAndUnequalTee() {
        start("POLISH")
        part("a", "33734", 0)
        cut("956 mm")
        part("b", "31227")
        cut("940 mm")
        shot("pl-mapress")
    }
}
