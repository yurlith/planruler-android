package com.planruler.feature.workspace

import com.planruler.model.AppLanguage
import com.planruler.model.PlanProject
import com.planruler.model.starterTakeoffTemplates

/**
 * New projects receive the starter templates with Russian names. They follow the interface language until
 * the user renames them or measures with them, because from then on they are the user's own project data.
 */
internal fun PlanProject.withLocalizedStarterTemplates(language: AppLanguage): PlanProject {
    val used = measurements.mapNotNullTo(hashSetOf()) { it.templateId }
    val localized = takeoffTemplates.map { template ->
        val copy = starterCopy[template.id]
        if (copy == null || template.id in used) return@map template
        val material = template.takeoff.material
        template.copy(
            name = if (template.name in copy.names) copy.names[language.ordinalInCopy()] else template.name,
            takeoff = if (material in copy.materials) {
                template.takeoff.copy(material = copy.materials[language.ordinalInCopy()])
            } else {
                template.takeoff
            },
        )
    }
    return if (localized == takeoffTemplates) this else copy(takeoffTemplates = localized)
}

private class StarterCopy(val names: List<String>, val materials: List<String>)

private fun AppLanguage.ordinalInCopy(): Int = when (this) {
    AppLanguage.RUSSIAN -> 0
    AppLanguage.ENGLISH -> 1
    AppLanguage.GERMAN -> 2
    AppLanguage.POLISH -> 3
    AppLanguage.FRENCH -> 4
    AppLanguage.ITALIAN -> 5
}

/** Russian comes from the model itself, so an edited starter list cannot drift away from this table. */
private val starterCopy: Map<String, StarterCopy> = starterTakeoffTemplates().mapNotNull { template ->
    val (names, materials) = starterTranslations[template.id] ?: return@mapNotNull null
    template.id to StarterCopy(
        names = listOf(template.name) + names,
        materials = listOf(template.takeoff.material.orEmpty()) + materials,
    )
}.toMap()

/** English, German, Polish, French, Italian. */
private val starterTranslations: Map<String, Pair<List<String>, List<String>>>
    get() = mapOf(
        "plumbing-cold-dn20" to Pair(
            listOf("Cold water DN20", "Kaltwasser DN20", "Zimna woda DN20", "Eau froide DN20", "Acqua fredda DN20"),
            listOf("Cold water pipe", "Kaltwasserrohr", "Rura zimnej wody", "Tube eau froide", "Tubo acqua fredda"),
        ),
        "plumbing-hot-dn20" to Pair(
            listOf("Hot water DN20", "Warmwasser DN20", "Ciepła woda DN20", "Eau chaude DN20", "Acqua calda DN20"),
            listOf("Hot water pipe", "Warmwasserrohr", "Rura ciepłej wody", "Tube eau chaude", "Tubo acqua calda"),
        ),
        "plumbing-sewer-dn50" to Pair(
            listOf("Drainage DN50", "Abwasser DN50", "Kanalizacja DN50", "Évacuation DN50", "Scarico DN50"),
            listOf("Drainage pipe", "Abwasserrohr", "Rura kanalizacyjna", "Tube d’évacuation", "Tubo di scarico"),
        ),
        "heating-supply-dn20" to Pair(
            listOf("Heating — supply DN20", "Heizung — Vorlauf DN20", "Ogrzewanie — zasilanie DN20", "Chauffage — départ DN20", "Riscaldamento — mandata DN20"),
            listOf("Supply pipe", "Vorlaufrohr", "Rura zasilająca", "Tube de départ", "Tubo di mandata"),
        ),
        "heating-return-dn20" to Pair(
            listOf("Heating — return DN20", "Heizung — Rücklauf DN20", "Ogrzewanie — powrót DN20", "Chauffage — retour DN20", "Riscaldamento — ritorno DN20"),
            listOf("Return pipe", "Rücklaufrohr", "Rura powrotna", "Tube de retour", "Tubo di ritorno"),
        ),
        "heating-radiator" to same("Radiator", "Heizkörper", "Grzejnik", "Radiateur", "Radiatore"),
        "electrical-cable" to Pair(
            listOf("Cable route", "Kabeltrasse", "Trasa kablowa", "Chemin de câbles", "Percorso cavi"),
            listOf("Cable", "Kabel", "Kabel", "Câble", "Cavo"),
        ),
        "electrical-socket" to same("Socket outlet", "Steckdose", "Gniazdko", "Prise", "Presa"),
        "electrical-light" to same("Light fitting", "Leuchte", "Oprawa oświetleniowa", "Luminaire", "Apparecchio di illuminazione"),
        "hvac-duct-160" to Pair(
            listOf("Duct Ø160", "Lüftungsrohr Ø160", "Kanał wentylacyjny Ø160", "Gaine Ø160", "Condotto Ø160"),
            listOf("Round duct", "Rundes Lüftungsrohr", "Kanał okrągły", "Gaine ronde", "Condotto circolare"),
        ),
        "hvac-grille" to Pair(
            listOf("Air grille", "Lüftungsgitter", "Kratka wentylacyjna", "Grille d’aération", "Griglia di aerazione"),
            listOf("Ventilation grille", "Lüftungsgitter", "Kratka wentylacyjna", "Grille d’aération", "Griglia di aerazione"),
        ),
        "painting-wall" to Pair(
            listOf("Wall painting", "Wände streichen", "Malowanie ścian", "Peinture des murs", "Tinteggiatura pareti"),
            listOf("Wall paint", "Wandfarbe", "Farba do ścian", "Peinture murale", "Pittura per pareti"),
        ),
        "painting-ceiling" to Pair(
            listOf("Ceiling painting", "Decke streichen", "Malowanie sufitu", "Peinture du plafond", "Tinteggiatura soffitto"),
            listOf("Ceiling paint", "Deckenfarbe", "Farba do sufitu", "Peinture pour plafond", "Pittura per soffitti"),
        ),
        "flooring-tile" to same("Tiles", "Fliesen", "Płytki", "Carrelage", "Piastrelle"),
        "flooring-laminate" to same("Laminate", "Laminat", "Laminat", "Stratifié", "Laminato"),
    )

private fun same(vararg names: String) = names.toList() to names.toList()
