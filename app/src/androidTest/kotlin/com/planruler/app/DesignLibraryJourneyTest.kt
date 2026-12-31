package com.planruler.app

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

/** Only run on a dedicated disposable emulator; fixtures use the instrumented app's private data. */
class DesignLibraryJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    @Before fun reset() {
        context.getSharedPreferences("planruler-ui-state", 0).edit().clear().commit()
        context.getSharedPreferences("planruler-settings", 0).edit().clear().putString("language", "GERMAN").putString("theme", "LIGHT").commit()
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        shot("design-home.png")
        compose.onNodeWithTag("new-isometric").performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() }
    }
    @Test fun libraryDimensionsRemainPhysicalAndPersistWithDrawing() {
        compose.onNodeWithTag("iso-pipe-settings").performClick()
        compose.onNodeWithTag("library-family-pe-sole").assertIsDisplayed()
        shot("design-library.png")
        compose.onNodeWithTag("library-filter-BRINE").performClick()
        compose.onNodeWithTag("library-family-geberit-pe").assertDoesNotExist()
        compose.onNodeWithTag("library-family-pe-sole").performClick()
        compose.onNodeWithTag("library-use").assertIsEnabled()
        shot("design-sole.png")
        compose.onNodeWithTag("library-custom").performScrollTo().performClick()
        compose.onNodeWithTag("library-wall").performTextReplacement("20")
        compose.onNodeWithTag("library-use").assertIsNotEnabled()
        compose.onNodeWithTag("library-wall").performTextReplacement("3")
        device.pressBack()
        compose.onNodeWithTag("library-use").performClick()
        compose.onNodeWithTag("iso-add-run").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 1 }
        compose.onNodeWithTag("iso-direction-UP").performClick()
        compose.onNodeWithTag("iso-add-run").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 2 }
        shot("design-pipes.png")
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() }
        val spec = sheet()!!.pipes.first().spec
        assertEquals("pe-sole", spec.libraryFamilyId)
        assertNull(spec.nominalDiameter)
        assertEquals(32.0, spec.outsideDiameterMm!!, 0.0)
        assertEquals(3.0, spec.wallThicknessMm!!, 0.0)
    }
    @Test fun catalogSearchOffersReadyManufacturerDimensions() {
        compose.onNodeWithTag("iso-pipe-settings").performClick()
        compose.onNodeWithTag("library-search").performTextInput("Mapress")
        compose.onNodeWithTag("library-family-geberit-pe").assertDoesNotExist()
        compose.onNodeWithTag("library-family-mapress").performClick()
        compose.onNodeWithTag("library-use").assertIsEnabled()
        compose.onNodeWithTag("library-size-54-1.5").performScrollTo().performClick()
        shot("catalog-mapress-ready.png")
        compose.onNodeWithTag("library-use").performClick()
        compose.onNodeWithTag("iso-add-run").performClick()
        compose.waitUntil(10_000) { sheet()?.pipes?.size == 1 }
        assertEquals("mapress", sheet()!!.pipes.single().spec.libraryFamilyId)
        assertEquals(1.5, sheet()!!.pipes.single().spec.wallThicknessMm!!, 0.0)
        assertEquals("39008", sheet()!!.pipes.single().spec.catalogArticle)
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
