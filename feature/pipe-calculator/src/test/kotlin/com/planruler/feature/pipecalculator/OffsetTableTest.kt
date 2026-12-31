package com.planruler.feature.pipecalculator

import com.planruler.model.ElbowCatalog
import com.planruler.model.SwissPipeLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class OffsetTableTest {
    private fun pipe(family: String, variant: String, d: Double) =
        SwissPipeLibrary.sizes(family, variant).single { it.size.outsideMm == d }

    private fun form(family: String, variant: String, d: Double) =
        OffsetForm(fittings = OffsetFittings.CATALOGUE, gap = "0", pipeKey = pipe(family, variant, d).key)

    private fun cut(form: OffsetForm, offset: Int) = form.table().single { it.offsetMm == offset }.cutMm

    @Test
    fun `45 degree cuts match the published Z of each manufacturer`() {
        val axis = 500 * sqrt(2.0)
        // Two elbows: Nussbaum 80003.24 Z 11, Mapress 30604 Z 11, FlowFit 620.063 Z 23, PE 367.045 X 60.
        assertEquals(axis - 22, cut(form("optipress", "Aquaplus 1.4401/1.4404", 22.0), 500)!!, 1e-6)
        assertEquals(axis - 22, cut(form("mapress", "Edelstahl 1.4401", 22.0), 500)!!, 1e-6)
        assertEquals(axis - 46, cut(form("flowfit", "FlowFit ML", 32.0), 500)!!, 1e-6)
        assertEquals(axis - 120, cut(form("geberit-pe", "Ablauf PE-HD", 110.0), 500)!!, 1e-6)
        // Welded DN 50: R 76, gap 2 mm at each weld.
        assertEquals(axis - 2 * 76 * (sqrt(2.0) - 1) - 4, cut(OffsetForm(), 500)!!, 1e-6)
    }

    @Test
    fun `table agrees with the calculator and hides pieces that cannot be pressed`() {
        val form = form("optipress", "Aquaplus 1.4401/1.4404", 54.0)
        form.table().forEach { row ->
            val ready = form.copy(offset = row.offsetMm.toString()).calculate() as OffsetOutcome.Ready
            assertEquals(ready.result.travelMm, row.travelMm, 0.0)
            assertEquals(ready.hasUsableCut, row.cutMm != null)
        }
        // 100 mm leaves 87.4 mm, the d54 press needs 105 mm.
        assertNull(cut(form, 100))
        assertNotNull(cut(form, 150))
    }

    @Test
    fun `smallest offset is exactly where the piece becomes usable`() {
        // Nothing is published for welded pipe: no number rather than one for a zero-length pipe.
        for (base in listOf(form("geberit-pe", "Ablauf PE-HD", 110.0), OffsetForm())) {
            assertNull((base.calculate() as OffsetOutcome.Ready).smallestOffsetMm)
        }
        for (base in listOf(form("optipress", "Therm 1.0034", 28.0), form("mapress", "Edelstahl 1.4401", 22.0),
            form("flowfit", "FlowFit ML", 32.0), form("mepla-pushfit", "Mepla ML", 26.0))) {
            val smallest = (base.calculate() as OffsetOutcome.Ready).smallestOffsetMm!!
            fun usable(h: Double) = (base.copy(offset = String.format(java.util.Locale.US, "%.3f", h)).calculate() as OffsetOutcome.Ready).hasUsableCut
            assertTrue(usable(smallest + 0.1))
            assertTrue(!usable(smallest - 0.1))
        }
    }

    @Test
    fun `Mapress d22 needs 52 mm of pipe between two presses`() {
        val ready = form("mapress", "Edelstahl 1.4401", 22.0).calculate() as OffsetOutcome.Ready
        assertEquals((2 * 11 + 52) / sqrt(2.0), ready.smallestOffsetMm!!, 1e-6)
        assertNull(cut(form("mapress", "Edelstahl 1.4401", 22.0), 50))
    }

    @Test
    fun `Silent-db20 asks which leg faces the pipe`() {
        val base = form("silent-db20", "PE-S2", 110.0)
        assertEquals(OffsetOutcome.Invalid(OffsetField.TAKEOUT), base.calculate())
        val axis = 500 * sqrt(2.0)
        assertEquals(axis - 120, cut(base.copy(leg = ElbowLeg.SHORT), 500)!!, 1e-6)
        assertEquals(axis - 200, cut(base.copy(leg = ElbowLeg.LONG), 500)!!, 1e-6)
        val request = base.copy(leg = ElbowLeg.LONG).drawingRequest()!!
        assertEquals(100.0, request.takeoutMm!!, 0.0)
        assertTrue(!request.useCatalogueZ)
        assertEquals("88.5", rightAngleFor(pipe("silent-db20", "PE-S2", 110.0)))
    }

    @Test
    fun `every brand starts with a pipe that has a 45 degree elbow in every size`() {
        for (brand in PipeBrand.entries) for (current in SwissPipeLibrary.catalog + null) {
            val next = brand.closestTo(current)
            assertEquals(brand, PipeBrand.of(next))
            if (brand == PipeBrand.STEEL) assertTrue(next.dn in OFFSET_DIAMETERS)
            else assertNotNull(next.key, ElbowCatalog.find(next, 45.0))
        }
        assertEquals("88.5", rightAngleFor(pipe("geberit-pe", "Ablauf PE-HD", 110.0)))
        assertEquals("90", rightAngleFor(pipe("flowfit", "FlowFit ML", 32.0)))
        assertEquals("90", rightAngleFor(null))
    }
}
