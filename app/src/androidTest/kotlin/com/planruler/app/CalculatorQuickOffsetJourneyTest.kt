package com.planruler.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.planruler.model.ProjectId
import com.planruler.project.api.ProjectResult
import com.planruler.project.local.FileProjectRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import com.planruler.designsystem.PlanRulerTestTags as AppTags
import com.planruler.feature.pipecalculator.PipeCalculatorTags as Tags
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

/** The quick calculator should be usable without scrolling, a project or a fitting selection. */
class CalculatorQuickOffsetJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Before fun openCalculator() {
        bringPlanRulerToForeground()
        repeat(4) {
            when {
                compose.onAllNodesWithTag(AppTags.WorkspaceBack).fetchSemanticsNodes().isNotEmpty() ->
                    compose.onNodeWithTag(AppTags.WorkspaceBack).performClick()
                compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() -> {
                    device.pressBack()
                    compose.waitForIdle()
                }
            }
        }
        context.getSharedPreferences("planruler-ui-state", 0).edit().clear().commit()
        context.getSharedPreferences("planruler-settings", 0).edit().clear().putString("language", "ENGLISH").commit()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag(AppTags.navigation("WORKSHOP")).performClick()
        compose.onNodeWithTag(Tags.OffsetPage).assertIsDisplayed()
    }

    @Test fun offsetStartsWithAnExplicitWeldedExampleAndShowsEverySize() {
        compose.onNodeWithTag(Tags.OffsetSketch).assertIsDisplayed()
        compose.onNodeWithTag(Tags.OffsetHeight).assertIsDisplayed()
        compose.onNodeWithTag(Tags.offsetAngle("45")).assertIsDisplayed()
        compose.onNodeWithTag(Tags.OffsetTravel).assertDoesNotExist()
        compose.onNodeWithTag("quick-pipe-size").assertTextContains("DN 50", substring = true)
        compose.onNodeWithTag(Tags.OffsetElbows).assertTextContains("R76", substring = true)
        compose.onNodeWithTag(Tags.OffsetElbows).assertTextContains("gap 2 mm", substring = true)
        compose.onNodeWithTag(Tags.OffsetCutLength).assertIsDisplayed().assertTextEquals("640.1 mm")
        compose.onNodeWithTag("quick-fact-L").assertTextEquals("707.1 mm")
        compose.onNodeWithTag("quick-fact-X").assertTextEquals("500.0 mm")
        compose.onNodeWithTag("quick-fact-Z").assertTextEquals("31.5 mm")
        shot("quick-offset-45.png")
        compose.onNodeWithTag(Tags.offsetAngle("90")).assertIsDisplayed().performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals("344.0 mm")
        shot("quick-offset-90.png")
        compose.onNodeWithTag(Tags.OffsetHeight).performClick().performTextInput("750")
        compose.onNodeWithTag(Tags.OffsetHeight).performImeAction()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals("594.0 mm")
        compose.onNodeWithTag(Tags.WorkshopTab).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(Tags.InstallationList).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(Tags.OffsetTab).performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertIsDisplayed().assertTextEquals("594.0 mm")
        compose.onNodeWithTag(Tags.OffsetHeight).performTextReplacement("0")
        compose.onNodeWithTag(Tags.OffsetTravel).assertDoesNotExist()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertDoesNotExist()
        compose.onNodeWithText("Enter an offset greater than zero.").assertIsDisplayed()
    }

    @Test fun fittingAllowanceIsExplicitAndImpossibleCutsAreSuppressed() {
        compose.onNodeWithTag(Tags.OffsetElbows).performClick()
        compose.onNodeWithTag(Tags.OffsetWelded).performClick()
        compose.onNodeWithTag(Tags.offsetDn(50)).performScrollTo().performClick()
        compose.onNodeWithTag(Tags.OffsetConfirm).performScrollTo().performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertIsDisplayed().assertTextEquals("640.1 mm")
        shot("quick-offset-cut.png")
        compose.onNodeWithTag(Tags.offsetAngle("90")).performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals("344.0 mm")
        compose.onNodeWithTag(Tags.OffsetHeight).performTextReplacement("25")
        compose.onNodeWithTag(Tags.OffsetCutLength).assertDoesNotExist()
        compose.onNodeWithText("The offset is too small", substring = true).assertIsDisplayed()
    }

    @Test fun manualElbowTakeoutIsBoundToTheActualAngle() {
        fun enterTakeout(value: String) {
            compose.onNodeWithTag(Tags.OffsetTakeout).performScrollTo().performTextReplacement(value)
            compose.onNodeWithTag(Tags.OffsetTakeout).performImeAction()
        }
        fun confirm() {
            compose.onNodeWithTag(Tags.OffsetConfirm).performScrollTo().assertIsEnabled().performClick()
        }
        compose.onNodeWithTag(Tags.OffsetElbows).performClick()
        compose.onNodeWithTag(Tags.OffsetManual).performScrollTo().performClick()
        enterTakeout("40")
        confirm()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals("627.1 mm")
        compose.onNodeWithTag(Tags.offsetAngle("90")).performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertDoesNotExist()
        compose.onNodeWithTag(Tags.OffsetTravel).assertDoesNotExist()
        compose.onNodeWithTag("quick-specify-fitting").assertIsDisplayed().performClick()
        enterTakeout("0")
        compose.onNodeWithTag(Tags.OffsetConfirm).performScrollTo().assertIsNotEnabled()
        enterTakeout("50")
        confirm()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals("400.0 mm")
        compose.onNodeWithTag(Tags.OffsetModePicker).performClick()
        compose.onNodeWithTag(Tags.offsetMode("BY_ADVANCE")).performScrollTo().performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertDoesNotExist()
        compose.onNodeWithTag("quick-specify-fitting").assertIsDisplayed()
        compose.onNodeWithTag(Tags.OffsetTravel).assertDoesNotExist()
        compose.onNodeWithTag(Tags.OffsetElbows).performClick()
        enterTakeout("40")
        confirm()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals("863.4 mm")
        compose.onNodeWithTag(Tags.OffsetAdvance).performTextReplacement("500")
        compose.onNodeWithTag(Tags.OffsetCutLength).assertDoesNotExist()
        compose.onNodeWithTag("quick-specify-fitting").assertIsDisplayed()
        compose.onNodeWithTag(Tags.OffsetTravel).assertDoesNotExist()
    }

    @Test fun selectDiameterWithoutLeavingTheFormAndCarryItIntoTheDrawing() {
        context.getSharedPreferences("planruler-settings", 0).edit().putString("language", "RUSSIAN").commit()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("quick-pipe-system").assertIsDisplayed().performClick()
        compose.onNodeWithTag("quick-pipe-series-flowfit-0").performClick()
        compose.onNodeWithTag("quick-pipe-choose-32.0-2.8").performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals("661,1 мм")
        compose.onNodeWithTag("quick-pipe-plus").assertIsDisplayed().performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals("657,1 мм")
        shot("diameter-40.png")
        compose.onNodeWithTag(Tags.offsetAngle("90")).performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals("422,0 мм")
        compose.onNodeWithTag(Tags.OffsetHeight).assertTextContains("500")
        compose.onNodeWithTag(Tags.OffsetDetails).performClick()
        compose.onNodeWithTag(Tags.OffsetToDrawing).performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("iso-offset-pipe-size").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("iso-offset-pipe-size").assertTextContains("Ø40", substring = true)
        compose.onNodeWithTag("iso-offset-z").assertTextContains("39")
        compose.onNodeWithTag("iso-offset-pipe-minus").performClick()
        compose.onNodeWithTag("iso-offset-z").assertTextContains("34")
        compose.onNodeWithTag("iso-offset-cut").assertTextContains("432", substring = true)
        shot("diameter-iso.png")
        compose.onNodeWithTag("iso-fitting-details").performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("fitting-article").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("fitting-article").assertTextContains("620.073.00.1", substring = true)
        compose.onNodeWithTag("fitting-metric-Z").assertTextEquals("34 мм")
        compose.onNodeWithTag("fitting-detail-back").performClick()
        compose.onNodeWithTag("iso-offset-cut").assertTextContains("432", substring = true)
        compose.onNodeWithTag("iso-offset-pipe-size").performScrollTo()
        compose.onNodeWithTag("iso-offset-pipe-size").performClick()
        compose.onNodeWithTag("iso-offset-pipe-choose-40.0-3.0").performClick()
        compose.onNodeWithTag("iso-offset-z").assertTextContains("39")
        compose.onNodeWithTag("iso-offset-add").assertIsDisplayed().performClick()
        val repository = FileProjectRepository(context.filesDir.resolve("projects"))
        fun saved() = runBlocking {
            val id = context.getSharedPreferences("planruler-ui-state", 0).getString("project_id", null) ?: return@runBlocking null
            (repository.load(ProjectId(id)) as? ProjectResult.Ok)?.value?.isometrics?.singleOrNull()
        }
        compose.waitUntil(10_000) { saved()?.pipes?.size == 3 }
        assertTrue(saved()!!.pipes.all { it.spec.libraryFamilyId == "flowfit" &&
            it.spec.outsideDiameterMm == 40.0 && it.spec.wallThicknessMm == 3.0 && it.spec.catalogArticle != null })
    }

    @Test fun pexHasVerifiedNinetyAndKeepsOnlyAxesAtFortyFive() {
        compose.onNodeWithTag("quick-pipe-system").performClick()
        compose.onNodeWithTag("quick-pipe-series-pex-0").performScrollTo().performClick()
        compose.onNodeWithTag("quick-pipe-choose-16.0-2.2").performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertDoesNotExist()
        compose.onNodeWithTag(Tags.offsetAngle("90")).performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals("464.0 mm")
        compose.onNodeWithTag(Tags.offsetAngle("45")).performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertDoesNotExist()
        compose.onNodeWithTag(Tags.OffsetDetails).performClick()
        compose.onNodeWithTag(Tags.OffsetToDrawing).performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("iso-offset-pipe-size").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("iso-offset-pipe-size").assertTextContains("Ø16", substring = true)
        compose.onNodeWithTag("iso-offset-cut").assertDoesNotExist()
        compose.onNodeWithTag("iso-offset-travel").assertTextContains("707.1", substring = true)
        compose.onNodeWithTag("iso-offset-add").assertIsEnabled()
    }

    @Test fun threeLanguagesShowTheSameDimensionsAndLiveSizeSelector() {
        for ((language, name, expected) in listOf(
            Triple("RUSSIAN", "Система труб", "661,1 мм"),
            Triple("GERMAN", "Rohrsystem", "661.1 mm"),
            Triple("POLISH", "System rur", "661,1 mm"),
        )) {
            context.getSharedPreferences("planruler-settings", 0).edit().putString("language", language).commit()
            compose.activityRule.scenario.recreate()
            compose.onNodeWithTag(AppTags.navigation("HOME")).performClick()
            compose.onNodeWithTag("quick-pipe-offset").performScrollTo().performClick()
            compose.onNodeWithTag("quick-pipe-system").performClick()
            compose.onNodeWithText(name).assertIsDisplayed()
            if (language == "RUSSIAN") shot("diameter-systems.png")
            compose.onNodeWithTag("quick-pipe-series-flowfit-0").performClick()
            if (language == "RUSSIAN") shot("diameter-sizes.png")
            compose.onNodeWithTag("quick-pipe-choose-32.0-2.8").performClick()
            compose.onNodeWithTag(Tags.OffsetCutLength).assertIsDisplayed().assertTextEquals(expected)
            compose.onNodeWithTag(Tags.OffsetElbows).assertTextContains("620.063.00.1", substring = true)
            shot("diameter-$language.png")
            compose.onNodeWithTag("quick-pipe-minus").performClick()
            compose.onNodeWithTag("quick-pipe-plus").performClick()
            compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals(expected)
            compose.activityRule.scenario.recreate()
            compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals(expected)
        }
    }

    @Test fun rollingCalculationOpensOneEditableOffsetAndCommitsAllThreeAxesOnce() {
        compose.onNodeWithTag(Tags.OffsetModePicker).performClick()
        compose.onNodeWithTag(Tags.offsetMode("ROLLING")).performScrollTo().performClick()
        compose.onNodeWithTag(Tags.OffsetHeight).performTextReplacement("300")
        compose.onNodeWithTag(Tags.OffsetSecond).performTextReplacement("400")
        compose.onNodeWithTag(Tags.OffsetSecond).performImeAction()
        // The IME changes the position of the entire settings row while the window resizes.
        device.waitForIdle()
        compose.onNodeWithTag(Tags.OffsetElbows).assertIsDisplayed().performClick()
        compose.onNodeWithTag(Tags.OffsetWelded).performClick()
        compose.onNodeWithTag(Tags.offsetDn(50)).performScrollTo().performClick()
        compose.onNodeWithTag(Tags.OffsetConfirm).performScrollTo().performClick()
        compose.onNodeWithTag(Tags.OffsetCutLength).assertTextEquals("640.1 mm")
        compose.onNodeWithTag(Tags.OffsetDetails).performClick()
        compose.onNodeWithTag(Tags.OffsetToDrawing).performScrollTo().performClick()
        fun awaitSheet() {
            compose.waitUntil(15_000) { compose.onAllNodesWithTag("iso-offset-roll").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("iso-offset-height").assertTextContains("300")
            compose.onNodeWithTag("iso-offset-roll").assertTextContains("400")
            compose.onNodeWithTag("iso-offset-cut").assertTextEquals("640.1 mm")
        }
        awaitSheet()
        compose.activityRule.scenario.recreate()
        awaitSheet()
        shot("transfer-rolling.png")
        compose.onNodeWithTag("iso-offset-add").assertIsDisplayed().performClick()
        val repository = FileProjectRepository(context.filesDir.resolve("projects"))
        fun saved() = runBlocking {
            val id = context.getSharedPreferences("planruler-ui-state", 0).getString("project_id", null)
                ?: return@runBlocking null
            (repository.load(ProjectId(id)) as? ProjectResult.Ok)?.value?.isometrics?.singleOrNull()
        }
        compose.waitUntil(10_000) { saved()?.pipes?.size == 3 }
        val sheet = saved()!!
        assertTrue(sheet.pipes.all { it.spec.nominalDiameter == 50 && it.spec.libraryFamilyId == "steel" })
        val middle = sheet.pipes[1]
        val a = sheet.nodes.single { it.id == middle.from }.position
        val b = sheet.nodes.single { it.id == middle.to }.position
        assertEquals(500.0, b.x - a.x, 1e-6)
        assertEquals(400.0, b.y - a.y, 1e-6)
        assertEquals(300.0, b.z - a.z, 1e-6)
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("iso-offset-add").assertDoesNotExist()
        assertEquals(sheet.pipes, saved()!!.pipes)
        shot("transfer-drawing.png")
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        device.waitForIdle()
        device.takeScreenshot(File(context.getExternalFilesDir(null), name))
    }
}
