package com.planruler.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.planruler.designsystem.PlanRulerTestTags as AppTags
import com.planruler.feature.pipecalculator.PipeCalculatorTags as Tags
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Exercises the packaged, fully offline manufacturer files in a disposable emulator. */
class FittingBrowserJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private fun node(tag: String) = compose.onNodeWithTag(tag)
    private fun tap(tag: String) = node(tag).performClick()
    private fun loaded(tag: String) = compose.waitUntil(10_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    private fun shot(name: String) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        device.waitForWindowUpdate(context.packageName, 250)
        device.waitForIdle()
        device.takeScreenshot(File(context.getExternalFilesDir(null), "$name.png"))
    }
    private fun start(language: String) {
        bringPlanRulerToForeground()
        context.getSharedPreferences("planruler-ui-state", 0).edit().clear().commit()
        context.getSharedPreferences("planruler-settings", 0).edit().clear()
            .putString("language", language).putString("theme", "LIGHT").commit()
        context.getSharedPreferences("planruler-fitting-library", 0).edit().clear().commit()
        compose.activityRule.scenario.recreate()
        tap(AppTags.navigation("WORKSHOP"))
        node(Tags.OffsetPage).assertIsDisplayed()
    }
    private fun search(q: String) {
        node("fitting-search").performTextReplacement(q)
        node("fitting-search").performImeAction()
    }

    @Test fun findAndSaveNussbaumFlangeAndReturnToSearch() {
        start("RUSSIAN")
        tap(Tags.CatalogTab)
        shot("ru-catalog")
        tap("library-fittings")
        loaded("fitting-results")
        shot("ru-list")
        node("fitting-kind-FLANGE").performScrollTo().performClick()
        search("Nussbaum DN 20")
        shot("ru-flanges")
        tap("fitting-80049.24")
        node("fitting-metric-H").assertTextEquals("70 мм").assertIsDisplayed()
        node("fitting-metric-D").assertTextEquals("105 мм").assertIsDisplayed()
        node("fitting-metric-Z").assertTextEquals("47 мм").assertIsDisplayed()
        node("fitting-diagram").assertIsDisplayed()
        tap("fitting-star-80049.24")
        shot("ru-flange")
        tap("fitting-front")
        shot("ru-front")
        node("fitting-front").assertIsSelected()
        node("fitting-copy").assertIsDisplayed().performClick()
        node("fitting-source").assertIsDisplayed()
        device.pressBack()
        loaded("fitting-search")
        node("fitting-search").assertTextContains("Nussbaum DN 20")
        tap("fitting-reset")
        tap("fitting-saved")
        node("fitting-saved").assertIsSelected()
        node("fitting-80049.25").assertDoesNotExist()
        node("fitting-80049.24").assertIsDisplayed()
        shot("ru-favourites")
        tap("fitting-back")
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("fitting-browser").fetchSemanticsNodes().isEmpty() }
        compose.activityRule.scenario.recreate()
        loaded("library-fittings")
        tap("library-fittings")
        loaded("fitting-saved")
        compose.waitForIdle()
        device.waitForIdle()
        node("fitting-saved").assertIsNotSelected().performClick()
        node("fitting-saved").assertIsSelected()
        node("fitting-80049.25").assertDoesNotExist()
        node("fitting-80049.24").assertIsDisplayed()
    }

    @Test fun searchInRussianAndDistinguishThreePortsAndASpigot() {
        start("RUSSIAN")
        tap(Tags.CatalogTab)
        node("library-search").performTextInput("80021.26")
        loaded("library-fitting-results")
        tap("library-fitting-results")
        loaded("fitting-80021.26")
        tap("fitting-80021.26")
        node("fitting-metric-Z").assertTextEquals("35 мм")
        node("fitting-metric-L").assertTextEquals("57 мм")
        compose.onNodeWithText("Вставной конец").assertIsDisplayed()
        shot("ru-reducer")
        tap("fitting-detail-back")
        search("тройник 15×18×15")
        tap("fitting-81010.56")
        node("fitting-metric-Z1").assertTextEquals("23 мм")
        node("fitting-metric-Z2").assertTextEquals("22 мм")
        node("fitting-metric-Z3").assertTextEquals("23 мм")
        shot("ru-tee")
        tap("fitting-detail-back")
        search("отвод 54 45° Mapress")
        tap("fitting-32608")
        node("fitting-metric-Z").assertTextEquals("27 мм")
        node("fitting-metric-L").assertTextEquals("62 мм")
        shot("ru-elbow")
    }

    @Test fun polishPipeFiltersChooseMatchingSystem() {
        start("POLISH")
        tap(Tags.CatalogTab)
        node("library-search").performTextInput("39008")
        tap("library-family-mapress")
        loaded("library-size-fittings")
        tap("library-size-fittings")
        loaded("fitting-32608")
        node("fitting-diameter").assertTextContains("Ø54", substring = true)
        node("fitting-32608").assertIsDisplayed()
        tap("fitting-32608")
        node("fitting-name").assertTextContains("Kolano", substring = true)
        shot("pl-elbow")
        tap("fitting-detail-back")
        tap("fitting-back")
    }

    @Test fun germanArticleSearch() {
        start("GERMAN")
        tap(Tags.CatalogTab)
        tap("library-fittings")
        loaded("fitting-search")
        search("Geberit Reduktion 20x16")
        tap("fitting-620.031.00.1")
        node("fitting-metric-Z").assertTextEquals("19 mm")
        node("fitting-metric-L").assertTextEquals("84 mm")
        shot("de-reducer")
    }

    @Test fun filterPNandDNThenDistinguishGeberitBlindAndStubEnds() {
        start("RUSSIAN")
        tap(Tags.CatalogTab)
        tap("library-fittings")
        loaded("fitting-kind-FLANGE")
        tap("fitting-kind-FLANGE")
        tap("fitting-pn-16")
        tap("fitting-dn")
        tap("fitting-dn-DN 20")
        search("Mapress")
        shot("ru-pn")
        loaded("fitting-33744")
        tap("fitting-33744")
        node("fitting-metric-D").assertTextEquals("105 мм")
        node("fitting-metric-H").assertTextEquals("79 мм")
        node("fitting-metric-Z").assertDoesNotExist()
        tap("fitting-front")
        node("fitting-front").assertIsSelected()
        shot("ru-geberit")
        tap("fitting-detail-back")
        tap("fitting-reset")
        search("80055.25")
        tap("fitting-80055.25")
        node("fitting-name").assertTextContains("DN 25", substring = true)
        tap("fitting-front")
        shot("ru-blind")
        tap("fitting-detail-back")
        search("80052.27")
        tap("fitting-80052.27")
        node("fitting-front").assertDoesNotExist()
        node("fitting-value-D1").assertTextEquals("88")
        shot("ru-stub")
    }

    @Test fun openingTheFittingFromAnOffsetKeepsTheCutAndHeight() {
        start("RUSSIAN")
        tap("quick-pipe-system")
        tap("quick-pipe-series-flowfit-0")
        tap("quick-pipe-choose-32.0-2.8")
        node(Tags.OffsetCutLength).assertTextEquals("661,1 мм")
        tap(Tags.OffsetElbows)
        node("quick-fitting-details").performScrollTo()
        shot("ru-quick-elbow")
        node("quick-fitting-details").assertIsDisplayed().performClick()
        loaded("fitting-article")
        node("fitting-article").assertTextContains("620.063.00.1", substring = true)
        shot("ru-from-offset")
        tap("fitting-detail-back")
        node("quick-fitting-details").performScrollTo().assertIsDisplayed()
        device.waitForIdle()
        device.pressBack()
        loaded(Tags.OffsetHeight)
        node(Tags.OffsetHeight).assertTextContains("500")
        node(Tags.OffsetCutLength).assertTextEquals("661,1 мм")
    }
}
