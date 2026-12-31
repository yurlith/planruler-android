package com.planruler.feature.pipecalculator

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.planruler.designsystem.theme.PlanRulerTheme
import com.planruler.model.AppLanguage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** The offset page on a phone, for each supply. The numbers are checked, the pictures are for review. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h740dp-xxhdpi")
class OffsetScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun usLocale() = Locale.setDefault(Locale.US)

    private fun show(language: AppLanguage = AppLanguage.RUSSIAN) = compose.setContent {
        PlanRulerTheme { Surface { OffsetCalculatorPage(language) {} } }
    }
    private fun tap(tag: String) = compose.onNodeWithTag(tag).performClick()
    private fun cut(value: String) =
        compose.onNodeWithTag(PipeCalculatorTags.OffsetCutLength).assertIsDisplayed().assertTextEquals(value)
    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun steelNussbaumGeberitAndDrainage() {
        show()
        cut("640.1 мм")
        compose.onNodeWithTag("quick-fact-Z").assertTextEquals("31.5 мм")
        shot("offset-1-steel")
        tap("quick-brand-NUSSBAUM")
        cut("629.1 мм") // d64, 80003.70, Z 39
        shot("offset-2-nussbaum")
        tap("quick-brand-GEBERIT")
        cut("653.1 мм") // d54, 32608, Z 27
        shot("offset-3-geberit")
        tap("quick-pipe-system")
        compose.onNodeWithTag("quick-pipe-series-geberit-pe-0").performScrollTo().performClick()
        compose.onNodeWithTag("quick-pipe-choose-110.0-4.3").performScrollTo().performClick()
        cut("587.1 мм")
        compose.onNodeWithTag(PipeCalculatorTags.offsetAngle("88.5")).assertIsDisplayed()
        shot("offset-4-geberit-pe")
    }

    @Test fun tableFillsTheForm() {
        show()
        tap("quick-brand-NUSSBAUM")
        tap("quick-offset-table")
        shot("offset-5-table")
        compose.onNodeWithTag("offset-table-300").performScrollTo().performClick()
        cut("346.3 мм")
    }

    @Test fun tooShortForThePressSaysTheSmallestOffset() {
        show(AppLanguage.GERMAN)
        tap("quick-brand-NUSSBAUM")
        compose.onNodeWithTag(PipeCalculatorTags.OffsetHeight).performTextReplacement("120")
        compose.onNodeWithTag(PipeCalculatorTags.OffsetCutLength).assertDoesNotExist()
        shot("offset-6-too-short")
    }

    @Test fun silentAsksForTheLeg() {
        show()
        tap("quick-pipe-system")
        compose.onNodeWithTag("quick-pipe-series-silent-db20-0").performScrollTo().performClick()
        compose.onNodeWithTag("quick-pipe-choose-110.0-6.0").performScrollTo().performClick()
        compose.onNodeWithTag(PipeCalculatorTags.OffsetCutLength).assertDoesNotExist()
        tap("quick-specify-fitting")
        compose.onNodeWithTag("quick-leg-SHORT").performScrollTo().performClick()
        shot("offset-10-silent-leg")
        compose.onNodeWithTag(PipeCalculatorTags.OffsetConfirm).performScrollTo().performClick()
        cut("587.1 мм")
        shot("offset-11-silent")
    }

    @Test fun rollingOffset() {
        show()
        tap(PipeCalculatorTags.OffsetModePicker)
        tap(PipeCalculatorTags.offsetMode("ROLLING"))
        shot("offset-7-rolling")
    }

    @Test @Config(qualifiers = "w360dp-h560dp-xhdpi") fun smallPhone() {
        show(AppLanguage.GERMAN)
        shot("offset-8-small")
    }

    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi") fun landscape() {
        show()
        shot("offset-9-landscape")
    }
}
