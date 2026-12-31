package com.planruler.designsystem.component

import android.content.Context
import android.os.Build
import android.view.WindowInsets as PlatformInsets
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.planruler.designsystem.icon.PlanRulerIcons
import com.planruler.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [initialKind] sets the opening filter. [eligibleArticles] constrains every path, including
 * favourites and related angles. The caller navigates to the next step in [onPick]. */
@Composable
fun FittingBrowser(
    language: AppLanguage,
    pipe: PipeCatalogSize? = null,
    elbow: ElbowDimension? = null,
    initialQuery: String = "",
    initialKind: FittingKind? = null,
    eligibleArticles: Set<String>? = null,
    onPick: ((Fitting) -> Unit)? = null,
    onClose: () -> Unit,
) {
    val words = remember(language) { FittingCopy(language) }
    // On Android 15 a full-width Compose dialog can measure its content against
    // the physical display while the window itself excludes the system bars.
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val availableHeight = remember(configuration, density, context) {
        if (Build.VERSION.SDK_INT >= 30) {
            val metrics = context.getSystemService(WindowManager::class.java).currentWindowMetrics
            val bars = metrics.windowInsets.getInsets(PlatformInsets.Type.systemBars() or PlatformInsets.Type.displayCutout())
            with(density) { (metrics.bounds.height() - bars.top - bars.bottom).toDp() }
        } else configuration.screenHeightDp.dp
    }
    val preferences = LocalContext.current.getSharedPreferences("planruler-fitting-library", Context.MODE_PRIVATE)
    var saved by remember { mutableStateOf(preferences.getStringSet("saved", emptySet()).orEmpty().toSet()) }
    var article by rememberSaveable { mutableStateOf(elbow?.article) }
    val all by produceState<List<Fitting>?>(null, elbow) {
        value = withContext(Dispatchers.Default) {
            if (elbow != null) FittingCatalog.entries else FittingCatalog.search()
        }
    }
    fun back() {
        if (article != null && elbow == null) article = null else onClose()
    }
    fun toggle(item: Fitting) {
        saved = if (item.id in saved) saved - item.id else saved + item.id
        preferences.edit().putStringSet("saved", saved).apply()
    }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top).height(availableHeight).testTag("fitting-browser")) {
            val rows = remember(all, eligibleArticles) {
                if (eligibleArticles == null) all else all?.filter { it.article in eligibleArticles }
            }
            val active = rows?.firstOrNull { it.article == article && (elbow == null || it.matches(elbow)) }
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            val choose = onPick?.let { pick ->
                { item: Fitting ->
                    if (eligibleArticles == null || item.article in eligibleArticles) {
                        focus.clearFocus()
                        keyboard?.hide()
                        pick(item)
                    }
                }
            }
            Column(Modifier.fillMaxSize().imePadding()) {
                if (rows == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (active != null) {
                    FittingDetail(active, words, active.id in saved, { toggle(active) }, ::back,
                        alternatives = if (elbow == null) rows.orEmpty() else emptyList(),
                        onSwitch = { article = it.article }, onPick = choose)
                } else {
                    holder.SaveableStateProvider("fittings") {
                        FittingList(rows, pipe, words, initialQuery, initialKind, eligibleArticles != null,
                            saved, ::toggle, onClose, choose) {
                            focus.clearFocus()
                            keyboard?.hide()
                            article = it.article
                        }
                    }
                }
            }
            BackHandler { back() }
        }
    }
}

