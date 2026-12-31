package com.planruler.model

/** Shortest straight pipe a press tool can join at both ends, from the manufacturers' manuals. */
object PressSpacing {
    // Optipress Aquaplus §5.12.1 and Therm §5.10.1, minimum pipe between two presses.
    private val optipress = mapOf(
        15.0 to 44.0, 18.0 to 44.0, 22.0 to 46.0, 28.0 to 48.0, 35.0 to 62.0, 42.0 to 87.0,
        54.0 to 105.0, 64.0 to 101.0, 76.1 to 115.0, 88.9 to 115.0, 108.0 to 135.0,
    )

    // Nussbaum CH Optiflex §5.9.2–5.9.4, tables 19 and 21 (Flowpress only).
    private val flowpress = mapOf(
        16.0 to 36.0, 20.0 to 36.0, 25.0 to 46.0, 32.0 to 46.0, 40.0 to 57.0, 50.0 to 57.0, 63.0 to 60.0,
    )

    // Geberit "Mindestabstände beim Verpressen", Lmin = 2 × insertion depth + gap: C-Stahl 971.869 p. 13,
    // Therm 972.156 p. 67. From d76.1 the larger value, for HCP tools, is used.
    private val mapress = mapOf(
        12.0 to 44.0, 15.0 to 50.0, 18.0 to 50.0, 22.0 to 52.0, 28.0 to 56.0, 35.0 to 62.0, 42.0 to 80.0,
        54.0 to 90.0, 76.1 to 136.0, 88.9 to 150.0, 108.0 to 180.0,
    )

    // Geberit FlowFit planning and installation guide 971.620, tables 54–56.
    private val flowfit = mapOf(
        16.0 to 73.0, 20.0 to 73.0, 25.0 to 73.0, 32.0 to 86.0, 40.0 to 86.0, 50.0 to 140.0, 63.0 to 150.0, 75.0 to 150.0,
    )

    // Geberit Mepla application technique 2020, tables 25–27.
    private val mepla = mapOf(
        16.0 to 55.0, 20.0 to 60.0, 26.0 to 69.0, 32.0 to 79.0, 40.0 to 91.0, 50.0 to 103.0, 63.0 to 150.0, 75.0 to 190.0,
    )

    /** Null means that no published limit is bundled, not that any length is allowed. */
    fun minimumMm(familyId: String?, variant: String?, outsideMm: Double?): Double? = when {
        familyId == "optipress" -> optipress[outsideMm]
        familyId == "optiflex" && variant == "Flowpress formstabil" -> flowpress[outsideMm]
        familyId == "mapress" || (familyId == "stainless" && variant == "Geberit Mapress 1.4401") -> mapress[outsideMm]
        familyId == "flowfit" -> flowfit[outsideMm]
        familyId == "mepla-pushfit" && variant == "Mepla ML" -> mepla[outsideMm]
        else -> null
    }

    fun minimumMm(spec: IsoPipeSpec): Double? =
        minimumMm(spec.libraryFamilyId, spec.libraryVariant, spec.outsideDiameterMm)

    fun minimumMm(pipe: PipeCatalogSize?): Double? = minimumMm(pipe?.familyId, pipe?.variant, pipe?.size?.outsideMm)
}
