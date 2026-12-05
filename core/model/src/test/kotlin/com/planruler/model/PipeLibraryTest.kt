package com.planruler.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PipeLibraryTest {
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
        assertEquals(IsoPipeSystem.SEWER, SwissPipeLibrary.spec(drainage, "Ablauf", "32", "3", IsoPipeSystem.HEATING_SUPPLY)!!.system)
    }
    @Test fun oldSpecsReadAndNewDimensionsRoundTrip() {
        val old = Json.decodeFromString<IsoPipeSpec>("""{"system":"COLD_WATER","nominalDiameter":20}""")
        assertEquals(20, old.nominalDiameter)
        assertNull(old.libraryFamilyId)
        val spec = SwissPipeLibrary.spec(sole, sole.variants.first(), "32", "3", IsoPipeSystem.OTHER)!!
        assertEquals(spec, Json.decodeFromString<IsoPipeSpec>(Json.encodeToString(spec)))
    }
}
