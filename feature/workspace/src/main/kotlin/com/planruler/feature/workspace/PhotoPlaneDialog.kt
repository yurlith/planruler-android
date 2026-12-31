package com.planruler.feature.workspace

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.planruler.document.api.CaptureEvidence
import com.planruler.document.api.RenderedPage
import com.planruler.model.DocPoint
import com.planruler.model.ProjectId
import com.planruler.planscale.DrawingUnit
import com.planruler.planscale.PlanScaleSolver
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private fun frame(margin: Double): DoubleArray {
    val end = 1 - margin
    return doubleArrayOf(margin, margin, end, margin, end, end, margin, end)
}

private fun String.mmNumber() = replace(',', '.').toDoubleOrNull()?.takeIf { it in .01..1e7 }

@Composable
internal fun PhotoPlaneDialog(
    page: RenderedPage,
    evidence: CaptureEvidence?,
    words: PlaneWords,
    scaleWords: PhotoScaleWords,
    text: Wt,
    viewModel: WorkspaceViewModel,
    onOpen: (ProjectId) -> Unit,
    onDismiss: () -> Unit,
) {
    val directory = LocalContext.current.filesDir
    val scope = rememberCoroutineScope()
    var xy by rememberSaveable { mutableStateOf(frame(0.0)) }
    var edited by rememberSaveable { mutableStateOf(false) }
    var edges by remember(page) { mutableStateOf<DoubleArray?>(null) }
    var reading by remember(page) { mutableStateOf<PhotoReading?>(null) }
    var searching by remember(page) { mutableStateOf(true) }
    var search by remember(page) { mutableIntStateOf(0) }
    var excluded by remember(page) { mutableStateOf(emptySet<Int>()) }
    var unit by remember(page) { mutableStateOf<DrawingUnit?>(null) }
    var manual by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(page, search) {
        searching = true
        val flat = { list: List<DocPoint> -> list.flatMap { listOf(it.x, it.y) }.toDoubleArray() }
        val frame = if (search > 0) {
            List(4) { i -> DocPoint(xy[i * 2], xy[i * 2 + 1]) }
        } else {
            withContext(Dispatchers.Default) { PhotoSheetEdges.detect(page) }?.also { detected ->
                edges = flat(detected)
                if (!edited) xy = flat(detected)
            }
        }
        val result = viewModel.readPhoto(frame)
        reading = result
        excluded = emptySet()
        unit = null
        // The dimensions show which side is up. A frame the person has set stays as it is.
        if (result != null && !edited) {
            if (frame != null) edges = flat(result.corners)
            xy = flat(result.corners)
        }
        searching = false
    }
    var w by rememberSaveable { mutableStateOf("") }
    var h by rememberSaveable { mutableStateOf("") }
    var ratioText by rememberSaveable { mutableStateOf("1") }
    var autoHeight by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val points = List(4) { i -> DocPoint(xy[i * 2], xy[i * 2 + 1]) }
    val plane = PhotoPlane.from(points)
    val aspect = if (evidence != null) plane?.aspectFromCamera(evidence) else null
    val sheet = edges?.let { e -> xy.indices.all { kotlin.math.abs(e[it] - xy[it]) < .03 } } == true
    val scale = remember(reading, xy, sheet, aspect, excluded, unit) {
        reading?.let { r ->
            PlanScaleSolver.best(points, sheet, aspect, r.plan, r.width, r.height, excluded, unit)
        }
    }
    val automatic = scale != null && !manual
    val width = w.mmNumber()
    val estimate = if (aspect != null && width != null) width / aspect else null
    val height = if (autoHeight) estimate else h.mmNumber()
    val ratio = ratioText.mmNumber()?.takeIf { it in 1.0..1e6 }
    // With a printed ratio the copy keeps the paper size, otherwise it is a 1:1 image of the real area.
    val autoRatio = scale?.ratio?.toDouble() ?: 1.0
    val valid = if (automatic) {
        plane != null && !searching && !requireNotNull(scale).unitUncertain &&
            plane.output(scale.widthMm / autoRatio, scale.heightMm / autoRatio, autoRatio, page.pixelWidth, page.pixelHeight) != null
    } else plane != null && width != null && height != null && ratio != null &&
        plane.output(width, height, ratio, page.pixelWidth, page.pixelHeight) != null
    val presets = listOf(210 to 297, 297 to 420, 420 to 594, 594 to 841, 841 to 1189)
    fun edge(i: Int, j: Int) = kotlin.math.hypot(
        (points[i].x - points[j].x) * page.pixelWidth, (points[i].y - points[j].y) * page.pixelHeight,
    )
    val landscape = aspect?.let { it > 1 } ?: (edge(0, 1) + edge(2, 3) > edge(0, 3) + edge(1, 2))

    var leaving by rememberSaveable { mutableStateOf(false) }
    val changed = edited || unit != null || excluded.isNotEmpty() || w.isNotEmpty() || h.isNotEmpty()

    Dialog(
        // An accidental Back must not throw away the corners that were set by hand.
        onDismissRequest = { if (!busy) { if (changed) leaving = true else onDismiss() } },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        if (leaving) AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(words.leaveTitle) },
            text = { Text(words.leaveText) },
            confirmButton = { TextButton({ leaving = false }, Modifier.testTag("plane-stay")) { Text(words.stay) } },
            dismissButton = { TextButton({ leaving = false; onDismiss() }, Modifier.testTag("plane-leave")) { Text(words.leave) } },
        )
        Surface(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.safeDrawingPadding().imePadding().fillMaxSize().padding(horizontal = 14.dp)) {
                val focus = LocalFocusManager.current
                val fittedHeight = (maxWidth - PhotoSideMargin * 2) * (page.pixelHeight.toFloat() / page.pixelWidth) + PhotoTopMargin * 2
                val preview = minOf(maxHeight - 497.dp, fittedHeight).coerceIn(176.dp, 620.dp)
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(words.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        TextButton(onDismiss, enabled = !busy) { Text(text.cancel) }
                    }
                    Text(words.drag, style = MaterialTheme.typography.bodyMedium)
                    PhotoPlanePicker(
                        page, points, plane,
                        { next -> edited = true; xy = next.flatMap { listOf(it.x, it.y) }.toDoubleArray() }, !busy,
                        if (automatic) requireNotNull(scale).used.map { it.segment } else emptyList(),
                        Modifier.fillMaxWidth().height(preview),
                    )
                    PhotoScalePanel(
                        busy = searching, failed = !searching && scale == null, scale = scale.takeIf { automatic },
                        reading = reading, excluded = excluded, unit = unit, words = scaleWords, enabled = !busy,
                        onExclude = { excluded = it }, onUnit = { unit = it }, onAgain = { search++ },
                    )
                    if (scale != null) TextButton(
                        { manual = !manual }, Modifier.testTag("photo-scale-manual"), enabled = !busy,
                    ) { Text(if (manual) scaleWords.automatic else scaleWords.manual) }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        edges?.let { detected ->
                            FilterChip(
                                selected = xy.contentEquals(detected),
                                onClick = { edited = true; xy = detected; focus.clearFocus() }, enabled = !busy,
                                label = { Text(words.sheet) }, modifier = Modifier.testTag("plane-sheet"),
                            )
                        }
                        OutlinedButton(
                            { edited = true; xy = frame(0.0); focus.clearFocus() }, Modifier.testTag("plane-full"), enabled = !busy,
                            contentPadding = PaddingValues(horizontal = 10.dp),
                        ) { Text(words.full) }
                        if (!automatic) presets.forEachIndexed { i, (short, long) ->
                            val label = "A${4 - i}"
                            val x = if (landscape) long else short
                            val y = if (landscape) short else long
                            FilterChip(
                                selected = !autoHeight && w == x.toString() && h == y.toString(),
                                onClick = { focus.clearFocus(); autoHeight = false; w = x.toString(); h = y.toString() },
                                label = { Text(label) }, enabled = !busy, modifier = Modifier.testTag("plane-$label"),
                            )
                        }
                    }
                    if (!automatic) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        PlaneInput(w, { w = it }, "${words.width}, ${words.mm}", !busy, Modifier.weight(1f).testTag("plane-width"))
                        TextButton(
                            { val before = w; w = h; h = before }, Modifier.width(46.dp).testTag("plane-swap").semantics { contentDescription = words.swap },
                            enabled = !busy && !autoHeight, contentPadding = PaddingValues(0.dp),
                        ) { Text("⇄", style = MaterialTheme.typography.titleLarge) }
                        val display = if (autoHeight) estimate?.let { "≈ %.2f".format(Locale.getDefault(), it) }.orEmpty() else h
                        PlaneInput(display, { h = it }, "${words.height}, ${words.mm}", !busy, Modifier.weight(1f).testTag("plane-height"), readOnly = autoHeight)
                    }
                    if (!automatic) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PlaneInput(ratioText, { ratioText = it }, words.scale, !busy, Modifier.width(126.dp).testTag("plane-ratio"), true)
                        Text(words.format, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    }
                    if (!automatic && (aspect != null || autoHeight)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = autoHeight,
                                onClick = { focus.clearFocus(); autoHeight = !autoHeight },
                                enabled = !busy && (autoHeight || estimate != null),
                                label = { Text(if (autoHeight) words.manual else words.estimate) },
                                modifier = Modifier.testTag("plane-estimate"),
                            )
                            val focal = evidence?.metadata?.focalLength35Mm
                            Text(
                                if (autoHeight) words.approximate else if (focal != null) "EXIF · ${focal.toInt()} ${words.mm} (35 mm)" else "EXIF",
                                style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    val status = when {
                        error -> words.failed
                        plane == null -> words.invalid
                        aspect == null && !automatic -> words.needBoth
                        else -> null
                    }
                    if (status != null) Text(
                        status, style = MaterialTheme.typography.bodySmall,
                        color = if (plane == null || error || autoHeight) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            if (busy || !valid) return@Button
                            busy = true
                            error = false
                            scope.launch {
                                val id = if (automatic) {
                                    val s = requireNotNull(scale)
                                    viewModel.rectifyPhoto(
                                        directory, requireNotNull(plane), s.widthMm / autoRatio, s.heightMm / autoRatio,
                                        autoRatio, false, words.copy, s,
                                    )
                                } else {
                                    viewModel.rectifyPhoto(
                                        directory, requireNotNull(plane), requireNotNull(width), requireNotNull(height),
                                        requireNotNull(ratio), autoHeight, words.copy,
                                    )
                                }
                                busy = false
                                if (id == null) error = true else onOpen(id)
                            }
                        },
                        enabled = valid && !busy,
                        modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth().heightIn(min = 48.dp).testTag("plane-create"),
                    ) {
                        if (busy) CircularProgressIndicator(Modifier.size(23.dp), strokeWidth = 2.dp)
                        else Text(words.create)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaneInput(
    value: String,
    update: (String) -> Unit,
    label: String,
    enabled: Boolean,
    modifier: Modifier,
    ratio: Boolean = false,
    readOnly: Boolean = false,
) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value, { raw -> update(raw.filter { it.isDigit() || it == '.' || it == ',' }.take(11)) },
        label = { Text(label, maxLines = 1) }, singleLine = true, modifier = modifier, enabled = enabled, readOnly = readOnly,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        prefix = if (ratio) ({ Text("1 : ") }) else null,
    )
}
