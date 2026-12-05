package com.planruler.designsystem.component

import androidx.compose.foundation.BorderStroke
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
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var application by rememberSaveable { mutableStateOf<PipeApplication?>(null) }
    val family = SwissPipeLibrary.family(selected)
    Column(modifier.fillMaxSize().testTag("swiss-pipe-library")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (family != null || onClose != null) PlanRulerIconButton(PlanRulerIcons.Back, words.back, {
                if (family != null) selected = null else onClose?.invoke()
            })
            Text(family?.name ?: words.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("CH", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
        if (family == null) {
            OutlinedTextField(query, { query = it.take(100) }, Modifier.fillMaxWidth().padding(horizontal = 10.dp).testTag("library-search"),
                placeholder = { Text(words.search, style = MaterialTheme.typography.bodyMedium) }, singleLine = true,
                leadingIcon = { Icon(PlanRulerIcons.Search, null) })
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf<PipeApplication?>(null) + PipeApplication.entries).forEach { app ->
                    FilterChip(application == app, { application = app }, { Text(words.application(app)) },
                        modifier = Modifier.testTag("library-filter-${app?.name ?: "ALL"}"))
                }
            }
            val families = SwissPipeLibrary.families.filter {
                (application == null || application in it.applications) &&
                    (it.name + " " + words.subtitle(it) + " " + it.variants.joinToString(" ")).contains(query.trim(), true)
            }
            BoxWithConstraints(Modifier.weight(1f)) {
                LazyVerticalGrid(columns = GridCells.Fixed(if (maxWidth > 600.dp) 3 else 2),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize().testTag("library-families")) {
                    items(families, key = { it.id }) { item ->
                        Surface(onClick = { selected = item.id }, shape = MaterialTheme.shapes.medium,
                            color = if (current.libraryFamilyId == item.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().testTag("library-family-${item.id}")) {
                            Row(Modifier.heightIn(min = 76.dp).padding(6.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                PipeIllustration(Modifier.size(42.dp), Color(item.colorArgb))
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
            key(family.id) { PipeLibraryDetail(family, current, words, onSelect, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun PipeLibraryDetail(family: PipeLibraryFamily, current: IsoPipeSpec, words: LibraryCopy,
    onSelect: ((IsoPipeSpec) -> Unit)?, modifier: Modifier) {
    val same = current.libraryFamilyId == family.id
    var variant by rememberSaveable { mutableStateOf(current.libraryVariant?.takeIf { same && it in family.variants } ?: family.variants.first()) }
    var outside by rememberSaveable { mutableStateOf((current.outsideDiameterMm?.takeIf { same } ?: family.referenceSize?.outsideMm)?.let(::libraryNumber).orEmpty()) }
    var wall by rememberSaveable { mutableStateOf((current.wallThicknessMm?.takeIf { same } ?: family.referenceSize?.wallMm)?.let(::libraryNumber).orEmpty()) }
    var menu by remember { mutableStateOf(false) }
    val spec = SwissPipeLibrary.spec(family, variant, outside, wall, current.system)
    val uri = LocalUriHandler.current
    Column(modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                OutlinedButton({ menu = true }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                    Text(variant, Modifier.weight(1f), maxLines = 2); Text("⌄")
                }
                DropdownMenu(menu, { menu = false }) { family.variants.forEach { value ->
                    DropdownMenuItem(text = { Text(value) }, onClick = { variant = value; menu = false })
                } }
            }
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column {
                    Box(Modifier.fillMaxWidth().height(156.dp)) {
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
                                Text("Ø ${spec?.outsideDiameterMm?.let(::libraryNumber) ?: "—"}", fontWeight = FontWeight.Bold)
                                Canvas(Modifier.size(78.dp).padding(4.dp)) {
                                    val radius = size.minDimension / 2
                                    val ratio = spec?.let { (it.wallThicknessMm!! / it.outsideDiameterMm!!).toFloat() } ?: .16f
                                    drawCircle(Color(family.colorArgb), radius)
                                    drawCircle(Color(0xFF0057FF), radius, style = Stroke(1.dp.toPx()))
                                    drawCircle(Color.White, radius * (1 - ratio * 2))
                                    drawCircle(Color(0xFF0057FF), radius * (1 - ratio * 2), style = Stroke(1.dp.toPx()))
                                }
                                Text("Øi ${spec?.let { libraryNumber(it.outsideDiameterMm!! - 2 * it.wallThicknessMm!!) } ?: "—"}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("e ${spec?.wallThicknessMm?.let(::libraryNumber) ?: "—"} mm", style = MaterialTheme.typography.labelLarge)
                        Text("SDR ${spec?.sdr ?: "—"}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(outside, { outside = it.take(12) }, Modifier.weight(1f).testTag("library-outside"),
                    label = { Text(words.outside) }, suffix = { Text("mm") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = outside.isNotEmpty() && spec == null)
                OutlinedTextField(wall, { wall = it.take(12) }, Modifier.weight(1f).testTag("library-wall"),
                    label = { Text(words.wall) }, suffix = { Text("mm") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = wall.isNotEmpty() && spec == null)
            }
            Text(if (family.referenceSize != null) words.reference else words.manual, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            family.source?.let { source -> TextButton({ uri.openUri(source) }, contentPadding = PaddingValues(0.dp)) { Text(words.source) } }
        }
        if (onSelect != null) Button({ spec?.let(onSelect) }, enabled = spec != null,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp).testTag("library-use"), shape = MaterialTheme.shapes.medium) {
            Text(words.use)
        }
    }
}

private fun libraryNumber(value: Double) = String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')

private class LibraryCopy(private val language: AppLanguage) {
    private fun t(ru: String, en: String, de: String, pl: String, fr: String, it: String) = when (language) {
        AppLanguage.RUSSIAN -> ru; AppLanguage.ENGLISH -> en; AppLanguage.GERMAN -> de
        AppLanguage.POLISH -> pl; AppLanguage.FRENCH -> fr; AppLanguage.ITALIAN -> it
    }
    val title get() = t("Библиотека труб", "Pipe library", "Rohrbibliothek", "Biblioteka rur", "Bibliothèque de tubes", "Libreria tubi")
    val back get() = t("Назад", "Back", "Zurück", "Wstecz", "Retour", "Indietro")
    val search get() = t("Система, материал", "System, material", "System, Werkstoff", "System, materiał", "Système, matériau", "Sistema, materiale")
    val noResults get() = t("Ничего не найдено", "No matching systems", "Keine Systeme gefunden", "Brak systemów", "Aucun système trouvé", "Nessun sistema trovato")
    val outside get() = t("Наружный Ø", "Outside Ø", "Aussen-Ø", "Zewnętrzna Ø", "Ø extérieur", "Ø esterno")
    val wall get() = t("Стенка", "Wall", "Wand", "Ścianka", "Paroi", "Parete")
    val source get() = t("Каталог производителя ↗", "Manufacturer catalog ↗", "Herstellerkatalog ↗", "Katalog producenta ↗", "Catalogue fabricant ↗", "Catalogo produttore ↗")
    val manual get() = t("Введите размеры из паспорта трубы. Фитинги подбираются по конкретной системе.", "Enter dimensions from the pipe datasheet. Match fittings to the specific system.", "Masse aus dem Rohrdatenblatt eingeben. Fittings nach dem konkreten System wählen.", "Wpisz wymiary z karty rury. Dobierz złączki do konkretnego systemu.", "Saisissez les cotes de la fiche du tube. Choisissez les raccords du système précis.", "Inserisci le quote della scheda del tubo. Scegli raccordi del sistema specifico.")
    val reference get() = t("Пример из каталога: GEROtherm KIT 32 × 3,0 · SDR11. Другой размер вводится вручную.", "Catalog example: GEROtherm KIT 32 × 3.0 · SDR11. Enter other sizes manually.", "Katalogbeispiel: GEROtherm KIT 32 × 3,0 · SDR11. Andere Masse manuell eingeben.", "Przykład katalogowy: GEROtherm KIT 32 × 3,0 · SDR11. Inne wymiary wpisz ręcznie.", "Exemple catalogue : GEROtherm KIT 32 × 3,0 · SDR11. Autres cotes à saisir.", "Esempio catalogo: GEROtherm KIT 32 × 3,0 · SDR11. Altre quote manuali.")
    val use get() = t("Использовать в трассе", "Use in drawing", "In Leitung verwenden", "Użyj na trasie", "Utiliser dans le tracé", "Usa nel percorso")
    val standardDimensions get() = t("Размеры стандартных деталей", "Standard fitting dimensions", "Masse der Normbauteile", "Wymiary kształtek normowych", "Cotes des pièces normalisées", "Quote dei pezzi standard")
    fun subtitle(f: PipeLibraryFamily): String = when (f.id) {
        "steel" -> t("Чёрная / оцинкованная", "Black / galvanised", "Schwarz / verzinkt", "Czarna / ocynkowana", "Noir / galvanisé", "Nero / zincato")
        "stainless" -> t("Нержавеющая сталь", "Stainless steel", "Edelstahl", "Stal nierdzewna", "Acier inoxydable", "Acciaio inox")
        "geberit-pe", "silent-db20" -> application(PipeApplication.DRAINAGE)
        "pe-sole" -> "Sole · GEROtherm"
        else -> f.variants.joinToString(" / ")
    }
    fun application(app: PipeApplication?): String = when (app) {
        null -> t("Все", "All", "Alle", "Wszystkie", "Tous", "Tutti")
        PipeApplication.WATER -> t("Вода", "Water", "Wasser", "Woda", "Eau", "Acqua")
        PipeApplication.HEATING -> t("Отопление", "Heating", "Heizung", "Ogrzewanie", "Chauffage", "Riscaldamento")
        PipeApplication.DRAINAGE -> t("Слив", "Drainage", "Ablauf", "Odpływ", "Évacuation", "Scarico")
        PipeApplication.BRINE -> "Sole"
    }
}
