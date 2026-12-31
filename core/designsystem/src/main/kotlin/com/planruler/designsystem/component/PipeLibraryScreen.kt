package com.planruler.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.planruler.designsystem.icon.PlanRulerIcons
import com.planruler.model.*
import java.util.Locale

/** Shared by the drawing editor and the independent pipe reference screen. */
@Composable
fun PipeLibraryScreen(
    language: AppLanguage,
    modifier: Modifier = Modifier,
    current: IsoPipeSpec = IsoPipeSpec(),
    onSelect: ((IsoPipeSpec) -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    onStandardDimensions: (() -> Unit)? = null,
) {
    val words = LibraryCopy(language)
    val fittings = remember(language) { FittingCopy(language) }
    var browser by rememberSaveable { mutableStateOf(false) }
    var matchedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var application by rememberSaveable { mutableStateOf<PipeApplication?>(null) }
    val family = SwissPipeLibrary.family(selected)
    BackHandler(enabled = family != null && !browser) { selected = null }
    if (browser) FittingBrowser(language, initialQuery = query) { browser = false }
    Column(modifier.fillMaxSize().testTag("swiss-pipe-library")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (family != null || onClose != null) PlanRulerIconButton(PlanRulerIcons.Back, words.back, {
                if (family != null) selected = null else onClose?.invoke()
            })
            Text(family?.let { words.sizes.family(it.id) } ?: fittings.pipes, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (family == null) FilledTonalButton({ focus.clearFocus(); keyboard?.hide(); browser = true },
                Modifier.testTag("library-fittings"), shape = MaterialTheme.shapes.medium) {
                Icon(PlanRulerIcons.Ruler, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(fittings.fittings + " · Z")
            } else Text("CH", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
        if (family == null) {
            OutlinedTextField(query, { query = it.take(100) }, Modifier.fillMaxWidth().padding(horizontal = 10.dp).testTag("library-search"),
                placeholder = { Text(fittings.search, style = MaterialTheme.typography.bodyMedium) }, singleLine = true,
                trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(PlanRulerIcons.Close, fittings.reset) } },
                leadingIcon = { Icon(PlanRulerIcons.Search, null) })
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf<PipeApplication?>(null) + PipeApplication.entries).forEach { app ->
                    FilterChip(application == app, { application = app }, { Text(words.application(app)) },
                        modifier = Modifier.testTag("library-filter-${app?.name ?: "ALL"}"))
                }
            }
            val matches = remember(query, language, application) {
                SwissPipeLibrary.families.filter { application == null || application in it.applications }
                    .associateWith { f -> matchingPipes(f, query, words) }.filterValues { it.isNotEmpty() }
            }
            val families = matches.keys.toList()
            if (query.isNotBlank()) {
                val count by produceState<Int?>(null, query) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { FittingCatalog.search(query).size }
                }
                if ((count ?: 0) > 0) TextButton({ focus.clearFocus(); keyboard?.hide(); browser = true },
                    Modifier.fillMaxWidth().testTag("library-fitting-results")) {
                    Text(fittings.fittings + " · " + count)
                    Icon(PlanRulerIcons.Forward, null, Modifier.size(16.dp))
                }
            }
            BoxWithConstraints(Modifier.weight(1f)) {
                LazyVerticalGrid(columns = GridCells.Fixed(if (maxWidth > 600.dp) 3 else 2),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize().testTag("library-families")) {
                    items(families, key = { it.id }) { item ->
                        Surface(onClick = {
                            focus.clearFocus(); keyboard?.hide()
                            matchedKey = if (query.isBlank()) null else matches[item]?.let { rows ->
                                rows.singleOrNull()?.key ?: rows.firstOrNull()?.takeIf { rows.size < SwissPipeLibrary.catalog.count { it.familyId == item.id } }?.key
                            }
                            selected = item.id
                        }, shape = MaterialTheme.shapes.medium,
                            color = if (current.libraryFamilyId == item.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().testTag("library-family-${item.id}")) {
                            Row(Modifier.heightIn(min = 76.dp).padding(6.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                PipeIllustration(Modifier.size(42.dp), Color(item.colorArgb))
                                Column(Modifier.weight(1f)) {
                                    Text(words.sizes.family(item.id), style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(words.subtitle(item), style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                if (families.isEmpty()) Text(words.noResults, Modifier.padding(16.dp))
            }
            onStandardDimensions?.let { action ->
                OutlinedButton(action, Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).testTag("library-standard-dimensions"), shape = MaterialTheme.shapes.medium) {
                    Text(words.standardDimensions)
                }
            }
        } else {
            val initial = SwissPipeLibrary.entry(matchedKey)?.let { SwissPipeLibrary.spec(it, current.system) } ?: current
            key(family.id) { PipeLibraryDetail(family, initial, words, onSelect?.let { action -> { spec -> focus.clearFocus(); keyboard?.hide(); action(spec) } }, Modifier.weight(1f)) }
        }
    }
}

private fun matchingPipes(family: PipeLibraryFamily, query: String, words: LibraryCopy): List<PipeCatalogSize> {
    val terms = query.lowercase().replace(',', '.').replace("ø", "").replace("×", " ")
        .replace(Regex("(?<=\\d)[xх](?=\\d)"), " ").trim().split(Regex("\\s+"))
    val name = (family.id + " " + family.name + " " + words.sizes.family(family.id)).lowercase()
    return SwissPipeLibrary.catalog.filter { pipe ->
        pipe.familyId == family.id && terms.all { term ->
            val number = term.toDoubleOrNull()
            when {
                term.isBlank() || term in listOf("mm", "мм", "x", "х") -> true
                term.length >= 4 && pipe.article?.replace(".", "") == term.replace(".", "") -> true
                number != null && term.length < 5 -> number == pipe.size.outsideMm || number == pipe.size.wallMm
                else -> term in name || pipe.variant.contains(term, true) || words.sizes.variant(pipe.variant).contains(term, true) ||
                    words.sizes.series(pipe).contains(term, true) || words.application(family.applications.singleOrNull()).contains(term, true)
            }
        }
    }
}

@Composable
private fun PipeLibraryDetail(family: PipeLibraryFamily, current: IsoPipeSpec, words: LibraryCopy,
    onSelect: ((IsoPipeSpec) -> Unit)?, modifier: Modifier) {
    val same = current.libraryFamilyId == family.id
    var variant by rememberSaveable { mutableStateOf(current.libraryVariant?.takeIf { same && it in family.variants } ?: family.variants.first()) }
    val entries = SwissPipeLibrary.sizes(family.id, variant)
    val initial = entries.firstOrNull { same && it.size.outsideMm == current.outsideDiameterMm && it.size.wallMm == current.wallThicknessMm }
        ?: entries.firstOrNull { it.size.outsideMm == 20.0 } ?: entries.first()
    var outside by rememberSaveable { mutableStateOf((current.outsideDiameterMm?.takeIf { same } ?: initial.size.outsideMm).let(::libraryNumber)) }
    var wall by rememberSaveable { mutableStateOf((current.wallThicknessMm?.takeIf { same } ?: initial.size.wallMm).let(::libraryNumber)) }
    var custom by rememberSaveable { mutableStateOf(same && entries.none { it.size.outsideMm == current.outsideDiameterMm && it.size.wallMm == current.wallThicknessMm }) }
    var menu by remember { mutableStateOf(false) }
    val spec = SwissPipeLibrary.spec(family, variant, outside, wall, current.system)
    val entry = spec?.let(SwissPipeLibrary::entryFor)
    val fittingWords = remember(words.language) { FittingCopy(words.language) }
    val hasFittings by produceState(false, entry) {
        val series = FittingCatalog.seriesFor(entry)
        value = entry != null && series != null && kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            FittingCatalog.entries.any { it.series == series && entry.size.outsideMm in it.diameters }
        }
    }
    var browser by rememberSaveable { mutableStateOf(false) }
    var article by rememberSaveable { mutableStateOf<String?>(null) }
    val elbows = ElbowCatalog.available(entry).sortedBy { it.angleDeg }
    if (browser) FittingBrowser(words.language, entry, elbows.firstOrNull { it.article == article }) { browser = false }
    val uri = LocalUriHandler.current
    Column(modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                OutlinedButton({ menu = true }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                    Text(words.sizes.variant(variant), Modifier.weight(1f), maxLines = 2); Text("⌄")
                }
                DropdownMenu(menu, { menu = false }) { family.variants.forEach { value ->
                    DropdownMenuItem(text = { Text(words.sizes.variant(value)) }, onClick = {
                        val next = SwissPipeLibrary.sizes(family.id, value).let { sizes -> sizes.firstOrNull { libraryNumber(it.size.outsideMm) == outside } ?: sizes.first() }
                        variant = value; outside = libraryNumber(next.size.outsideMm); wall = libraryNumber(next.size.wallMm); custom = false; menu = false
                    })
                } }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(words.chooseSize, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                if (hasFittings && entry != null) FilledTonalButton({ article = null; browser = true }, Modifier.testTag("library-size-fittings"),
                    shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Text(fittingWords.fittings + " · " + words.sizes.dimension(entry))
                }
            }
            entries.chunked(3).forEach { group -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                group.forEach { entry ->
                    val d = libraryNumber(entry.size.outsideMm); val e = libraryNumber(entry.size.wallMm)
                    val active = !custom && outside == d && wall == e
                    Surface(onClick = { outside = d; wall = e; custom = false },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("library-size-$d-$e"),
                        shape = MaterialTheme.shapes.small,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Ø ${words.sizes.number(entry.size.outsideMm)}", style = MaterialTheme.typography.labelLarge)
                            Text("× ${words.sizes.number(entry.size.wallMm)} ${words.sizes.mm}" + (entry.size.sdr?.let { " · SDR$it" } ?: ""), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
            } }
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column {
                    Box(Modifier.fillMaxWidth().height(132.dp)) {
                        Canvas(Modifier.fillMaxSize()) {
                            val step = 16.dp.toPx()
                            var x = -size.height * 2
                            while (x < size.width + size.height * 2) {
                                drawLine(Color(0xFFD5E4FF), Offset(x, 0f), Offset(x + size.height * 1.73f, size.height), .5.dp.toPx())
                                drawLine(Color(0xFFD5E4FF), Offset(x, 0f), Offset(x - size.height * 1.73f, size.height), .5.dp.toPx())
                                x += step * 2
                            }
                        }
                        Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            PipeIllustration(Modifier.weight(1.3f).fillMaxHeight(), Color(family.colorArgb),
                                wallRatio = spec?.let { (it.wallThicknessMm!! / it.outsideDiameterMm!!).toFloat() } ?: .16f)
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Ø ${spec?.outsideDiameterMm?.let(words.sizes::number) ?: "—"}", fontWeight = FontWeight.Bold)
                                Canvas(Modifier.size(64.dp).padding(4.dp)) {
                                    val radius = size.minDimension / 2
                                    val ratio = spec?.let { (it.wallThicknessMm!! / it.outsideDiameterMm!!).toFloat() } ?: .16f
                                    drawCircle(Color(family.colorArgb), radius)
                                    drawCircle(Color(0xFF0057FF), radius, style = Stroke(1.dp.toPx()))
                                    drawCircle(Color.White, radius * (1 - ratio * 2))
                                    drawCircle(Color(0xFF0057FF), radius * (1 - ratio * 2), style = Stroke(1.dp.toPx()))
                                }
                                val inner = spec?.let { it.outsideDiameterMm!! - 2 * it.wallThicknessMm!! }
                                Text("Øi ${inner?.let { words.sizes.number(kotlin.math.round(it * 100) / 100) } ?: "—"}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("e ${spec?.wallThicknessMm?.let(words.sizes::number) ?: "—"} ${words.sizes.mm}", style = MaterialTheme.typography.labelLarge)
                        Text("SDR ${spec?.sdr ?: "—"}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            spec?.catalogArticle?.let { Text("Art. $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("library-article")) }
            if (elbows.isNotEmpty()) {
                Text(words.elbows, style = MaterialTheme.typography.titleSmall)
                elbows.forEach { elbow ->
                    OutlinedButton({
                        // Drainage bends are not in the supply fitting reference: open the manufacturer's page.
                        if (FittingCatalog.forElbow(elbow) == null) runCatching { uri.openUri(elbow.source) }
                        else { article = elbow.article; browser = true }
                    },
                        modifier = Modifier.fillMaxWidth().testTag("library-z-${elbow.angleDeg}"),
                        shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("${words.sizes.number(elbow.angleDeg)}°", fontWeight = FontWeight.Bold)
                        Text(words.sizes.fitting(elbow), Modifier.weight(1f).padding(horizontal = 8.dp),
                            style = MaterialTheme.typography.labelMedium)
                        Icon(PlanRulerIcons.Forward, null, Modifier.size(16.dp))
                    }
                }
            }
            TextButton({ custom = !custom }, Modifier.testTag("library-custom"), contentPadding = PaddingValues(0.dp)) { Text(words.custom) }
            if (custom) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(outside, { outside = it.take(12) }, Modifier.weight(1f).testTag("library-outside"),
                    label = { Text(words.outside) }, suffix = { Text(words.sizes.mm) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = outside.isNotEmpty() && spec == null)
                OutlinedTextField(wall, { wall = it.take(12) }, Modifier.weight(1f).testTag("library-wall"),
                    label = { Text(words.wall) }, suffix = { Text(words.sizes.mm) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = wall.isNotEmpty() && spec == null)
            }
            (spec?.catalogSource ?: initial.source).let { source -> TextButton({ uri.openUri(source) }, contentPadding = PaddingValues(0.dp)) { Text(words.source) } }
        }
        if (onSelect != null) Button({ spec?.let(onSelect) }, enabled = spec != null,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp).testTag("library-use"), shape = MaterialTheme.shapes.medium) {
            Text(words.use)
        }
    }
}

private fun libraryNumber(value: Double) = String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')

private class LibraryCopy(val language: AppLanguage) {
    val sizes = PipeSizeCopy(language)
    private fun t(ru: String, en: String, de: String, pl: String, fr: String, it: String) = when (language) {
        AppLanguage.RUSSIAN -> ru; AppLanguage.ENGLISH -> en; AppLanguage.GERMAN -> de
        AppLanguage.POLISH -> pl; AppLanguage.FRENCH -> fr; AppLanguage.ITALIAN -> it
    }
    val title get() = t("Библиотека труб", "Pipe library", "Rohrbibliothek", "Biblioteka rur", "Bibliothèque de tubes", "Libreria tubi")
    val elbows get() = t("Отводы для этого размера", "Elbows for this size", "Bögen für diese Grösse", "Kolana do tego rozmiaru", "Coudes pour cette dimension", "Curve per questa misura")
    val back get() = t("Назад", "Back", "Zurück", "Wstecz", "Retour", "Indietro")
    val search get() = t("Система, материал", "System, material", "System, Werkstoff", "System, materiał", "Système, matériau", "Sistema, materiale")
    val noResults get() = t("Ничего не найдено", "No matching systems", "Keine Systeme gefunden", "Brak systemów", "Aucun système trouvé", "Nessun sistema trovato")
    val outside get() = t("Наружный Ø", "Outside Ø", "Aussen-Ø", "Zewnętrzna Ø", "Ø extérieur", "Ø esterno")
    val wall get() = t("Стенка", "Wall", "Wand", "Ścianka", "Paroi", "Parete")
    val chooseSize get() = t("Выберите размер трубы", "Choose pipe size", "Rohrmass wählen", "Wybierz rozmiar rury", "Choisissez la dimension", "Scegli la dimensione")
    val custom get() = t("Свой размер", "Custom dimensions", "Eigene Masse", "Własne wymiary", "Dimensions personnalisées", "Dimensioni personalizzate")
    val source get() = t("Каталог производителя ↗", "Manufacturer catalog ↗", "Herstellerkatalog ↗", "Katalog producenta ↗", "Catalogue fabricant ↗", "Catalogo produttore ↗")
    val manual get() = t("Введите размеры из паспорта трубы. Фитинги подбираются по конкретной системе.", "Enter dimensions from the pipe datasheet. Match fittings to the specific system.", "Masse aus dem Rohrdatenblatt eingeben. Fittings nach dem konkreten System wählen.", "Wpisz wymiary z karty rury. Dobierz złączki do konkretnego systemu.", "Saisissez les cotes de la fiche du tube. Choisissez les raccords du système précis.", "Inserisci le quote della scheda del tubo. Scegli raccordi del sistema specifico.")
    val reference get() = t("Пример из каталога: GEROtherm KIT 32 × 3,0 · SDR11. Другой размер вводится вручную.", "Catalog example: GEROtherm KIT 32 × 3.0 · SDR11. Enter other sizes manually.", "Katalogbeispiel: GEROtherm KIT 32 × 3,0 · SDR11. Andere Masse manuell eingeben.", "Przykład katalogowy: GEROtherm KIT 32 × 3,0 · SDR11. Inne wymiary wpisz ręcznie.", "Exemple catalogue : GEROtherm KIT 32 × 3,0 · SDR11. Autres cotes à saisir.", "Esempio catalogo: GEROtherm KIT 32 × 3,0 · SDR11. Altre quote manuali.")
    val use get() = t("Использовать в трассе", "Use in drawing", "In Leitung verwenden", "Użyj na trasie", "Utiliser dans le tracé", "Usa nel percorso")
    val standardDimensions get() = t("Размеры стандартных деталей", "Standard fitting dimensions", "Masse der Normbauteile", "Wymiary kształtek normowych", "Cotes des pièces normalisées", "Quote dei pezzi standard")
    fun subtitle(f: PipeLibraryFamily): String = when (f.id) {
        "steel" -> "EN 10220 · ŽP"
        "stainless" -> t("Нержавеющая сталь", "Stainless steel", "Edelstahl", "Stal nierdzewna", "Acier inoxydable", "Acciaio inox")
        "geberit-pe", "silent-db20" -> application(PipeApplication.DRAINAGE)
        "pe-sole" -> application(PipeApplication.BRINE) + " · GEROtherm"
        else -> f.variants.joinToString(" / ") { sizes.variant(it) }
    }
    fun application(app: PipeApplication?): String = when (app) {
        null -> t("Все", "All", "Alle", "Wszystkie", "Tous", "Tutti")
        PipeApplication.WATER -> t("Вода", "Water", "Wasser", "Woda", "Eau", "Acqua")
        PipeApplication.HEATING -> t("Отопление", "Heating", "Heizung", "Ogrzewanie", "Chauffage", "Riscaldamento")
        PipeApplication.DRAINAGE -> t("Слив", "Drainage", "Ablauf", "Odpływ", "Évacuation", "Scarico")
        PipeApplication.BRINE -> "Sole"
    }
}
