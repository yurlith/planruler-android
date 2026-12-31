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

/** One selectable physical size, tied to its actual series and manufacturer source. */
data class PipeCatalogSize(
    val familyId: String,
    val variant: String,
    val size: PipeLibrarySize,
    val dn: Int?,
    val article: String?,
    val source: String,
) {
    /** A diameter alone cannot distinguish wall thickness, pipe series or manufacturer. */
    val key: String get() = "$familyId|${variant}|${size.outsideMm}|${size.wallMm}"
}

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
    private val steelSource = "https://www.zelpo.sk/e-brochure/PL/Steel-tubes-and-pipes-handbook-of-Zeleziarne-Podbrezova-Group-2025.pdf"
    // Same selected EN 10220 series already verified in core:pipe-calculator; not EN 10255-M.
    private val steel = listOf(
        Triple(15, 21.3, 2.0), Triple(20, 26.9, 2.3), Triple(25, 33.7, 2.6), Triple(32, 42.4, 2.6),
        Triple(40, 48.3, 2.6), Triple(50, 60.3, 2.9), Triple(65, 76.1, 2.9), Triple(80, 88.9, 3.2),
        Triple(100, 114.3, 3.6), Triple(125, 139.7, 4.0), Triple(150, 168.3, 4.5), Triple(200, 219.1, 6.3),
        Triple(250, 273.0, 6.3), Triple(300, 323.9, 7.1),
    ).map { (dn, d, e) -> PipeCatalogSize("steel", "EN 10220 · ŽP", PipeLibrarySize(d, e), dn, null, steelSource) }
    val catalog: List<PipeCatalogSize> = importedPipeSizes + steel +
        importedPipeSizes.filter { it.familyId == "mapress" && it.variant == "Edelstahl 1.4401" }
            .map { it.copy(familyId = "stainless", variant = "Geberit Mapress 1.4401") } +
        importedPipeSizes.filter { it.familyId == "optiflex" && it.variant == "PE-Xc flexibel" }
            .map { it.copy(familyId = "pex", variant = "Nussbaum Optiflex PE-Xc") } +
        PipeCatalogSize("pe-sole", "HakaGerodur GEROtherm KIT", PipeLibrarySize(32.0, 3.0, 11), null, null,
            "https://www.hakagerodur.ch/de/gerotherm-kit-erdreichkollektoren/")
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
    ).map { family -> family.copy(variants = catalog.filter { it.familyId == family.id }.map { it.variant }.distinct()) }

    fun family(id: String?) = families.firstOrNull { it.id == id }

    fun entry(key: String?): PipeCatalogSize? = if (key == null) null else catalog.firstOrNull { it.key == key }

    fun entryFor(spec: IsoPipeSpec): PipeCatalogSize? = catalog.singleOrNull {
        spec.libraryFamilyId == it.familyId && spec.libraryVariant == it.variant &&
            spec.outsideDiameterMm == it.size.outsideMm && spec.wallThicknessMm == it.size.wallMm
    }

    fun sizes(familyId: String, variant: String) = catalog.filter { it.familyId == familyId && it.variant == variant }

    fun spec(entry: PipeCatalogSize, service: IsoPipeSystem): IsoPipeSpec = requireNotNull(
        spec(requireNotNull(family(entry.familyId)), entry.variant, entry.size.outsideMm.toString(), entry.size.wallMm.toString(), service),
    )

    /** Store physical dimensions separately from DN; a d32 pipe is not automatically DN32. */
    fun spec(family: PipeLibraryFamily, variant: String, outside: String, wall: String, service: IsoPipeSystem): IsoPipeSpec? {
        if (variant !in family.variants) return null
        fun number(value: String) = value.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
        val d = number(outside) ?: return null
        val e = number(wall) ?: return null
        val size = runCatching { PipeLibrarySize(d, e) }.getOrNull() ?: return null
        val entry = sizes(family.id, variant).firstOrNull { it.size.outsideMm == d && it.size.wallMm == e }
        return IsoPipeSpec(
            system = when (family.applications) {
                setOf(PipeApplication.DRAINAGE) -> IsoPipeSystem.SEWER
                setOf(PipeApplication.BRINE) -> IsoPipeSystem.OTHER
                else -> service
            },
            material = "${family.name} · $variant · Ø${size.outsideMm} × ${size.wallMm} mm",
            nominalDiameter = entry?.dn,
            libraryFamilyId = family.id, libraryVariant = variant,
            outsideDiameterMm = d, wallThicknessMm = e, sdr = entry?.size?.sdr,
            catalogArticle = entry?.article, catalogSource = entry?.source,
        )
    }
}
