package com.planruler.model

/** Shortest straight pipe a press tool can join at both ends, from the Nussbaum system manuals. */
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

    /** Null means that no published limit is bundled, not that any length is allowed. */
    fun minimumMm(familyId: String?, variant: String?, outsideMm: Double?): Double? = when {
        familyId == "optipress" -> optipress[outsideMm]
        familyId == "optiflex" && variant == "Flowpress formstabil" -> flowpress[outsideMm]
        else -> null
    }

    fun minimumMm(spec: IsoPipeSpec): Double? =
        minimumMm(spec.libraryFamilyId, spec.libraryVariant, spec.outsideDiameterMm)

    fun minimumMm(pipe: PipeCatalogSize?): Double? = minimumMm(pipe?.familyId, pipe?.variant, pipe?.size?.outsideMm)
}
