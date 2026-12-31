package com.planruler.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer

enum class FittingKind { FLANGE, ELBOW, REDUCER, TEE, COUPLING }

/** d values follow the manufacturer's order. In a tee the middle port is the branch.
 * Case matters: L, l and H, h are different dimensions. All linear dimensions are mm.
 */
@Serializable
data class Fitting(
    val family: String,
    val variant: String,
    val kind: FittingKind,
    val article: String,
    val source: String,
    val diameters: List<Double>,
    val angle: Double? = null,
    val dimensions: Map<String, Double>,
    val connection: String? = null,
    val dn: Int? = null,
    val pn: Int? = null,
    val holes: String? = null,
    val thread: String? = null,
    val dnOptions: List<Int> = emptyList(),
    val dnSource: String? = null,
) {
    val manufacturer get() = if (family == "optipress" || family == "optiflex") "Nussbaum" else "Geberit"
    val id get() = "$manufacturer:$article"
    val series get() = family to variant
    val endType get() = connection?.substringAfterLast(' ')?.takeUnless { it.startsWith("PN") }
    val isSpigot get() = endType == "SPIGOT"
    val nominalSizes get() = dnOptions.ifEmpty { listOfNotNull(dn) }
    val pressure get() = pn?.toString() ?: connection?.takeIf { it.startsWith("PN") }?.substringBefore(' ')?.removePrefix("PN")
    fun hasPressure(value: Int) = pressure?.split('/')?.contains(value.toString()) == true

    /**
     * The two run sockets of a tee with equal run sizes are mirror images, so their Z must agree.
     * Nussbaum publishes 84242.48 with the branch and run values exchanged: 40/40/45, although its
     * own L1 = L2 = 66 and L3 = 65 require 40/45/40. Keep the published figures for reference but
     * never cut from them.
     */
    val hasConflictingRunZ get() = kind == FittingKind.TEE && diameters.first() == diameters.last() &&
        "Z3" in dimensions && dimensions["Z1"] != dimensions["Z3"]

    // An insert end cannot be treated as a second socket for a cut calculation.
    fun matches(elbow: ElbowDimension) = kind == FittingKind.ELBOW && !isSpigot &&
        article == elbow.article && angle == elbow.angleDeg && family == elbow.family &&
        variant == elbow.variant && diameters.all { it == elbow.outsideMm } && dimensions["Z"] == elbow.zMm
}

object FittingCatalog {
    private val json = Json { ignoreUnknownKeys = true }
    val entries: List<Fitting> by lazy {
        listOf("geberit", "nussbaum").flatMap { brand ->
            val path = "/planruler/catalog/$brand-fittings.json"
            val raw = checkNotNull(javaClass.getResourceAsStream(path)) { "Missing $path" }
                .bufferedReader().use { it.readText() }
            json.decodeFromString<List<Fitting>>(raw)
        }.sortedWith(compareBy({ it.kind }, { it.manufacturer != "Nussbaum" }, { it.family != "optipress" },
            { it.family }, { it.variant }, { it.endType != null }, { it.endType },
            { it.diameters.firstOrNull() }, { it.angle }, { it.diameters.getOrNull(1) }, { it.article }))
    }
    private val index by lazy { entries.map { row -> SearchRow(row) } }

    fun forElbow(elbow: ElbowDimension) = entries.singleOrNull { it.matches(elbow) }

    fun seriesFor(pipe: PipeCatalogSize?): Pair<String, String>? =
        pipe?.takeIf { it in SwissPipeLibrary.catalog }?.let(ElbowCatalog::fittingSeries)

    fun search(
        query: String = "",
        kind: FittingKind? = null,
        series: Pair<String, String>? = null,
        outsideMm: Double? = null,
        angle: Double? = null,
        saved: Set<String>? = null,
        nominal: Int? = null,
        pressure: Int? = null,
    ): List<Fitting> {
        val request = Request(query)
        return index.filter { item ->
            val row = item.fitting
            (kind == null || row.kind == kind) && (series == null || row.series == series) &&
                (outsideMm == null || outsideMm in row.diameters) &&
                (angle == null || row.angle == angle) && (saved == null || row.id in saved) &&
                (nominal == null || nominal in row.nominalSizes) && (pressure == null || row.hasPressure(pressure)) &&
                request.matches(item)
        }.map { it.fitting }
    }

