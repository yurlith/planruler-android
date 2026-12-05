package com.planruler.model

/** Catalog families are navigation, not an assertion that their fittings are interchangeable. */
data class PipeLibraryFamily(
    val id: String,
    val name: String,
    val variants: List<String>,
    val colorArgb: Long,
    val applications: Set<PipeApplication>,
    val source: String? = null,
    val referenceSize: PipeLibrarySize? = null,
)

enum class PipeApplication { WATER, HEATING, DRAINAGE, BRINE }

data class PipeLibrarySize(val outsideMm: Double, val wallMm: Double, val sdr: Int? = null) {
    init {
        require(outsideMm.isFinite() && outsideMm > 0)
        require(wallMm.isFinite() && wallMm > 0 && wallMm * 2 < outsideMm)
        require(sdr == null || sdr > 2)
    }
    val insideMm: Double get() = outsideMm - 2 * wallMm
}

object SwissPipeLibrary {
    private val supply = setOf(PipeApplication.WATER, PipeApplication.HEATING)
    val families = listOf(
        PipeLibraryFamily("steel", "Stahl", listOf("Schwarz", "Verzinkt"), 0xFF65717E, setOf(PipeApplication.HEATING)),
        PipeLibraryFamily("stainless", "Chromstahl", listOf("Edelstahl"), 0xFFB7C7D6, supply),
        PipeLibraryFamily("mapress", "Geberit Mapress", listOf("Edelstahl", "C-Stahl", "Therm"), 0xFFB3C5D8, supply,
            "https://www.geberit.ch/sanitaer-rohrleitungssysteme/versorgungssysteme/geberit-mapress/"),
        PipeLibraryFamily("flowfit", "Geberit FlowFit", listOf("FlowFit"), 0xFFDDE8F3, supply,
            "https://www.geberit.ch/sanitaer-rohrleitungssysteme/versorgungssysteme/"),
        PipeLibraryFamily("mepla-pushfit", "Geberit", listOf("Mepla", "PushFit"), 0xFF8A9DAD, supply,
            "https://www.geberit.ch/sanitaer-rohrleitungssysteme/versorgungssysteme/"),
        PipeLibraryFamily("optipress", "Nussbaum", listOf("Optipress-Aquaplus", "Optipress-Therm"), 0xFFB8CCDE, supply,
            "https://www.nussbaum.ch/"),
        PipeLibraryFamily("optiflex", "Nussbaum Optiflex", listOf("Profix", "Flowpress"), 0xFFD5E6F5, supply,
            "https://www.nussbaum.ch/de/t/systembeschrieb/optiflex/systemkomponenten/261-6.html"),
        PipeLibraryFamily("pex", "PEX", listOf("PE-Xa", "PE-Xb", "PE-Xc"), 0xFFDCE9F5, supply),
        PipeLibraryFamily("copper", "Kupfer", listOf("Kupfer"), 0xFFCF9461, supply),
        PipeLibraryFamily("geberit-pe", "Geberit PE", listOf("Ablauf"), 0xFF3E4C5C, setOf(PipeApplication.DRAINAGE),
            "https://www.geberit.ch/sanitaer-rohrleitungssysteme/gebaeudeentwaesserungssysteme/geberit-pe/"),
        PipeLibraryFamily("silent-db20", "Geberit Silent-db20", listOf("PE-S2"), 0xFF3E4C5C, setOf(PipeApplication.DRAINAGE),
            "https://catalog.geberit.ch/de-CH/product/PRO_101426"),
        PipeLibraryFamily("pe-sole", "PE100-RC", listOf("HakaGerodur GEROtherm KIT"), 0xFF3E4C5C, setOf(PipeApplication.BRINE),
            "https://www.hakagerodur.ch/de/gerotherm-kit-erdreichkollektoren/", PipeLibrarySize(32.0, 3.0, 11)),
    )

    fun family(id: String?) = families.firstOrNull { it.id == id }

    /** Store physical dimensions separately from DN; a d32 pipe is not automatically DN32. */
    fun spec(family: PipeLibraryFamily, variant: String, outside: String, wall: String, service: IsoPipeSystem): IsoPipeSpec? {
        if (variant !in family.variants) return null
        fun number(value: String) = value.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
        val d = number(outside) ?: return null
        val e = number(wall) ?: return null
        val size = runCatching { PipeLibrarySize(d, e) }.getOrNull() ?: return null
        val sdr = family.referenceSize?.takeIf { it.outsideMm == d && it.wallMm == e }?.sdr
        return IsoPipeSpec(
            system = when (family.applications) {
                setOf(PipeApplication.DRAINAGE) -> IsoPipeSystem.SEWER
                setOf(PipeApplication.BRINE) -> IsoPipeSystem.OTHER
                else -> service
            },
            material = "${family.name} · $variant · Ø${size.outsideMm} × ${size.wallMm} mm",
            libraryFamilyId = family.id, libraryVariant = variant,
            outsideDiameterMm = d, wallThicknessMm = e, sdr = sdr,
        )
    }
}
