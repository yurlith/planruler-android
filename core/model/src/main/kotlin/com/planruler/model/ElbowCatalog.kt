package com.planruler.model

import kotlin.math.abs

/** Standard two-socket fitting. Z is measured from the intersection of axes to one inserted pipe end. */
data class ElbowDimension(
    val family: String,
    val variant: String,
    val outsideMm: Double,
    val angleDeg: Double,
    val zMm: Double,
    val article: String,
    val source: String,
    /** Z of the short leg when the two legs differ; [zMm] is then the long one. */
    val shortZMm: Double? = null,
)

object ElbowCatalog {
    /** Elbows with one Z, whichever way round they are fitted. */
    val entries: List<ElbowDimension> = importedElbows.filter { it.shortZMm == null }

    /** Elbows with a long and a short leg: the caller must know which leg faces the pipe. */
    val twoLegged: List<ElbowDimension> = importedElbows.filter { it.shortZMm != null }

    internal fun fittingSeries(pipe: PipeCatalogSize): Pair<String, String> {
        val stainless = pipe.familyId == "stainless" && pipe.variant == "Geberit Mapress 1.4401"
        val profix = (pipe.familyId == "optiflex" && pipe.variant in setOf("PE-Xc flexibel", "PB flexibel", "PE-RT 1-LU")) ||
            (pipe.familyId == "pex" && pipe.variant == "Nussbaum Optiflex PE-Xc")
        val family = when {
            stainless -> "mapress"
            profix -> "optiflex"
            else -> pipe.familyId
        }
        val variant = when {
            stainless -> "Edelstahl 1.4401"
            profix -> "Profix"
            else -> pipe.variant
        }
        return family to variant
    }

    fun available(pipe: PipeCatalogSize?): List<ElbowDimension> {
        if (pipe == null || pipe !in SwissPipeLibrary.catalog) return emptyList()
        val (family, variant) = fittingSeries(pipe)
        return entries.filter { it.family == family && it.variant == variant && it.outsideMm == pipe.size.outsideMm }
    }

    fun findTwoLegged(pipe: PipeCatalogSize?, angleDeg: Double): ElbowDimension? {
        if (pipe == null || pipe !in SwissPipeLibrary.catalog) return null
        val (family, variant) = fittingSeries(pipe)
        return twoLegged.singleOrNull { it.family == family && it.variant == variant &&
            it.outsideMm == pipe.size.outsideMm && abs(it.angleDeg - angleDeg) < 1e-9 }
    }

    /** Never substitute the closest angle, another manufacturer or another pipe variant. */
    fun find(pipe: PipeCatalogSize?, angleDeg: Double): ElbowDimension? {
        return available(pipe).singleOrNull { abs(it.angleDeg - angleDeg) < 1e-9 }
    }
}
