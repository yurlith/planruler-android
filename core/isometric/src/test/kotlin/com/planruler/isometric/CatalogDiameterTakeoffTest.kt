package com.planruler.isometric

import com.planruler.model.*
import org.junit.Assert.*
import org.junit.Test

class CatalogDiameterTakeoffTest {
    @Test fun physicalSizesGenerateAReducerWithoutInventingDn() {
        val family = SwissPipeLibrary.family("pe-sole")!!
        fun spec(d: String, e: String) = SwissPipeLibrary.spec(family, family.variants.first(), d, e, IsoPipeSystem.OTHER)!!
        val nodes = (0..2).map { IsoNode(IsoNodeId("n$it"), IsoPoint(it * 1000.0, 0.0, 0.0)) }
        val sheet = IsometricSheet(IsometricSheetId("s"), "Catalog test", nodes = nodes,
            pipes = listOf(IsoPipe(IsoPipeId("a"), nodes[0].id, nodes[1].id, spec("40", "4")),
                IsoPipe(IsoPipeId("b"), nodes[1].id, nodes[2].id, spec("32", "3"))),
            createdAtEpochMs = 0, modifiedAtEpochMs = 0)
        val reducer = IsoTakeoff.of(sheet).fittings.single { it.kind == IsoFittingKind.REDUCER }
        assertNull(reducer.nominalDiameter)
        assertEquals("Ø40 × 32", reducer.physicalSizeLabel)
        assertEquals(2, IsoTakeoff.of(sheet).pipes.size)
        assertTrue(reducer.material!!.contains("GEROtherm"))
    }
}
