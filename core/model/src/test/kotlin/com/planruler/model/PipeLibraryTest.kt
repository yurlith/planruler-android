package com.planruler.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PipeLibraryTest {
    @Test fun dimensionsMatchActualSeriesAndEveryFittingIsReachable() {
        val pipes = SwissPipeLibrary.catalog
        assertEquals(pipes.size, pipes.distinctBy { it.key }.size)
        assertEquals(207, ElbowCatalog.entries.size)
        assertEquals(20, ElbowCatalog.twoLegged.size)
        // Every Mapress, FlowFit and Mepla size has a published shortest pipe.
        assertTrue(pipes.filter { it.familyId in setOf("mapress", "stainless", "flowfit") || it.variant == "Mepla ML" }
            .all { PressSpacing.minimumMm(it) != null })
        assertEquals(ElbowCatalog.entries.toSet(), pipes.flatMap(ElbowCatalog::available).toSet())
        for (size in pipes) {
            assertEquals(size, SwissPipeLibrary.entry(size.key))
            assertEquals(size, SwissPipeLibrary.entryFor(SwissPipeLibrary.spec(size, IsoPipeSystem.OTHER)))
            for (fitting in ElbowCatalog.available(size)) {
                assertEquals(fitting, ElbowCatalog.find(size, fitting.angleDeg))
                assertTrue(fitting.zMm > 0 && fitting.article.isNotBlank() && fitting.source.startsWith("https://"))
            }
        }
    }

    @Test fun noCrossManufacturerOrApproximateFittingMatch() {
        fun entry(article: String) = SwissPipeLibrary.catalog.first { it.article == article }
        val flow = SwissPipeLibrary.catalog.single { it.familyId == "flowfit" && it.size.outsideMm == 32.0 }
        assertEquals(23.0, ElbowCatalog.find(flow, 45.0)!!.zMm, 0.0)
        assertEquals("620.073.00.1", ElbowCatalog.find(flow, 90.0)!!.article)
        assertNull(ElbowCatalog.find(flow, 44.999))
        assertNull(ElbowCatalog.find(flow, 30.0))
        assertNull(ElbowCatalog.find(flow.copy(variant = "unknown"), 45.0))
        assertNull(ElbowCatalog.find(flow.copy(size = flow.size.copy(wallMm = 3.2)), 45.0))
        assertEquals(18.0, ElbowCatalog.find(entry("87133.21"), 90.0)!!.zMm, 0.0)
        assertNull(ElbowCatalog.find(entry("87133.21"), 45.0))
        fun pe(d: Double) = SwissPipeLibrary.catalog.single {
            it.familyId == "geberit-pe" && it.variant == "Ablauf PE-HD" && it.size.outsideMm == d }
        // Leg X of the butt-welded bend, catalog.geberit.ch PRO_101543; no 45° bend is sold in d32.
        assertEquals(60.0, ElbowCatalog.find(pe(110.0), 45.0)!!.zMm, 0.0)
        assertEquals("367.045.16.1", ElbowCatalog.find(pe(110.0), 45.0)!!.article)
        assertEquals(95.0, ElbowCatalog.find(pe(110.0), 88.5)!!.zMm, 0.0)
        assertNull(ElbowCatalog.find(pe(110.0), 90.0))
        assertNull(ElbowCatalog.find(pe(32.0), 45.0))
    }

    private val sole = SwissPipeLibrary.family("pe-sole")!!
    @Test fun catalogueExampleDoesNotConfuseOutsideDiameterWithDn() {
        val spec = SwissPipeLibrary.spec(sole, sole.variants.first(), "32", "3,0", IsoPipeSystem.OTHER)!!
        assertNull(spec.nominalDiameter)
        assertEquals(32.0, spec.outsideDiameterMm!!, 0.0)
        assertEquals(3.0, spec.wallThicknessMm!!, 0.0)
        assertEquals(11, spec.sdr)
        assertEquals(26.0, sole.referenceSize!!.insideMm, 0.0)
    }
    @Test fun changedManualSizeDoesNotRetainCatalogSdr() {
        val spec = SwissPipeLibrary.spec(sole, sole.variants.first(), "40", "4", IsoPipeSystem.OTHER)!!
        assertNull(spec.sdr)
    }
    @Test fun impossibleAndNonFiniteDimensionsCannotBeSelected() {
        listOf("NaN" to "3", "Infinity" to "3", "32" to "16", "32" to "20", "0" to "3", "32" to "0", "32" to "-3").forEach { (d,e) ->
            assertNull("$d x $e", SwissPipeLibrary.spec(sole, sole.variants.first(), d, e, IsoPipeSystem.OTHER))
        }
        assertNull(SwissPipeLibrary.spec(sole, "Optiflex", "32", "3", IsoPipeSystem.OTHER))
    }
    @Test fun drainageAndBrineStaySeparate() {
        val drainage = SwissPipeLibrary.family("geberit-pe")!!
        assertFalse(PipeApplication.BRINE in drainage.applications)
        assertFalse(PipeApplication.DRAINAGE in sole.applications)
        assertEquals(IsoPipeSystem.SEWER, SwissPipeLibrary.spec(drainage, drainage.variants.first(), "32", "3", IsoPipeSystem.HEATING_SUPPLY)!!.system)
    }
    @Test fun oldSpecsReadAndNewDimensionsRoundTrip() {
        val old = Json.decodeFromString<IsoPipeSpec>("""{"system":"COLD_WATER","nominalDiameter":20}""")
        assertEquals(20, old.nominalDiameter)
        assertNull(old.libraryFamilyId)
        val spec = SwissPipeLibrary.spec(sole, sole.variants.first(), "32", "3", IsoPipeSystem.OTHER)!!
        assertEquals(spec, Json.decodeFromString<IsoPipeSpec>(Json.encodeToString(spec)))
    }
    @Test fun everyVisibleSeriesHasReadyDimensionsAndProvenance() {
        assertEquals(12, SwissPipeLibrary.families.size)
        SwissPipeLibrary.families.forEach { family ->
            assertTrue(family.name, family.variants.isNotEmpty())
            family.variants.forEach { variant ->
                val sizes = SwissPipeLibrary.sizes(family.id, variant)
                assertTrue("${family.name} $variant", sizes.isNotEmpty())
                sizes.forEach { entry ->
                    assertTrue(entry.source.startsWith("https://"))
                    val spec = SwissPipeLibrary.spec(entry, IsoPipeSystem.COLD_WATER)
                    assertEquals(entry.size.outsideMm, spec.outsideDiameterMm!!, 0.0)
                    assertEquals(entry.size.wallMm, spec.wallThicknessMm!!, 0.0)
                    assertEquals(entry.article, spec.catalogArticle)
                    assertEquals(spec, Json.decodeFromString<IsoPipeSpec>(Json.encodeToString(spec)))
                }
            }
        }
    }
    @Test fun equallyNamedOutsideSizesDoNotShareWallsBetweenSystems() {
        val flow = SwissPipeLibrary.sizes("flowfit", "FlowFit ML").single { it.size.outsideMm == 32.0 }
        val mepla = SwissPipeLibrary.sizes("mepla-pushfit", "Mepla ML").single { it.size.outsideMm == 32.0 }
        assertEquals(2.8, flow.size.wallMm, 0.0)
        assertEquals(3.0, mepla.size.wallMm, 0.0)
        assertNotEquals(flow.article, mepla.article)
        val sole40 = SwissPipeLibrary.sizes("pe-sole", "HakaGerodur GEROtherm DUPLEX").filter { it.size.outsideMm == 40.0 }
        assertEquals(setOf(3.7, 4.5), sole40.map { it.size.wallMm }.toSet())
        assertEquals(setOf(9, 11), sole40.map { it.size.sdr }.toSet())
    }
    @Test fun customDimensionsLoseTheManufacturerArticle() {
        val family = SwissPipeLibrary.family("flowfit")!!
        val custom = SwissPipeLibrary.spec(family, "FlowFit ML", "32", "3.2", IsoPipeSystem.COLD_WATER)!!
        assertNull(custom.catalogArticle)
        assertNull(custom.catalogSource)
        assertNull(custom.nominalDiameter)
    }
}
