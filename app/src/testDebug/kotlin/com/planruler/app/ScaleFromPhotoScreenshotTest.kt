package com.planruler.app

import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.planruler.designsystem.PlanRulerTestTags
import com.planruler.model.PageMetadata
import com.planruler.model.PlanProject
import com.planruler.model.ProjectId
import com.planruler.project.api.ProjectResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Photos of plans with known geometry, from the photo dialog to the calibrated copy. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-xxhdpi")
class ScaleFromPhotoScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<PlanRulerApp>()

    @Test
    fun homeOffersToPhotographAPlan() {
        prepare(null)
        settle { exists(hasTestTag("photograph-plan")) }
        compose.onNode(hasTestTag("photograph-plan")).performScrollTo()
        settle()
        shot("photo-01-home")
    }

    @Test
    fun dimensionsInMetresGiveTheScaleOfTheCopy() {
        openDialog("sheet-metres", 2400, 1800)
        shot("photo-02-found")
        assertTrue(exists(hasText("Масштаб найден")))
        val copy = create()
        val plane = requireNotNull(copy.calibration?.audit?.photoPlane)
        assertTrue(plane.readAgreed)
        // An A3 drawing at 1:50 printed on A4: the sheet is 297 mm wide at a real 1:70.7.
        assertEquals(SHEET_REAL_METRES, copy.pages[0].width * copy.calibration!!.metersPerDocumentUnit, SHEET_REAL_METRES * .01)
        settle()
        shot("photo-03-check-copy")
    }

    @Test
    fun wholeNumbersAskForTheUnitBeforeTheCopy() {
        openDialog("sheet-centimetres", 4000, 3000)
        shot("photo-04-unit-question")
        compose.onNode(hasTestTag("plane-create")).assertIsNotEnabled()
        compose.onNode(hasTestTag("photo-unit-CENTIMETRE")).performScrollTo().performClick()
        settle()
        shot("photo-05-unit-chosen")
        compose.onNode(hasTestTag("plane-create")).assertIsEnabled()
    }

    @Test
    fun cornersAtThePhotoEdgeSurviveTheBackGesture() {
        openDialog("sheet-metres", 2400, 1800)
        compose.onNode(hasTestTag("plane-full")).performScrollTo().performClick()
        settle()
        val dialog = requireNotNull(org.robolectric.shadows.ShadowDialog.getLatestDialog())
        val density = app.resources.displayMetrics.density
        val picker = compose.onNode(hasTestTag("plane-corners"))
        val area = picker.fetchSemanticsNode().boundsInRoot
        // The photo is centred, so its corners follow from the margins of 30 and 15 dp.
        val fit = minOf((area.width - 60 * density) / 2400, (area.height - 30 * density) / 1800)
        val xs = listOf(area.center.x - 1200 * fit, area.center.x + 1200 * fit)
        val ys = listOf(area.center.y - 900 * fit, area.center.y + 900 * fit)
        val own = exclusions(requireNotNull(dialog.window).decorView)
        val screen = app.resources.displayMetrics.widthPixels
        for (y in ys) {
            assertTrue("left $own", own.any { it.contains(xs[0].toInt(), y.toInt()) && it.left <= 0 })
            assertTrue("right $own", own.any { it.contains(xs[1].toInt() - 1, y.toInt()) && it.right >= screen })
        }
        picker.performTouchInput {
            swipe(Offset(xs[0] - area.left, ys[1] - area.top), Offset(xs[0] - area.left + 40 * density, ys[1] - area.top), 200)
        }
        settle()
        shot("photo-06-edge")

        dialog.onBackPressed()
        settle { exists(hasTestTag("plane-stay")) }
        shot("photo-07-leave-question")
        compose.onNode(hasTestTag("plane-stay")).performClick()
        settle { !exists(hasTestTag("plane-stay")) }
        assertTrue(exists(hasTestTag("plane-corners")))

        dialog.onBackPressed()
        settle { exists(hasTestTag("plane-leave")) }
        compose.onNode(hasTestTag("plane-leave")).performClick()
        settle { !exists(hasTestTag("plane-corners")) }
        assertTrue(!exists(hasTestTag("plane-corners")))
    }

    private fun exclusions(view: android.view.View): List<android.graphics.Rect> =
        view.systemGestureExclusionRects +
            ((view as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { exclusions(g.getChildAt(it)) } }.orEmpty())

    private fun create(): PlanProject {
        val before = projects().map { it.id }
        compose.onNode(hasTestTag("plane-create")).performScrollTo().performClick()
        settle { projects().size > before.size }
        return projects().first { it.id !in before }
    }

    private fun projects() = runBlocking { (app.graph.projects.list() as ProjectResult.Ok).value }

    private fun openDialog(name: String, width: Int, height: Int) {
        val file = app.cacheDir.resolve("$name.jpg")
        File("../core/plan-scale/src/test/resources/photos/$name.jpg").copyTo(file, overwrite = true)
        val id = ProjectId("photo-plan")
        val project = PlanProject(
            id = id, name = name, createdAtEpochMs = 1, modifiedAtEpochMs = 1,
            documentUri = android.net.Uri.fromFile(file).toString(), mimeType = "image/jpeg",
            pages = listOf(PageMetadata(0, width.toDouble(), height.toDouble(), PageMetadata.CoordinateUnit.IMAGE_PIXEL)),
        )
        runBlocking { assertTrue(app.graph.projects.save(project) is ProjectResult.Ok) }
        prepare(id.value)
        settle { exists(hasTestTag(PlanRulerTestTags.WorkspaceCanvas)) }
        compose.onNode(hasTestTag(PlanRulerTestTags.IndicatorScale)).performClick()
        settle { exists(hasText("Масштаб по фото")) }
        compose.onAllNodes(hasText("Масштаб по фото")).onFirst().performClick()
        settle(40) { exists(hasTestTag("photo-scale-title")) }
    }

    private fun prepare(project: String?) {
        app.getSharedPreferences("planruler-settings", 0).edit().clear().putString("language", "RUSSIAN")
            .putStringSet("coach_seen", setOf("coach-zoom", "coach-calibration")).commit()
        app.getSharedPreferences("planruler-ui-state", 0).edit().clear().putString("project_id", project).commit()
        compose.activityRule.scenario.recreate()
    }

    private fun exists(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun settle(seconds: Int = 20, condition: () -> Boolean = { true }) {
        val looper = shadowOf(Looper.getMainLooper())
        fun step() {
            Thread.sleep(20)
            looper.idleFor(Duration.ofMillis(32))
            compose.mainClock.advanceTimeBy(32)
        }
        val deadline = System.currentTimeMillis() + seconds * 1000L
        while (System.currentTimeMillis() < deadline && !runCatching(condition).getOrDefault(false)) step()
        repeat(20) { step() }
    }

    private fun shot(name: String) {
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private companion object {
        const val SHEET_REAL_METRES = 21.004
    }
}
