package com.planruler.model

/**
 * A calculation awaiting confirmation in a new isometric drawing.
 * Kept in saved UI state only. A missing DN must not create a bill of materials for a guessed pipe.
 */
data class IsoOffsetRequest(
    val heightMm: Double,
    val rollMm: Double,
    val angleDeg: Double,
    val weldedDn: Int? = null,
    val radiusMm: Double? = null,
    val takeoutMm: Double? = null,
    val gapMm: Double = 0.0,
    val pipeKey: String? = null,
    val useCatalogueZ: Boolean = false,
) : java.io.Serializable
