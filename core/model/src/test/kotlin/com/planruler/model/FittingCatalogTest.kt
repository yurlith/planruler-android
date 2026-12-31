package com.planruler.model

import org.junit.Assert.*
import org.junit.Test

class FittingCatalogTest {
    private val rows get() = FittingCatalog.entries

    @Test fun resourcesKeepPortOrderUnitsAndTraceability() {
        assertEquals(1094, rows.size)
        assertEquals(80, rows.map { it.source }.distinct().size)
        assertEquals(rows.size, rows.map { it.id }.distinct().size)
        rows.forEach { row ->
            assertTrue(row.id, row.article.isNotBlank() && row.source.startsWith(if (row.manufacturer == "Geberit")
                "https://catalog.geberit.ch/" else "https://www.nussbaum.ch/"))
            assertEquals(row.id, when (row.kind) {
                FittingKind.TEE -> 3
                FittingKind.FLANGE -> if (row.endType == "BLIND" || row.article == "63789") 0 else 1
                else -> 2
            }, row.diameters.size)
            assertTrue(row.id, row.diameters.all { it.isFinite() && it > 0 })
            assertTrue(row.id, row.dimensions.isNotEmpty() && row.dimensions.values.all { it.isFinite() && it >= 0 })
        }
        val tee = rows.single { it.article == "81010.56" }
        assertEquals(listOf(15.0, 18.0, 15.0), tee.diameters)
        assertEquals(listOf(23.0, 22.0, 23.0), (1..3).map { tee.dimensions["Z$it"] })
        val flange = rows.single { it.article == "80049.24" }
        assertEquals(70.0, flange.dimensions["H"])
        assertEquals(105.0, flange.dimensions["D"])
        assertEquals(20, flange.dn)
        assertEquals(22.0, flange.diameters.first(), 0.0)
    }

    @Test fun onlyTheCorrectSocketFittingCanSupplyAnOffset() {
        // The fitting reference covers supply systems; drainage bends exist only as offset elbows.
        val (drainage, supply) = ElbowCatalog.entries.partition { it.family == "geberit-pe" || it.family == "silent-db20" }
        assertTrue(drainage.isNotEmpty() && drainage.all { FittingCatalog.forElbow(it) == null })
        supply.forEach { elbow ->
            val row = requireNotNull(FittingCatalog.forElbow(elbow)) { elbow.toString() }
            assertFalse(row.isSpigot)
            assertEquals(elbow.zMm, row.dimensions["Z"])
            assertFalse(row.copy(connection = "SPIGOT").matches(elbow))
            assertFalse(row.copy(variant = "other").matches(elbow))
        }
    }

    @Test fun namesMultiPortNumbersAndArticlesAreSearchable() {
        fun found(q: String, article: String) = assertTrue(q, FittingCatalog.search(q).any { it.article == article })
        found("FlowFit переход 20х16", "620.031.00.1")
        found("Geberit Reduktion 16 × 20", "620.031.00.1")
        found("620031001", "620.031.00.1")
        found("trójnik 15×18×15", "81010.56")
        found("Ø54 Mapress Bogen 45° Z-Maß 27", "32608")
        found("kolano 54 45°", "32608")
        found("отвод 54 zet mass", "32608")
        found("flansch DN 20 PN 16", "80049.24")
        found("Нуссбаум фланцы K75 4×Ø14", "80049.24")
        found("Geberit 4xØ14 DN20 PN10/16", "33744")
        found("nussbaum h=70", "80049.24")
        assertTrue(FittingCatalog.search("Ø20").all { 20.0 in it.diameters })
        assertTrue(FittingCatalog.search("Ø15×15×15").let { it.isNotEmpty() && it.all { f -> f.kind == FittingKind.TEE } })
        assertTrue(FittingCatalog.search("d22×15×22").all { it.kind == FittingKind.TEE && it.diameters.count { d -> d == 22.0 } == 2 })
        assertTrue(FittingCatalog.search("88,5°").isEmpty())
        assertTrue(FittingCatalog.search("620.031.00.1", FittingKind.ELBOW).isEmpty())
    }

    @Test fun flangeHolesPressureAndNominalSizesDoNotSubstituteForOD() {
        val flanges = FittingCatalog.search(kind = FittingKind.FLANGE)
        assertEquals(145, flanges.size)
        assertTrue(flanges.all { it.nominalSizes.isNotEmpty() && it.pressure != null })
        assertEquals(122, flanges.count { it.holes != null })
        flanges.filter { it.holes != null }.forEach { f ->
            val pitch = f.dimensions["k"] ?: f.dimensions.getValue("K")
            assertTrue(f.article, pitch < f.dimensions.getValue("D"))
        }
        val blind = FittingCatalog.search("Nussbaum глухой DN25 PN10").single { it.article == "80055.25" }
        assertTrue(blind.diameters.isEmpty())
        assertFalse("Z" in blind.dimensions)
        assertFalse(blind in FittingCatalog.search(outsideMm = 25.0))
        val geberit = FittingCatalog.search("33732 DN12 PN16").single()
        assertEquals(listOf(15, 12), geberit.nominalSizes)
        assertTrue(geberit.hasPressure(10))
        assertFalse(geberit.hasPressure(6))
        assertTrue(geberit.dnSource!!.startsWith("https://catalog.geberit.de/"))
        assertTrue(rows.none { it.family == "geberit-pe" || it.family == "silent-db20" })
    }

    @Test fun seriesAndSizeCanBeCombinedWithSavedArticles() {
        val pipe = SwissPipeLibrary.catalog.first { it.familyId == "stainless" && it.size.outsideMm == 54.0 }
        val selected = FittingCatalog.search(kind = FittingKind.ELBOW, series = FittingCatalog.seriesFor(pipe),
            outsideMm = 54.0, angle = 45.0, saved = setOf("Geberit:32608", "Nussbaum:80049.24"))
        assertEquals(listOf("32608"), selected.map { it.article })
        assertEquals(27.0, selected.single().dimensions["Z"])
        assertEquals(62.0, selected.single().dimensions["L"])
        assertNull(selected.single().dimensions["H"])
        assertNull(selected.single().dimensions["B"])
    }
}
