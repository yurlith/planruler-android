package com.planruler.app

import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.planruler.designsystem.PlanRulerTestTags
import com.planruler.model.DocPoint
import com.planruler.model.PageMetadata
import com.planruler.model.PlanProject
import com.planruler.model.ProjectId
import com.planruler.model.ViewportState
import com.planruler.project.api.ProjectResult
import com.planruler.testing.pdf.HostPdf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * A 1:50 plan with known dimensions, measured through the real screen: PDF, calibration
 * sheet, finger drag, magnifier. Plans come from fixtures/make_scale_plans.py; points are
 * real metres from the building's lower left corner.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [34],
    qualifiers = "w393dp-h851dp-xxhdpi",
    shadows = [HostPdfRenderer::class, HostPdfPage::class],
)
class PlanScaleScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private class Plan(val file: String, val widthMm: Double, val heightMm: Double) {
        private val shrink = minOf(widthMm / 841.0, heightMm / 594.0)

        fun point(x: Double, y: Double): DocPoint {
            val left = (widthMm - 841.0 * shrink) / 2 + (120.0 + x * 20.0) * shrink
            val bottom = (heightMm - 594.0 * shrink) / 2 + (100.0 + y * 20.0) * shrink
            return DocPoint(left * 72.0 / 25.4, (heightMm - bottom) * 72.0 / 25.4)
        }
    }

    private val a1 = Plan("plan-1-50-a1.pdf", 841.0, 594.0)
    private val a3 = Plan("plan-1-50-a1-shrunk-to-a3.pdf", 420.0, 297.0)
    private lateinit var viewport: ViewportState

    @Test
    fun a1HorizontalDimension() {
        open(a1, a1.point(7.5, 4.0), zoom = 2.0)
        shot("scale-01-a1-open")
        applyRatio50("scale-02-a1-ratio")
        tapText("Пропустить проверку")
        measure(a1.point(5.0, 4.0), a1.point(10.0, 4.0), "scale-03-a1-horizontal")
        assertEquals(5.0, lastMeters(), 0.005)
    }

    @Test
    fun a1VerticalDimension() {
        open(a1, a1.point(12.0, 4.0), zoom = 2.0)
        applyRatio50()
        tapText("Пропустить проверку")
        measure(a1.point(12.0, 6.0), a1.point(12.0, 2.0), "scale-04-a1-vertical")
        assertEquals(4.0, lastMeters(), 0.005)
    }

    @Test
    fun a1DiagonalDimension() {
        open(a1, a1.point(17.5, 4.0), zoom = 2.0)
        applyRatio50()
        tapText("Пропустить проверку")
        measure(a1.point(16.0, 2.0), a1.point(19.0, 6.0), "scale-05-a1-diagonal")
        assertEquals(5.0, lastMeters(), 0.005)
    }

    /** The finger is close to the top of the plan area, so the magnifier has no room above. */
    @Test
    fun magnifierNearTheTopKeepsTheLineVisible() {
        open(a1, a1.point(7.5, -3.0), zoom = 2.0)
        applyRatio50()
        tapText("Пропустить проверку")
        measure(a1.point(5.0, 4.0), a1.point(10.0, 4.0), "scale-06-a1-top-edge")
        assertEquals(5.0, lastMeters(), 0.005)
    }

    /** Printed as 1:50 but shrunk from A1 to A3: only a known dimension gives true lengths. */
    @Test
    fun a3ShrunkSheetIsCorrectedByKnownDimension() {
        open(a3, a3.point(7.5, 4.0), zoom = 4.0)
        applyRatio50("scale-07-a3-ratio")
        tapText("Выбрать контрольный отрезок")
        canvas().performTouchInput { click(screen(a3.point(5.0, 4.0))) }
        settle()
        canvas().performTouchInput { click(screen(a3.point(10.0, 4.0))) }
        waitForText("Ожидаемая длина")
        compose.onNode(hasSetTextAction() and hasText("Ожидаемая длина")).performTextInput("5")
        settle()
        shot("scale-08-a3-known-dimension")
        tapText("Исправить масштаб по этому размеру")
        measure(a3.point(5.0, 4.0), a3.point(10.0, 4.0), "scale-09-a3-corrected")
        assertEquals(5.0, lastMeters(), 0.005)
    }

    /** What the user gets on the shrunk sheet when the printed ratio is trusted: half the size. */
    @Test
    fun a3ShrunkSheetTrustingThePrintedRatioHalvesLengths() {
        open(a3, a3.point(7.5, 4.0), zoom = 4.0)
        applyRatio50()
        tapText("Пропустить проверку")
        measure(a3.point(5.0, 4.0), a3.point(10.0, 4.0), "scale-10-a3-printed-ratio")
        assertEquals(2.497, lastMeters(), 0.005)
    }

    @Test
    fun calibrationSegmentIsDrawnInTheMagnifier() {
        open(a1, a1.point(7.5, 4.0), zoom = 2.0)
        compose.onNode(hasTestTag(PlanRulerTestTags.IndicatorScale)).performClick()
        tapText("По известному расстоянию")
        drag(a1.point(5.0, 4.0), a1.point(10.0, 4.0), "scale-11-a1-calibrate-by-length")
        waitForText("Известная длина")
        compose.onNode(hasSetTextAction() and hasText("Известная длина", substring = true)).performTextInput("5")
        compose.onNode(hasTestTag(PlanRulerTestTags.CalibrationApply)).performScrollTo().performClick()
        tapText("Пропустить проверку")
        measure(a1.point(5.0, 4.0), a1.point(10.0, 4.0), "scale-12-a1-by-length")
        assertEquals(5.0, lastMeters(), 0.005)
    }

    /** A message may cover the plan, never the buttons under it: real taps must reach them. */
    @Test
    fun messageLeavesTheTemplateButtonFree() {
        open(a1, a1.point(7.5, 4.0), zoom = 2.0)
        applyRatio50()
        tapText("Пропустить проверку")
        pickDistance()
        assertClear("Калибровка сохранена", "Без шаблона", "message-01-template-bar")
        tapText("Без шаблона")
        assertTrue(exists(hasText("Шаблоны работ")))
    }

    @Test
    fun messageLeavesTheSelectionButtonsFree() {
        open(a1, a1.point(7.5, 4.0), zoom = 2.0)
        applyRatio50()
        tapText("Пропустить проверку")
        measure(a1.point(5.0, 4.0), a1.point(10.0, 4.0), "message-02-measured")
        compose.onNode(hasTestTag(PlanRulerTestTags.tool("SELECT"))).performClick()
        settle()
        canvas().performTouchInput { click(screen(a1.point(6.0, 4.0))) }
        waitForText("Свойства")
        // Calibrating again keeps the selection and shows the message over it.
        applyRatio50()
        tapText("Пропустить проверку")
        assertClear("Калибровка сохранена", "Свойства", "message-03-selection-bar")
        tapText("Свойства")
        assertTrue(exists(hasText("Название") and hasSetTextAction()))
    }

    private fun assertClear(message: String, button: String, name: String) {
        waitForText(message)
        shot(name)
        val above = compose.onNode(hasText(message)).fetchSemanticsNode().boundsInRoot
        val below = compose.onNode(hasText(button)).fetchSemanticsNode().boundsInRoot
        assertTrue("\"$message\" $above covers \"$button\" $below", above.bottom <= below.top)
    }

    private val app get() = ApplicationProvider.getApplicationContext<PlanRulerApp>()
    private val projectId = ProjectId("scale-plan")

    private fun open(plan: Plan, center: DocPoint, zoom: Double) {
        viewport = ViewportState(zoom, center.x, center.y)
        val pdf = app.cacheDir.resolve(plan.file)
        requireNotNull(javaClass.getResourceAsStream("/plans/${plan.file}")).use { input ->
            pdf.outputStream().use(input::copyTo)
        }
        // The first page PDFBox draws indexes the host's fonts, which takes seconds.
        HostPdf(pdf.readBytes()).use { it.render(0, 8, 8, floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)) }
        app.getSharedPreferences("planruler-settings", 0).edit().clear()
            .putString("language", "RUSSIAN")
            .putStringSet("coach_seen", setOf("coach-zoom", "coach-calibration"))
            .commit()
        val project = PlanProject(
            id = projectId,
            name = plan.file,
            createdAtEpochMs = 1,
            modifiedAtEpochMs = 1,
            documentUri = android.net.Uri.fromFile(pdf).toString(),
            mimeType = "application/pdf",
            pages = listOf(
                PageMetadata(
                    0,
                    plan.widthMm * 72 / 25.4,
                    plan.heightMm * 72 / 25.4,
                    PageMetadata.CoordinateUnit.PDF_POINT,
                ),
            ),
            viewport = viewport,
        )
        runBlocking { assertTrue(app.graph.projects.save(project) is ProjectResult.Ok) }
        app.getSharedPreferences("planruler-ui-state", 0).edit().clear()
            .putString("project_id", projectId.value)
            .commit()
        compose.activityRule.scenario.recreate()
        settle { exists(hasTestTag(PlanRulerTestTags.WorkspaceCanvas)) }
        settle()
    }

    private fun applyRatio50(name: String? = null) {
        compose.onNode(hasTestTag(PlanRulerTestTags.IndicatorScale)).performClick()
        tapText("По масштабу чертежа")
        waitForText("1:50")
        name?.let(::shot)
        compose.onNode(hasTestTag(PlanRulerTestTags.CalibrationApply)).performScrollTo().performClick()
        settle()
    }

    private fun pickDistance() {
        // Tapping the tool that is already active opens its settings instead.
        val distance = hasTestTag(PlanRulerTestTags.tool("DISTANCE"))
        val active = SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription)
        if (!exists(distance and active)) compose.onNode(distance).performClick()
        settle()
    }

    private fun measure(from: DocPoint, to: DocPoint, name: String) {
        settle { !exists(hasTestTag(PlanRulerTestTags.CalibrationSheet)) }
        pickDistance()
        drag(from, to, "$name-magnifier")
        settle { stored()?.measurements?.isNotEmpty() == true }
        shot(name)
    }

    private fun drag(from: DocPoint, to: DocPoint, name: String) {
        val start = screen(from)
        val end = screen(to)
        canvas().performTouchInput {
            down(start)
            repeat(8) { step -> moveTo(start + (end - start) * ((step + 1) / 8f)) }
        }
        settle()
        shot(name)
        canvas().performTouchInput { up() }
        settle()
    }

    private fun stored(): PlanProject? = runBlocking {
        (app.graph.projects.load(projectId) as? ProjectResult.Ok)?.value
    }

    private fun lastMeters(): Double {
        val project = requireNotNull(stored())
        val points = project.measurements.last().points
        return points[0].distanceTo(points[1]) * requireNotNull(project.calibration).metersPerDocumentUnit
    }

    private fun canvas() = compose.onNode(hasTestTag(PlanRulerTestTags.WorkspaceCanvas))

    private fun screen(point: DocPoint): Offset {
        val size = canvas().fetchSemanticsNode().size
        return Offset(
            (size.width / 2.0 + (point.x - viewport.centerX) * viewport.zoom).toFloat(),
            (size.height / 2.0 + (point.y - viewport.centerY) * viewport.zoom).toFloat(),
        )
    }

    private fun exists(matcher: SemanticsMatcher) =
        compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun waitForText(value: String) = settle { exists(hasText(value, substring = true)) }

    private fun tapText(value: String) {
        waitForText(value)
        compose.onAllNodes(hasText(value)).onFirst().performScrollToIfPossible().performClick()
        settle()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performScrollToIfPossible() =
        apply { runCatching { performScrollTo() } }

    /** Background work posts back to the main looper, whose clock only moves by hand here. */
    private fun settle(condition: () -> Boolean = { true }) {
        val looper = shadowOf(Looper.getMainLooper())
        fun step() {
            Thread.sleep(20)
            looper.idleFor(Duration.ofMillis(32))
            compose.mainClock.advanceTimeBy(32)
        }
        val deadline = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < deadline && !runCatching(condition).getOrDefault(false)) step()
        repeat(20) { step() }
    }

    /** The topmost window: the plan, or the sheet over it. */
    private fun shot(name: String) {
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$name.png")
    }
}