@Composable
private fun ColumnScope.FittingList(
    all: List<Fitting>, pipe: PipeCatalogSize?, words: FittingCopy, initialQuery: String,
    initialKind: FittingKind?, restricted: Boolean, saved: Set<String>, toggle: (Fitting) -> Unit,
    close: () -> Unit, onPick: ((Fitting) -> Unit)?, open: (Fitting) -> Unit,
) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun hideKeyboard() { focus.clearFocus(); keyboard?.hide() }
    val initial = remember(pipe) { FittingCatalog.seriesFor(pipe) }
    val seriesList = remember(all) { all.distinctBy { it.series } }
    val kinds = remember(all) { FittingKind.entries.filter { type -> all.any { it.kind == type } } }
    // The search index uses manufacturer-qualified IDs, while the editor passes article numbers.
    val allowedIds = remember(all, restricted) { if (restricted) all.mapTo(mutableSetOf()) { it.id } else null }
    val savedIds = remember(saved, allowedIds) { allowedIds?.intersect(saved) ?: saved }
    var seriesId by rememberSaveable { mutableStateOf(seriesList.firstOrNull { it.series == initial }?.id) }
    val series = seriesList.firstOrNull { it.id == seriesId }
    var diameter by rememberSaveable { mutableStateOf(pipe?.size?.outsideMm?.takeIf { d -> !restricted || all.any { d in it.diameters } }) }
    var kind by rememberSaveable(initialKind) { mutableStateOf(initialKind?.takeIf { it in kinds } ?: kinds.singleOrNull()) }
    var angle by rememberSaveable { mutableStateOf<Double?>(null) }
    var nominal by rememberSaveable { mutableStateOf<Int?>(null) }
    var pressure by rememberSaveable { mutableStateOf<Int?>(null) }
    var favourites by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val listState = rememberLazyListState()
    fun reset() {
        query = ""; seriesId = null; diameter = null; kind = kinds.singleOrNull(); angle = null; favourites = false
        nominal = null; pressure = null
        hideKeyboard()
    }
    // Returning from a detail must keep both the filters and the exact list position.
    var lastFilter by rememberSaveable { mutableStateOf("") }
    val filter = listOf(query, kind, seriesId, diameter, angle, favourites, nominal, pressure).joinToString("|")
    LaunchedEffect(filter) {
        if (filter != lastFilter) listState.scrollToItem(0)
        lastFilter = filter
    }
    val searchIds = if (favourites) savedIds else allowedIds
    val result = remember(filter, searchIds, series) {
        FittingCatalog.search(query, kind, series?.series, diameter, angle, searchIds, nominal, pressure)
    }
    val options = remember(all, kind, seriesId, favourites, saved) {
        all.filter { (kind == null || kind == it.kind) && (series == null || it.series == series.series) &&
            (!favourites || it.id in saved) }
    }
    val diameters = remember(options) { options.flatMap { it.diameters }.distinct().sorted() }
    val angles = remember(options, diameter) {
        options.filter { diameter == null || diameter in it.diameters }.mapNotNull { it.angle }.distinct().sorted()
    }
    val dirty = query.isNotBlank() || kind != kinds.singleOrNull() || series != null || diameter != null ||
        angle != null || favourites || nominal != null || pressure != null
    Row(Modifier.fillMaxWidth().padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(close, Modifier.testTag("fitting-back")) { Icon(PlanRulerIcons.Back, words.back) }
        if (onPick != null) Column(Modifier.weight(1f)) {
            Text(words.pickFitting, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(words.isometry + " · " + result.size, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else Text(words.fittings + " · " + result.size, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        FilterChip(favourites, { hideKeyboard(); if (favourites) favourites = false else { reset(); favourites = true } },
            { Text("★ " + words.saved, style = MaterialTheme.typography.labelMedium) }, Modifier.testTag("fitting-saved"))
    }
    OutlinedTextField(query, { query = it.take(100) }, Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("fitting-search"),
        singleLine = true, placeholder = { Text(words.search, maxLines = 1, style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(PlanRulerIcons.Search, null) },
        trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(PlanRulerIcons.Close, words.reset) } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { hideKeyboard() }),
        shape = MaterialTheme.shapes.medium)
    if (kinds.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        (listOf(null) + kinds).forEach { type ->
            FilterChip(kind == type, {
                hideKeyboard()
                kind = if (kind == type) null else type
                angle = null; nominal = null; pressure = null
            }, label = { Text(words.kind(type)) }, modifier = Modifier.testTag("fitting-kind-" + (type?.name ?: "ALL")))
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Selector(series?.let { words.series(it) } ?: words.system, seriesList, series, words.kind(null),
            { it.manufacturer + " · " + words.series(it) }, "series", Modifier.weight(1.55f)) {
            hideKeyboard(); seriesId = it?.id; angle = null; nominal = null; pressure = null
            if (it != null && all.none { f -> f.series == it.series && diameter in f.diameters }) diameter = null
        }
        Selector(diameter?.let { "Ø" + words.sizes.number(it) } ?: "Ø " + words.sizes.mm,
            diameters, diameter, words.kind(null), { "Ø " + words.sizes.number(it) }, "diameter", Modifier.weight(1f)) {
            hideKeyboard(); diameter = it; angle = null; nominal = null
        }
        if (angles.isNotEmpty() || angle != null) Selector(angle?.let { words.sizes.number(it) + "°" } ?: words.angle,
            angles, angle, words.kind(null), { words.sizes.number(it) + "°" }, "angle", Modifier.weight(1f)) {
            hideKeyboard(); angle = it
        }
        if (dirty) IconButton({ reset() }, Modifier.size(42.dp).testTag("fitting-reset")) {
            Icon(PlanRulerIcons.Close, words.reset)
        }
    }
    if (kind == FittingKind.FLANGE) {
        val available = options.filter { diameter == null || diameter in it.diameters }
        val dn = available.filter { pressure == null || it.hasPressure(requireNotNull(pressure)) }
            .flatMap { it.nominalSizes }.distinct().sorted()
        val pn = listOf(6, 10, 16).filter { value -> available.any { it.hasPressure(value) } }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Selector(nominal?.let { "DN $it" } ?: "DN", dn, nominal, words.kind(null), { "DN $it" },
                "dn", Modifier.weight(1f)) { hideKeyboard(); nominal = it }
            pn.forEach { value ->
                FilterChip(pressure == value, { hideKeyboard(); pressure = if (pressure == value) null else value
                    if (pressure != null && available.none { nominal in it.nominalSizes && it.hasPressure(value) }) nominal = null
                }, { Text("PN $value", style = MaterialTheme.typography.labelMedium) }, Modifier.testTag("fitting-pn-$value"))
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    if (result.isEmpty()) {
        Column(Modifier.fillMaxWidth().weight(1f).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (favourites && savedIds.isEmpty()) words.emptySaved else words.noResults)
            if (all.isEmpty()) TextButton(close) { Text(words.back) }
            else TextButton({ reset() }) { Text(words.reset) }
        }
    } else LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("fitting-results"), state = listState,
        contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        items(result, key = { it.id }) { row ->
            FittingRow(row, words, row.id in saved, { toggle(row) }, { open(row) }, onPick)
        }
    }
}

@Composable
private fun <T: Any> Selector(
    title: String, options: List<T>, selected: T?, all: String, label: (T) -> String, tag: String,
    modifier: Modifier, choose: (T?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton({ expanded = true }, Modifier.fillMaxWidth().testTag("fitting-$tag"),
            shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 6.dp)) {
            Text(title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
            Icon(PlanRulerIcons.Down, null, Modifier.size(16.dp))
        }
        DropdownMenu(expanded, { expanded = false }, Modifier.heightIn(max = 360.dp)) {
            (listOf(null) + options).forEach { item ->
                DropdownMenuItem(text = { Text(item?.let(label) ?: all) }, onClick = { expanded = false; choose(item) },
                    modifier = Modifier.testTag("fitting-$tag-" + (item?.let(label) ?: "ALL")),
                    trailingIcon = { if (item == selected) Icon(PlanRulerIcons.Check, null) })
            }
        }
    }
}

@Composable
internal fun SaveFitting(row: Fitting, words: FittingCopy, saved: Boolean, toggle: () -> Unit) {
    val action = if (saved) words.unsave else words.save
    IconButton(toggle, Modifier.testTag("fitting-star-" + row.article).semantics { contentDescription = action }) {
        Text(if (saved) "★" else "☆", style = MaterialTheme.typography.headlineSmall,
            color = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FittingRow(
    row: Fitting, words: FittingCopy, saved: Boolean, toggle: () -> Unit, open: () -> Unit,
    onPick: ((Fitting) -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = open, Modifier.fillMaxWidth().testTag("fitting-" + row.article),
        shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, colors.outlineVariant), color = colors.surface) {
        Row(Modifier.padding(start = 12.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(words.name(row) + "   " + words.diameter(row), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(row.manufacturer + " " + words.series(row) + " · " + row.article, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                val extra = words.connection(row)
                if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                val summary = row.keySizes().joinToString("   ") { it + " " + words.sizes.number(row.dimensions.getValue(it)) }
                val missingZ = onPick != null && row.dimensions.keys.none { it.startsWith("Z") }
                Text((if (missingZ) "Z —   " else "") + summary + " " + words.sizes.mm,
                    style = MaterialTheme.typography.labelLarge, color = colors.primary)
            }
            if (onPick == null) SaveFitting(row, words, saved, toggle)
            else Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.End) {
                SaveFitting(row, words, saved, toggle)
                FilledTonalButton({ onPick(row) },
                    Modifier.widthIn(max = 104.dp).testTag("fitting-pick-" + row.article),
                    shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Text(words.pick, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

internal fun Fitting.keySizes(): List<String> =
    (listOf("Z", "Z1", "Z2", "Z3", "H", "D", "L", "L1") + dimensions.keys)
        .distinct().filter { it in dimensions }.take(3)
