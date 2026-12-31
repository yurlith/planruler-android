package com.planruler.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.planruler.designsystem.localization.localizedMeasure
import com.planruler.model.AppLanguage
import com.planruler.model.ElbowDimension
import com.planruler.model.PipeCatalogSize
import com.planruler.model.SwissPipeLibrary

/** Shared by the free-standing calculation and the drawing. System/size changes are atomic. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OffsetPipeBar(
    language: AppLanguage,
    selected: PipeCatalogSize?,
    tag: String,
    fallbackSize: String = "",
    nominalSizes: Set<Int>? = null,
    onSelect: (PipeCatalogSize) -> Unit,
) {
    val copy = PipeSizeCopy(language)
    val focus = LocalFocusManager.current
    var showing by rememberSaveable { mutableStateOf(false) }
    var seriesKey by rememberSaveable { mutableStateOf<String?>(null) }
    val sizes = selected?.let { SwissPipeLibrary.sizes(it.familyId, it.variant) }.orEmpty()
        .filter { nominalSizes == null || it.dn in nominalSizes }
    val index = sizes.indexOf(selected)
    fun open(size: PipeCatalogSize?) {
        focus.clearFocus()
        seriesKey = size?.key
        showing = true
    }
    fun step(delta: Int) {
        focus.clearFocus()
        sizes.getOrNull(index + delta)?.let(onSelect)
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (nominalSizes != null && selected != null) {
            Text(copy.physical(selected) + " " + copy.mm, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
        } else TextButton({ open(null) }, Modifier.weight(1f).testTag("$tag-system"), contentPadding = PaddingValues(horizontal = 4.dp)) {
            Text(selected?.let(copy::series) ?: copy.system, style = MaterialTheme.typography.labelMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(" ▾")
        }
        if (selected != null) {
            IconButton({ step(-1) }, enabled = index > 0, modifier = Modifier.testTag("$tag-minus")
                .semantics { contentDescription = copy.smaller }) { Text("−", style = MaterialTheme.typography.titleLarge) }
        }
        OutlinedButton({ open(selected ?: SwissPipeLibrary.catalog.first { it.familyId == "steel" }) },
            Modifier.testTag("$tag-size"), contentPadding = PaddingValues(horizontal = 9.dp),
            shape = MaterialTheme.shapes.medium) {
            Text((selected?.let(copy::dimension) ?: fallbackSize.ifEmpty { copy.diameter }) + " ▾",
                maxLines = 1, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        if (selected != null) {
            IconButton({ step(1) }, enabled = index >= 0 && index < sizes.lastIndex,
                modifier = Modifier.testTag("$tag-plus").semantics { contentDescription = copy.larger }) {
                Text("+", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
    if (!showing) return
    val series = SwissPipeLibrary.entry(seriesKey)
    ModalBottomSheet(onDismissRequest = { showing = false }, modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), dragHandle = null) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (nominalSizes != null) Text(copy.diameter, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                else if (series != null) TextButton({ seriesKey = null }, Modifier.weight(1f).testTag("$tag-other-system"),
                    contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text("‹  " + copy.series(series), maxLines = 2, overflow = TextOverflow.Ellipsis)
                } else Text(copy.system, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton({ showing = false }) { Text(copy.cancel) }
            }
            val items = if (nominalSizes != null) sizes else if (series == null) SwissPipeLibrary.catalog.distinctBy { it.familyId to it.variant }
                .sortedBy { copy.order.indexOf(it.familyId) } else SwissPipeLibrary.sizes(series.familyId, series.variant)
            val columns = if (series == null) 2 else 3
            if (series != null) Text(copy.diameter + "  ·  " + copy.wall, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
            key(seriesKey) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { entry ->
                                val active = if (series == null) selected?.familyId == entry.familyId &&
                                    selected.variant == entry.variant else entry == selected
                                val id = if (series == null) "series-${entry.familyId}-${SwissPipeLibrary.family(entry.familyId)?.variants?.indexOf(entry.variant)}"
                                    else "choose-${entry.size.outsideMm}-${entry.size.wallMm}"
                                Surface(
                                    selected = active,
                                    onClick = {
                                        if (series == null) seriesKey = entry.key else {
                                            showing = false
                                            if (entry != selected) onSelect(entry)
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("$tag-$id"),
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Column(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(6.dp),
                                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(if (series == null) copy.series(entry) else copy.dimension(entry),
                                            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                        if (series != null) Text(copy.physical(entry), style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

class PipeSizeCopy(private val language: AppLanguage) {
    private fun t(ru: String, de: String, pl: String, en: String, fr: String, it: String) = when (language) {
        AppLanguage.RUSSIAN -> ru
        AppLanguage.GERMAN -> de
        AppLanguage.POLISH -> pl
        AppLanguage.ENGLISH -> en
        AppLanguage.FRENCH -> fr
        AppLanguage.ITALIAN -> it
    }
    val system get() = t("Система труб", "Rohrsystem", "System rur", "Pipe system", "Système", "Sistema")
    val mm get() = if (language == AppLanguage.RUSSIAN) "мм" else "mm"
    val cutLength get() = t("Отрезать трубу", "Rohr ablängen", "Przytnij rurę", "Cut pipe to length", "Tube à couper", "Taglia il tubo")
    val forCut get() = t("Указать отвод для реза", "Bogen für Zuschnitt", "Dobierz kolano", "Set elbow for cut", "Choisir le coude", "Scegli la curva")
    val jointGap get() = t("зазор", "Spalt", "luz", "gap", "jeu", "gioco")
    val massPerMetre get() = if (language == AppLanguage.RUSSIAN) "кг/м" else "kg/m"
    val type11 get() = t("Тип 11", "Typ 11", "Typ 11", "Type 11", "Type 11", "Tipo 11")
    val diameter get() = t("Диаметр", "Durchmesser", "Średnica", "Diameter", "Diamètre", "Diametro")
    val smaller get() = t("Размер меньше", "Kleinere Abmessung", "Mniejszy rozmiar", "Previous size", "Taille inférieure", "Misura inferiore")
    val larger get() = t("Размер больше", "Grössere Abmessung", "Większy rozmiar", "Next size", "Taille supérieure", "Misura superiore")
    val cancel get() = t("Отмена", "Abbrechen", "Anuluj", "Cancel", "Annuler", "Annulla")
    val wall get() = t("Стенка, мм", "Wand, mm", "Ścianka, mm", "Wall, mm", "Paroi, mm", "Parete, mm")
    val catalogue get() = t("Z из каталога", "Z aus Katalog", "Z z katalogu", "Catalogue Z", "Z du catalogue", "Z da catalogo")
    val missing get() = t("Нет Z для этого угла и размера. Введите Z вручную.", "Kein Z-Mass für diese Kombination. Z von Hand eingeben.",
        "Brak Z dla tego kąta i rozmiaru. Wpisz Z ręcznie.", "No Z for this size and angle. Enter Z manually.",
        "Z indisponible. Saisissez la cote Z.", "Z non disponibile. Inserire Z manualmente.")
    val manual get() = t("Ввести Z", "Z eingeben", "Wpisz Z", "Enter Z", "Saisir Z", "Inserisci Z")
    val order = listOf("steel", "flowfit", "mapress", "optipress", "optiflex", "mepla-pushfit", "pex", "stainless",
        "copper", "geberit-pe", "silent-db20", "pe-sole")
    fun number(value: Double): String = value.toString().removeSuffix(".0").let {
        if (language == AppLanguage.RUSSIAN || language == AppLanguage.POLISH) it.replace('.', ',') else it
    }
    fun family(id: String): String = when (id) {
        "steel" -> t("Сталь", "Stahl", "Stal", "Steel", "Acier", "Acciaio")
        "stainless" -> t("Нержавеющая сталь", "Chromstahl", "Stal nierdzewna", "Stainless steel", "Inox", "Acciaio inox")
        "copper" -> t("Медь", "Kupfer", "Miedź", "Copper", "Cuivre", "Rame")
        else -> SwissPipeLibrary.family(id)?.name.orEmpty()
    }
    fun variant(raw: String): String = when (raw) {
        "EN 10220 · ŽP" -> "EN 10220"
        "Edelstahl 1.4401" -> family("stainless") + " 1.4401"
        "C-Stahl aussen verzinkt" -> t("Сталь с наружной оцинковкой", raw, "Stal ocynkowana zewnętrznie", "Externally galvanised steel", "Acier zingué extérieur", "Acciaio zincato esterno")
        "PE-Xc flexibel" -> "PE-Xc"
        "Flowpress formstabil" -> "Flowpress"
        "PB flexibel" -> "PB"
        "Ablauf PE-HD" -> "PE-HD"
        "Ablauf PE-HD PN4" -> "PE-HD PN4"
        else -> raw
    }
    /**
     * Library pipes are saved as "Stahl · EN 10220 · ŽP · Ø22.0 × 1.2 mm". Shows such a name in the
     * user's language; a material the user typed is returned as it is.
     */
    fun material(saved: String): String = saved.split(" / ").joinToString(" / ") { part ->
        val family = SwissPipeLibrary.families
            .filter { part.startsWith(it.name + " · ") }
            .maxByOrNull { it.name.length } ?: return@joinToString part
        val rest = part.removePrefix(family.name + " · ")
        val variant = rest.substringBeforeLast(" · Ø", "")
        if (variant !in family.variants) return@joinToString part
        val size = rest.substringAfterLast(" · Ø").replace(Regex("""\.0(?!\d)"""), "")
        "${family(family.id)} · ${variant(variant)} · Ø${localizedMeasure(language, size)}"
    }
    fun series(entry: PipeCatalogSize): String = when (entry.familyId) {
        "steel" -> family("steel") + " EN 10220"
        "mapress" -> "Mapress " + when (entry.variant) {
            "Edelstahl 1.4401" -> "1.4401"
            "C-Stahl aussen verzinkt" -> t("углеродистая сталь", "C-Stahl", "stal węglowa", "carbon steel", "acier carbone", "acciaio al carbonio")
            else -> entry.variant
        }
        "optipress" -> "Nussbaum " + entry.variant.substringBefore(' ')
        "optiflex" -> "Optiflex " + variant(entry.variant)
        "mepla-pushfit" -> "Geberit " + entry.variant
        "geberit-pe" -> "Geberit " + variant(entry.variant)
        "pe-sole" -> entry.variant.removePrefix("HakaGerodur ")
        "pex" -> "PEX · Optiflex"
        else -> family(entry.familyId)
    }
    fun dimension(entry: PipeCatalogSize): String = when {
        entry.familyId == "steel" && entry.dn != null -> "DN ${entry.dn}"
        entry.familyId == "pe-sole" -> "Ø${number(entry.size.outsideMm)} × ${number(entry.size.wallMm)}"
        else -> "Ø${number(entry.size.outsideMm)}"
    }
    fun physical(entry: PipeCatalogSize): String =
        "Ø${number(entry.size.outsideMm)} × ${number(entry.size.wallMm)}"
    fun fitting(elbow: ElbowDimension): String =
        (if (elbow.variant == "Profix") "Profix · " else "") + "Z ${number(elbow.zMm)} $mm · ${elbow.article}"
}