    private val synonyms = mapOf(
        FittingKind.ELBOW to "отводы угол колено bogen winkel elbow bend kolano kolana coude curva",
        FittingKind.REDUCER to "переходы редукция редуктор reduktion reduzierstück übergang reducer reduction redukcja zwężka réduction riduzione",
        FittingKind.TEE to "тройники t-stück t-stueck tstück tee trojnik trójnik té diramazione abzweig",
        FittingKind.COUPLING to "муфта муфты muffe kupplung coupling socket mufa manchon manicotto",
        FittingKind.FLANGE to "фланец фланцы flansch flange kołnierz bride flangia",
    )
    private fun normalized(value: String) = Normalizer.normalize(value.lowercase().replace('ł', 'l').replace("ß", "ss"),
        Normalizer.Form.NFD).replace(marks, "").replace(',', '.')
    private val marks = Regex("\\p{M}+")
    private val xSeparator = Regex("(?<=\\d)\\s*[xх×*/]\\s*(?=\\d)")
    private val zTerm = Regex("""\b(?:zet|z)[\s-]*(?:mass|maß|masse|масс|размер)\b""")
    private val numberSpace = Regex("""\b(dn|pn|d|z|h|l|b)\s*[:=]?\s*(?=\d)""")
    private val portGroup = Regex("""\d+(?:\.\d+)?(?:\s*[xх×*/]\s*\d+(?:\.\d+)?)+""")
    private val tokenSeparators = Regex("""[\s;]+""")
    private val boltPattern = Regex("""(\d+)\s*[×xх]\s*[ø⌀]\s*(\d+(?:\.\d+)?)""")
    private val pressureGroup = Regex("""\bpn\s*(\d+(?:\s*/\s*\d+)+)""")

    private class SearchRow(val fitting: Fitting) {
        val compact = fitting.article.filter(Char::isDigit)
        val holesCode = fitting.holes?.let { normalized(it).replace(boltPattern, "holes$1:$2") }
        val words = normalized(with(fitting) {
            val aliases = when {
                family == "mapress" && variant.startsWith("Edelstahl") -> "chromstahl inox нержавейка"
                family == "optiflex" && variant == "Profix" -> "pex pe-xc pb pe-rt"
                else -> ""
            }
            val end = when (endType) {
                "SPIGOT" -> "Einsteckende вставной spigot króciec"
                "BLIND" -> "глухой заглушка Blindflansch blind ślepy"
                "LOOSE" -> "свободный Losflansch loose luźny"
                "STUB", "COLLAR" -> "бурт Bund stub collar kołnierz"
                "UNION" -> "американка разъёмное разъемное Verschraubung union śrubunek"
                else -> ""
            }
            val brand = if (manufacturer == "Nussbaum") "нусбаум нуссбаум" else "геберит"
            "$manufacturer $brand $family $variant $aliases $end ${thread.orEmpty()} " + synonyms.getValue(kind)
        })
    }

    private class Request(query: String) {
        private val raw = normalized(query.trim()).replace(zTerm, "z")
            .replace(boltPattern, "holes$1:$2")
            .replace(pressureGroup) { group -> group.groupValues[1].split('/').joinToString(" ") { "pn" + it.trim() } }
            .replace(portGroup) { group -> "d" + group.value.replace(xSeparator, " d") }
            .replace(Regex("""\s*°"""), "°").replace(Regex("""[ø⌀]\s*"""), "d")
            .replace(Regex("""(?<=\d)\s*(мм|mm)\b"""), "")
        private val terms = raw.replace(Regex("""\bd\s*d(?=\d)"""), "d").replace(numberSpace, "$1").split(tokenSeparators)
            .filterNot { it in listOf("", "mm", "мм", "art", "art.", "артикул", "x", "×") }
        private val sizes = terms.mapNotNull { term ->
            term.removePrefix("d").toDoubleOrNull()?.takeIf {
                it in 0.0..999.0 && (term.startsWith("d") || it !in listOf(15.0, 30.0, 45.0, 60.0, 88.5, 90.0))
            }
        }.groupingBy { it }.eachCount()
        fun matches(item: SearchRow): Boolean = with(item.fitting) {
            if (terms.isEmpty()) return true
            // Multiple port sizes are a multiset, so 22 × 15 × 22 cannot find a two-port fitting.
            if (sizes.any { (size, count) -> count > diameters.count { it == size } }) return false
            return terms.all { term ->
                val number = term.toDoubleOrNull()
                when {
                    term.startsWith("holes") -> term == item.holesCode
                    term.endsWith("°") -> angle != null && term.dropLast(1).toDoubleOrNull() == angle
                    term.startsWith("dn") -> term.substring(2).toIntOrNull() in nominalSizes
                    term.startsWith("pn") -> term.substring(2).toIntOrNull()?.let(::hasPressure) == true
                    term.startsWith("k") && term.drop(1).toDoubleOrNull() != null ->
                        holes != null && (dimensions["K"] ?: dimensions["k"]) == term.drop(1).toDouble()
                    term.startsWith("d") && term.drop(1).toDoubleOrNull() != null -> term.drop(1).toDouble() in diameters
                    term == "z" -> dimensions.keys.any { it.startsWith("Z") }
                    term in listOf("h", "b", "l", "z1", "z2", "z3") -> term.uppercase() in dimensions
                    term.first() in "zhlb" && term.drop(1).toDoubleOrNull() != null ->
                        dimensions[term.take(1).uppercase()] == term.drop(1).toDouble()
                    term.count(Char::isDigit) >= 4 && term.all { it.isDigit() || it == '.' } ->
                        item.compact.startsWith(term.filter(Char::isDigit)) || variant.contains(term)
                    number != null -> number in diameters || number == angle
                    else -> item.words.contains(term) || article.contains(term, true)
                }
            }
        }
    }
}
