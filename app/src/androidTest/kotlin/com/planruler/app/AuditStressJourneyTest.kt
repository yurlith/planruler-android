package com.planruler.app

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.planruler.designsystem.PlanRulerTestTags as Tags
import com.planruler.engine.api.EngineResult
import com.planruler.engine.default.DefaultMeasurementEngine
import com.planruler.model.*
import com.planruler.project.api.ProjectResult
import com.planruler.project.local.FileProjectRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Dedicated emulator only. Fixtures are seeded; editing and navigation use real UI input. */
class AuditStressJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val repository get() = FileProjectRepository(context.filesDir.resolve("projects"))

    @Before fun home() {
        bringPlanRulerToForeground()
        repeat(4) {
            if (compose.onAllNodesWithTag(Tags.WorkspaceBack).fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag(Tags.WorkspaceBack).performClick()
            } else if (compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty()) {
                device.pressBack(); compose.waitForIdle()
            }
        }
        context.getSharedPreferences("planruler-ui-state", 0).edit().clear().commit()
        context.getSharedPreferences("planruler-settings", 0).edit().clear()
            .putString("language", "ENGLISH").putString("snap_mode", "OFF").commit()
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
    }

    @Test fun photoReferenceProducesFourMetresForHalfAnEightMetreReference() {
        val project = photoProject(0, calibrated = false)
        open(project)
        compose.onNodeWithTag(Tags.IndicatorScale).performClick()
        compose.onNodeWithText("By a known distance").performClick()
        tap(.25f, .4f); tap(.75f, .4f)
        compose.onNodeWithText("Known length").performTextReplacement("0")
        compose.onNodeWithTag(Tags.CalibrationApply).assertIsNotEnabled()
        compose.onNodeWithText("Known length").performTextReplacement("8,0")
        compose.onNodeWithTag(Tags.CalibrationApply).performScrollTo().performClick()
        compose.onNodeWithText("Skip check").performScrollTo().performClick()
        compose.onNodeWithTag(Tags.tool("DISTANCE")).performClick()
        tap(.25f, .6f); tap(.5f, .6f)
        compose.waitUntil(10_000) { stored(project.id).measurements.size == 1 }
        val saved = stored(project.id)
        val engine = DefaultMeasurementEngine()
        engine.restore(saved.calibration, saved.displayUnit, saved.measurements)
        val metres = ((engine.evaluate(saved.measurements.single()) as EngineResult.Ok).value as MeasureValue.Length).meters
        assertEquals("Half of the 8 m reference must measure 4 m", 4.0, metres, .02)
        shot("audit-photo-calibrated.png")
        compose.activityRule.scenario.recreate()
        awaitCanvas()
        assertEquals(saved.calibration, stored(project.id).calibration)
        assertEquals(saved.measurements, stored(project.id).measurements)
        device.pressBack()
        compose.onNodeWithTag(Tags.navigation("HOME")).assertIsDisplayed()
        record("photo_half_reference_m=$metres")
    }

    @Test fun twoThousandVisibleMeasurementsSurvivePanZoomAndReopen() {
        val project = photoProject(2_000)
        val started = SystemClock.elapsedRealtime()
        open(project)
        compose.waitForIdle()
        val openMs = SystemClock.elapsedRealtime() - started
        compose.onNodeWithTag(Tags.tool("NAVIGATE")).performClick()
        val times = mutableListOf<Long>()
        repeat(12) { i ->
            val begin = SystemClock.elapsedRealtime()
            compose.onNodeWithTag(Tags.WorkspaceCanvas).performTouchInput {
                val dx = if (i % 2 == 0) width * .08f else -width * .08f
                swipe(center, center + Offset(dx, 20f), 250)
            }
            compose.waitForIdle()
            times += SystemClock.elapsedRealtime() - begin
        }
        compose.onNodeWithTag(Tags.WorkspaceCanvas).performTouchInput {
            pinch(center - Offset(60f, 0f), center + Offset(60f, 0f), center - Offset(100f, 0f), center + Offset(100f, 0f), 400)
        }
        compose.waitForIdle()
        shot("audit-2000-measurements.png")
        compose.activityRule.scenario.recreate(); awaitCanvas()
        assertEquals(project.measurements, stored(project.id).measurements)
        val engine = DefaultMeasurementEngine()
        engine.restore(project.calibration, project.displayUnit, project.measurements)
        val total = project.measurements.sumOf { ((engine.evaluate(it) as EngineResult.Ok).value as MeasureValue.Length).meters }
        assertEquals(2_000 * .5, total, 1e-6)
        val sorted = times.sorted()
        record("measurements=2000 open_ms=$openMs pan12_p50_ms=${sorted[6]} pan12_max_ms=${sorted.last()} total_m=$total")
        assertTrue("Opening a 2,000-measurement plan took ${openMs}ms", openMs < 15_000)
        assertTrue("A 250 ms pan took ${sorted.last()}ms including UI settling", sorted.last() < 3_000)
    }

    @Test fun twoHundredIsometricPipesRemainNavigableAndSaved() {
        val nodes = (0 until 200).flatMap { i ->
            val x = (i % 10) * 1800.0; val y = (i / 10) * 1800.0
            listOf(IsoNode(IsoNodeId("a$i"), IsoPoint(x, y, 0.0)), IsoNode(IsoNodeId("b$i"), IsoPoint(x + 1000, y, 0.0)))
        }
        val sheet = IsometricSheet(IsometricSheetId("stress"), "200 pipes", nodes = nodes,
            pipes = List(200) { i -> IsoPipe(IsoPipeId("p$i"), IsoNodeId("a$i"), IsoNodeId("b$i")) },
            createdAtEpochMs = 1, modifiedAtEpochMs = 1)
        val project = photoProject(0).copy(isometrics = listOf(sheet), activeIsometricId = sheet.id)
        open(project)
        val start = SystemClock.elapsedRealtime()
        compose.onNodeWithContentDescription("Project menu").performClick()
        compose.onNodeWithText("Isometric").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        val opened = SystemClock.elapsedRealtime() - start
        compose.onNodeWithContentDescription("Pan paper").performClick()
        val times = mutableListOf<Long>()
        repeat(8) { i ->
            val begin = SystemClock.elapsedRealtime()
            compose.onNodeWithTag("isometric-canvas").performTouchInput { swipe(center, center + Offset(if (i % 2 == 0) 60f else -60f, 0f), 250) }
            compose.waitForIdle(); times += SystemClock.elapsedRealtime() - begin
        }
        shot("audit-200-pipes.png")
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(sheet.pipes, stored(project.id).isometrics.single().pipes)
        assertEquals(sheet.nodes, stored(project.id).isometrics.single().nodes)
        record("isometric_pipes=200 open_ms=$opened pan8_max_ms=${times.max()}")
        assertTrue("Isometric open took ${opened}ms", opened < 15_000)
        assertTrue("Isometric pan took ${times.max()}ms", times.max() < 3_000)
    }

    @Test fun compactDrawingKeepsLengthActionsReachableWithKeyboardAndRotation() {
        compose.onNodeWithTag("new-isometric").performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() }
        shot("audit-compact-empty.png")
        val density = context.resources.displayMetrics.density
        val field = compose.onNodeWithTag("isometric-canvas").fetchSemanticsNode().boundsInRoot
        assertTrue("Drawing canvas is too short: ${field.height / density}dp", field.height / density >= 120)
        compose.onNodeWithTag("iso-run-length").performClick().performTextInput("-125")
        compose.onNodeWithTag("iso-run-length").assertTextContains("-125")
        compose.onNodeWithTag("iso-add-run").assertIsNotEnabled()
        compose.onNodeWithTag("iso-run-length").performTextReplacement("0")
        compose.onNodeWithTag("iso-add-run").assertIsNotEnabled()
        compose.onNodeWithTag("iso-run-length").performTextReplacement("1250")
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("iso-new-run").fetchSemanticsNodes().isEmpty() }
        val withKeyboard = compose.onNodeWithTag("isometric-canvas").fetchSemanticsNode().boundsInRoot
        assertTrue("Keyboard leaves no drawing preview: ${withKeyboard.height / density}dp", withKeyboard.height / density >= 64)
        shot("audit-compact-keyboard.png")
        compose.onNodeWithTag("iso-add-run").assertIsDisplayed().performClick()
        val id = ProjectId(context.getSharedPreferences("planruler-ui-state", 0).getString("project_id", null)!!)
        compose.waitUntil(10_000) { stored(id).isometrics.single().pipes.size == 1 }
        assertTrue(stored(id).isometrics.single().nodes.any { it.position.x == 1250.0 })
        try {
            device.setOrientationLeft(); compose.waitForIdle()
            compose.waitUntil(10_000) { context.resources.configuration.screenWidthDp > context.resources.configuration.screenHeightDp }
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("isometric-canvas").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("iso-run-length").assertIsDisplayed()
            compose.onNodeWithTag("iso-add-run").assertIsDisplayed()
            val rotated = compose.onNodeWithTag("isometric-canvas").fetchSemanticsNode().boundsInRoot
            assertTrue("Landscape leaves no drawing field: ${rotated.height / density}dp", rotated.height / density >= 96)
            assertEquals(1, stored(id).isometrics.single().pipes.size)
            compose.onNodeWithTag("iso-add-run").performClick()
            compose.waitUntil(10_000) { stored(id).isometrics.single().pipes.size == 2 }
            assertTrue(stored(id).isometrics.single().nodes.any { it.position.x == 2500.0 })
            shot("audit-compact-landscape.png")
        } finally { device.setOrientationNatural(); device.unfreezeRotation() }
    }

    private fun photoProject(count: Int, calibrated: Boolean = true): PlanProject {
        val photo = File(context.filesDir, "audit-plan-4096.png")
        if (!photo.exists()) {
            val bitmap = Bitmap.createBitmap(4096, 3072, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        return PlanProject(id = ProjectId("audit-${java.util.UUID.randomUUID()}"), name = "Audit $count",
            createdAtEpochMs = System.currentTimeMillis(), modifiedAtEpochMs = System.currentTimeMillis(), documentUri = Uri.fromFile(photo).toString(), mimeType = "image/png",
            pages = listOf(PageMetadata(0, 4096.0, 3072.0, PageMetadata.CoordinateUnit.IMAGE_PIXEL)),
            calibration = if (calibrated) Calibration.reference(100.0, 1.0, LengthUnit.METER) else null,
            measurements = List(count) { i ->
                val x = 50.0 + i % 50 * 80.0; val y = 50.0 + i / 50 * 70.0
                Measurement(MeasurementId("audit-$i"), MeasurementType.DISTANCE,
                    listOf(DocPoint(x, y), DocPoint(x + 30, y + 40)), createdAtEpochMs = i.toLong())
            })
    }
    private fun open(project: PlanProject) {
        runBlocking { assertTrue(repository.save(project) is ProjectResult.Ok) }
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag(Tags.navigation("PROJECTS")).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(Tags.project(project.id.value)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(Tags.project(project.id.value)).performClick(); awaitCanvas()
    }
    private fun awaitCanvas() = compose.waitUntil(15_000) { compose.onAllNodesWithTag(Tags.WorkspaceCanvas).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(x: Float, y: Float) = compose.onNodeWithTag(Tags.WorkspaceCanvas).performTouchInput { click(Offset(width * x, height * y)) }
    private fun stored(id: ProjectId) = runBlocking { (repository.load(id) as ProjectResult.Ok).value }
    private fun shot(name: String) { compose.waitForIdle(); device.waitForIdle(); device.takeScreenshot(File(context.getExternalFilesDir(null), name)) }
    private fun record(value: String) {
        println("PLANRULER_AUDIT $value")
        File(context.getExternalFilesDir(null), "audit-metrics.txt").appendText(value + "\n")
    }
}
