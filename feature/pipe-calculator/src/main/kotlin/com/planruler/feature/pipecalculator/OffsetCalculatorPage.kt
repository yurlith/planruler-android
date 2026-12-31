package com.planruler.feature.pipecalculator

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import com.planruler.designsystem.component.MeasurementNumberField
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.planruler.designsystem.component.drawPipeMouth
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.planruler.designsystem.localization.localizedUi
import com.planruler.designsystem.localization.measured
import com.planruler.model.AppLanguage
import com.planruler.model.IsoOffsetRequest
import com.planruler.model.ElbowCatalog
import com.planruler.model.FittingCatalog
import com.planruler.model.PipeCatalogSize
import com.planruler.model.SwissPipeLibrary
import com.planruler.designsystem.component.OffsetPipeBar
import com.planruler.designsystem.component.FittingBrowser
import com.planruler.designsystem.component.PipeSizeCopy
import com.planruler.pipecalculator.PipeOffsetResult
import com.planruler.pipecalculator.STANDARD_OFFSET_ANGLES
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

private enum class OffsetPanel { MODE, ANGLE, ELBOWS, DETAILS, TABLE }

/** Start with a visible, fully specified DN 50 welded example. Never guess an unknown fitting. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OffsetCalculatorPage(language: AppLanguage, onDrawOffset: (IsoOffsetRequest) -> Unit) {
    val text = OffsetText(language)
    val focus = LocalFocusManager.current
    var mode by rememberSaveable { mutableStateOf(OffsetMode.PLAIN) }
    var offset by rememberSaveable { mutableStateOf("500") }
    var second by rememberSaveable { mutableStateOf("300") }
    var advance by rememberSaveable { mutableStateOf("800") }
    var angle by rememberSaveable { mutableStateOf("45") }
    var fittings by rememberSaveable { mutableStateOf<OffsetFittings?>(OffsetFittings.WELDED_3D) }
    var dn by rememberSaveable { mutableStateOf(50) }
    var takeout by rememberSaveable { mutableStateOf("") }
    var takeoutAngleDeg by rememberSaveable { mutableStateOf<Double?>(null) }
    var gap by rememberSaveable { mutableStateOf(OFFSET_WELD_GAP_MM) }
    var panel by rememberSaveable { mutableStateOf<OffsetPanel?>(null) }
    var pipeKey by rememberSaveable {
        mutableStateOf(SwissPipeLibrary.catalog.singleOrNull { it.familyId == "steel" && it.dn == dn }?.key)
    }
    var leg by rememberSaveable { mutableStateOf<ElbowLeg?>(null) }
    val pipe = SwissPipeLibrary.entry(pipeKey)
    val sizes = PipeSizeCopy(language)
    val rightAngle = rightAngleFor(pipe)
    val form = OffsetForm(mode, offset, second, advance, angle, fittings, dn, takeout, gap, takeoutAngleDeg, pipeKey, leg)
    fun changePipe(next: PipeCatalogSize) {
        val sameSeries = next.familyId == pipe?.familyId && next.variant == pipe.variant
        if (angle == rightAngleFor(pipe)) angle = rightAngleFor(next)
        pipeKey = next.key
        takeout = ""
        takeoutAngleDeg = null
        if (next.familyId == "steel") next.dn?.let { dn = it }
        if (!sameSeries) {
            fittings = when {
                next.familyId == "steel" && next.dn in OFFSET_DIAMETERS -> OffsetFittings.WELDED_3D
                ElbowCatalog.available(next).isNotEmpty() -> OffsetFittings.CATALOGUE
                else -> null
            }
            gap = if (fittings == OffsetFittings.WELDED_3D) OFFSET_WELD_GAP_MM else "0"
        }
    }
    fun changeWeldedSize(value: Int) {
        dn = value
        pipeKey = SwissPipeLibrary.catalog.singleOrNull { it.familyId == "steel" && it.dn == value }?.key
        takeout = ""
        takeoutAngleDeg = null
    }
    val requested = remember(form) { form.calculate() }
    val invalid = (requested as? OffsetOutcome.Invalid)?.field
    // Keep the sketch and centreline live while waiting for a valid allowance for this elbow.
    val invalidFitting = invalid == OffsetField.TAKEOUT || invalid == OffsetField.GAP
    val geometryOnly = fittings == null || invalidFitting
    val outcome = remember(form) { if (invalidFitting) form.copy(fittings = null).calculate() else requested }
    val result = (outcome as? OffsetOutcome.Ready)?.result
    val manualTakeout = result?.let { form.manualTakeoutAt(it.angleDeg) }.orEmpty()
    val catalogueElbow = result?.let { ElbowCatalog.find(pipe, it.angleDeg) }
    val twoLegged = result?.let { ElbowCatalog.findTwoLegged(pipe, it.angleDeg) }
    val fittingLabel = when (fittings) {
        null -> text.chooseElbows
        OffsetFittings.WELDED_3D -> {
            val radius = (outcome as? OffsetOutcome.Ready)?.radiusMm?.let { "R" + sizes.number(it) }.orEmpty()
            "3D $radius · ${sizes.jointGap} ${gap.ifBlank { "?" }} ${text.unit}"
        }
        OffsetFittings.CATALOGUE -> catalogueElbow?.let { sizes.fitting(it) }
            ?: twoLegged?.let { elbow -> if (leg == null) sizes.forCut
                else sizes.fitting(if (leg == ElbowLeg.SHORT) elbow.copy(zMm = requireNotNull(elbow.shortZMm)) else elbow) }
            ?: sizes.manual
        OffsetFittings.CUSTOM -> if (result != null && invalid == OffsetField.TAKEOUT) {
            "Z · ${degrees(result.angleDeg)}° = ?"
        } else "Z = ${manualTakeout.ifEmpty { "—" }} ${text.unit}"
    }

    fun open(next: OffsetPanel) {
        focus.clearFocus()
        panel = next
    }

    val diagram: @Composable (Modifier) -> Unit = { area ->
        if (result != null) {
            val piece = result.cutLengthMm.takeIf { !geometryOnly && (outcome as? OffsetOutcome.Ready)?.hasUsableCut == true }
            OffsetSketch(result, pipe?.size?.outsideMm, text, area.testTag(PipeCalculatorTags.OffsetSketch),
                showCut = piece != null, rolling = mode == OffsetMode.ROLLING)
        } else {
            Box(area, contentAlignment = Alignment.Center) {
                Text(text.modeHint(mode), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
            }
        }
    }
    val settings: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PipeBrand.entries.forEach { brand ->
                val active = PipeBrand.of(pipe) == brand
                FilterChip(active, { focus.clearFocus(); if (!active) changePipe(brand.closestTo(pipe)) },
                    label = { Text(text.brand(brand), Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(if (brand == PipeBrand.STEEL) 1.35f else 1f).testTag("quick-brand-${brand.name}"))
            }
        }
        OffsetPipeBar(language, pipe, "quick-pipe", onSelect = ::changePipe)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton({ open(OffsetPanel.MODE) }, Modifier.weight(1f).testTag(PipeCalculatorTags.OffsetModePicker),
                shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 5.dp)) {
                Text(text.mode(mode) + " ▾", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton({ open(OffsetPanel.ELBOWS) }, Modifier.weight(1.3f).testTag(PipeCalculatorTags.OffsetElbows),
                contentPadding = PaddingValues(horizontal = 6.dp), shape = MaterialTheme.shapes.medium) {
                Text(fittingLabel + " ▾", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    val measures: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OffsetNumberField(offset, { offset = it }, if (mode == OffsetMode.ROLLING) text.rise else text.offset,
                invalid == OffsetField.OFFSET, PipeCalculatorTags.OffsetHeight, Modifier.weight(1f))
            when (mode) {
                OffsetMode.ROLLING -> OffsetNumberField(second, { second = it }, text.side,
                    invalid == OffsetField.SECOND, PipeCalculatorTags.OffsetSecond, Modifier.weight(1f))
                OffsetMode.BY_ADVANCE -> OffsetNumberField(advance, { advance = it }, "X, ${text.unit}",
                    invalid == OffsetField.ADVANCE, PipeCalculatorTags.OffsetAdvance, Modifier.weight(1f))
                OffsetMode.PLAIN -> Unit
            }
        }
        if (mode != OffsetMode.BY_ADVANCE) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("45", rightAngle).forEach { value ->
                    FilterChip(angle == value, { focus.clearFocus(); angle = value },
                        label = { Text(measured("$value°"), fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.weight(1f).testTag(PipeCalculatorTags.offsetAngle(value)))
                }
                val other = angle != "45" && angle != rightAngle
                FilterChip(other, { open(OffsetPanel.ANGLE) },
                    label = { Text(if (other) measured("$angle° ▾") else text.customAngle + " ▾",
                        style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1.65f).testTag("pipe_offset_other_angle"))
            }
        }
    }
    val summary: @Composable (Boolean) -> Unit = { showFacts ->
        QuickOffsetResult(outcome, mode, text, geometryOnly, showFacts,
            onTable = { open(OffsetPanel.TABLE) },
            onDetails = { open(OffsetPanel.DETAILS) },
            onSpecify = {
                if (invalid != OffsetField.GAP && twoLegged != null) {
                    fittings = OffsetFittings.CATALOGUE
                } else if (invalid != OffsetField.GAP && catalogueElbow == null &&
                    pipe?.familyId != "steel" && fittings != OffsetFittings.CUSTOM) {
                    fittings = OffsetFittings.CUSTOM
                    gap = "0"
                }
                open(OffsetPanel.ELBOWS)
            },
            action = if (invalid == OffsetField.GAP) text.gap else sizes.forCut,
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding().padding(horizontal = 12.dp)
        .testTag(PipeCalculatorTags.OffsetPage)) {
        val wide = maxWidth >= 480.dp && maxWidth > maxHeight
        val showSettings = maxHeight >= 300.dp
        val showDiagram = maxHeight >= 260.dp
        val showFacts = maxHeight >= if (wide) 330.dp else 430.dp
        if (wide) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                diagram(Modifier.weight(1f).fillMaxHeight().padding(vertical = 4.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        measures()
                        settings()
                    }
                    summary(showFacts)
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                if (showSettings) settings()
                if (showDiagram) diagram(Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp))
                Column(Modifier.fillMaxWidth().then(if (!showDiagram) Modifier.weight(1f) else Modifier)
                    .verticalScroll(rememberScrollState())) {
                    measures()
                    if (!showSettings) settings()
                }
                summary(showFacts)
            }
        }
    }

    var readingFitting by rememberSaveable { mutableStateOf(false) }
    if (readingFitting && catalogueElbow != null) {
        FittingBrowser(language, pipe, catalogueElbow) { readingFitting = false }
    } else panel?.let { current ->
        ModalBottomSheet(onDismissRequest = { panel = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (current) {
                    OffsetPanel.MODE -> OffsetMode.entries.forEach { candidate ->
                        OutlinedCard(onClick = { mode = candidate; panel = null },
                            modifier = Modifier.fillMaxWidth().testTag(PipeCalculatorTags.offsetMode(candidate.name))) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text((if (mode == candidate) "✓ " else "") + text.mode(candidate),
                                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                                Text(text.modeHint(candidate), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    OffsetPanel.ANGLE -> {
                        Text(text.elbowAngle, style = MaterialTheme.typography.titleLarge)
                        // Every stock angle, and those this very pipe is sold with, such as 88.5° in drainage.
                        (STANDARD_OFFSET_ANGLES + ElbowCatalog.available(pipe).map { it.angleDeg }).distinct().sorted().chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { value ->
                                    val label = angleText(value)
                                    FilterChip(angle == label, { angle = label; panel = null },
                                        label = { Text(measured("$label°")) }, modifier = Modifier.weight(1f).testTag("pipe_offset_preset_$label"))
                                }
                            }
                        }
                        OffsetNumberField(angle, { angle = it }, text.angleDegrees, invalid == OffsetField.ANGLE,
                            PipeCalculatorTags.OffsetCustomAngle, Modifier.fillMaxWidth())
                        if (invalid == OffsetField.ANGLE) Text(text.invalid(invalid), color = MaterialTheme.colorScheme.error)
                    }
                    OffsetPanel.ELBOWS -> {
                        Text(text.fittings, style = MaterialTheme.typography.titleLarge)
                        val kinds = buildList {
                            add(null)
                            if (pipe == null || pipe.familyId == "steel") add(OffsetFittings.WELDED_3D)
                            if (catalogueElbow != null || twoLegged != null) add(OffsetFittings.CATALOGUE)
                            add(OffsetFittings.CUSTOM)
                        }
                        kinds.forEach { kind ->
                            val tag = when (kind) {
                                null -> PipeCalculatorTags.OffsetGeometry
                                OffsetFittings.WELDED_3D -> PipeCalculatorTags.OffsetWelded
                                OffsetFittings.CUSTOM -> PipeCalculatorTags.OffsetManual
                                OffsetFittings.CATALOGUE -> "quick-elbow-catalogue"
                            }
                            FilterChip(fittings == kind, {
                                if (kind != fittings) {
                                    fittings = kind
                                    if (kind == OffsetFittings.WELDED_3D) changeWeldedSize(dn)
                                    gap = if (kind == OffsetFittings.WELDED_3D) OFFSET_WELD_GAP_MM else "0"
                                }
                            }, label = { Text(kind?.let(text::fittings) ?: text.geometryOnly) },
                                modifier = Modifier.fillMaxWidth().testTag(tag))
                        }
                        if (fittings == OffsetFittings.WELDED_3D) {
                            Text("DN $dn" + ((outcome as? OffsetOutcome.Ready)?.radiusMm?.let { " · R ${mm(it)} ${text.unit}" } ?: ""),
                                style = MaterialTheme.typography.titleMedium)
                            OFFSET_DIAMETERS.chunked(4).forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    row.forEach { size ->
                                        FilterChip(dn == size, { changeWeldedSize(size) }, label = { Text(size.toString()) },
                                            modifier = Modifier.weight(1f).testTag(PipeCalculatorTags.offsetDn(size)))
                                    }
                                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        } else if (fittings == OffsetFittings.CATALOGUE) {
                            if (twoLegged != null) {
                                Text(text.whichLeg + " · " + twoLegged.article, style = MaterialTheme.typography.bodyMedium)
                                ElbowLeg.entries.forEach { side ->
                                    val z = if (side == ElbowLeg.SHORT) requireNotNull(twoLegged.shortZMm) else twoLegged.zMm
                                    FilterChip(leg == side, { leg = side },
                                        label = { Text("${text.leg(side)} · Z ${sizes.number(z)} ${sizes.mm}") },
                                        modifier = Modifier.fillMaxWidth().testTag("quick-leg-${side.name}"))
                                }
                            } else if (catalogueElbow == null) Text(sizes.missing, style = MaterialTheme.typography.bodyMedium)
                            else if (FittingCatalog.forElbow(catalogueElbow) == null) {
                                // Drainage bends are not in the supply fitting reference; the article is enough to order.
                                Text(sizes.fitting(catalogueElbow), Modifier.testTag("quick-fitting-article"),
                                    style = MaterialTheme.typography.titleMedium)
                            } else {
                                OutlinedButton({ focus.clearFocus(); readingFitting = true },
                                    Modifier.fillMaxWidth().testTag("quick-fitting-details"), shape = MaterialTheme.shapes.medium) {
                                    Text(sizes.fitting(catalogueElbow) + "   ›")
                                }
                            }
                        } else if (fittings == OffsetFittings.CUSTOM && result != null) {
                            OffsetNumberField(manualTakeout, {
                                takeout = it
                                takeoutAngleDeg = result.angleDeg
                            }, "${text.takeout} · ${degrees(result.angleDeg)}°", invalid == OffsetField.TAKEOUT,
                                PipeCalculatorTags.OffsetTakeout, Modifier.fillMaxWidth())
                        }
                        if (fittings != null) {
                            OffsetNumberField(gap, { gap = it }, text.gap, invalid == OffsetField.GAP,
                                PipeCalculatorTags.OffsetGap, Modifier.fillMaxWidth())
                            if (invalid != null && !(fittings == OffsetFittings.CATALOGUE && invalid == OffsetField.TAKEOUT)) {
                                val limit = if (invalid == OffsetField.TAKEOUT) " Z > 0 ${text.unit}" else ""
                                Text(text.invalid(invalid) + limit, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    OffsetPanel.TABLE -> {
                        Text("${text.table} · " + measured("$angle°"), style = MaterialTheme.typography.titleLarge)
                        Text(listOfNotNull(pipe?.let { sizes.series(it) + " " + sizes.dimension(it) },
                            fittingLabel.takeIf { fittings != null }).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                        val ready = outcome as? OffsetOutcome.Ready
                        if (!geometryOnly && ready != null) Text(ready.smallestOffsetMm?.let { text.smallest(mm(it)) } ?: text.noMinimum,
                            Modifier.testTag("offset-smallest"),
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        OffsetTable(remember(form) { (if (geometryOnly) form.copy(fittings = null) else form).table() }, text,
                            showCut = !geometryOnly, selected = offset.takeIf { mode == OffsetMode.PLAIN }) { value ->
                            // In two planes the row gives the true offset T, so it cannot be typed back into H.
                            if (mode == OffsetMode.PLAIN) { offset = value.toString(); panel = null }
                        }
                    }
                    OffsetPanel.DETAILS -> {
                        Text(text.mode(mode), style = MaterialTheme.typography.titleLarge)
                        remember(form) {
                            // A missing catalogue angle still has valid axes. Never bypass an invalid manual Z or gap.
                            val drawing = if (fittings == OffsetFittings.CATALOGUE && invalid == OffsetField.TAKEOUT)
                                form.copy(fittings = null) else form
                            drawing.drawingRequest()
                        }?.let { request ->
                            Button(
                                onClick = { panel = null; onDrawOffset(request) },
                                modifier = Modifier.fillMaxWidth().testTag(PipeCalculatorTags.OffsetToDrawing),
                            ) { Text(text.newDrawing) }
                        }
                        Text(text.modeHint(mode), style = MaterialTheme.typography.bodyMedium)
                        if (outcome is OffsetOutcome.Ready) {
                            OffsetResultCard(outcome, mode, text, geometryOnly, onUseStockAngle = { stock ->
                                mode = OffsetMode.PLAIN
                                angle = angleText(stock)
                                panel = null
                            })
                            OffsetSketch(outcome.result, pipe?.size?.outsideMm, text, Modifier.fillMaxWidth().height(224.dp),
                                showCut = !geometryOnly && outcome.hasUsableCut, rolling = mode == OffsetMode.ROLLING)
                            Text(text.formula, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (current != OffsetPanel.MODE) {
                    Button({ panel = null }, Modifier.fillMaxWidth().testTag(PipeCalculatorTags.OffsetConfirm),
                        enabled = when (current) {
                            OffsetPanel.ANGLE -> invalid != OffsetField.ANGLE
                            OffsetPanel.ELBOWS -> invalid != OffsetField.TAKEOUT && invalid != OffsetField.GAP
                            else -> true
                        }) { Text(text.done) }
                }
            }
        }
    }
}

@Composable
private fun QuickOffsetResult(
    outcome: OffsetOutcome,
    mode: OffsetMode,
    text: OffsetText,
    geometryOnly: Boolean,
    showFacts: Boolean,
    onTable: () -> Unit,
    onDetails: () -> Unit,
    onSpecify: () -> Unit,
    action: String,
) {
    val result = (outcome as? OffsetOutcome.Ready)?.result
    val error = when {
        outcome is OffsetOutcome.Invalid -> text.invalid(outcome.field)
        !geometryOnly && result != null && !result.hasDisplayableCut ->
            text.tooSmall((outcome as OffsetOutcome.Ready).smallestOffsetMm?.let(::mm))
        !geometryOnly && outcome is OffsetOutcome.Ready && outcome.belowMinimum ->
            text.belowPressMinimum(mm(outcome.result.cutLengthMm), mm(requireNotNull(outcome.minimumCutMm))) +
                " " + text.smallest(mm(requireNotNull(outcome.smallestOffsetMm)))
        else -> null
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag(PipeCalculatorTags.OffsetResult),
        color = if (error != null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
            if (error != null) {
                Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            } else if (result != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (geometryOnly) {
                        Button(onSpecify, Modifier.weight(1f).testTag("quick-specify-fitting"),
                            shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text(action, style = MaterialTheme.typography.labelLarge)
                        }
                    } else Column(Modifier.weight(1f)) {
                        Text(text.cutPiece, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("${mm(result.cutLengthMm)} ${text.unit}", modifier = Modifier.testTag(PipeCalculatorTags.OffsetCutLength),
                            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                    if (mode != OffsetMode.BY_ADVANCE) TextButton(onTable, Modifier.testTag("quick-offset-table"),
                        contentPadding = PaddingValues(horizontal = 6.dp)) { Text(text.table) }
                    TextButton(onDetails, Modifier.testTag(PipeCalculatorTags.OffsetDetails),
                        contentPadding = PaddingValues(horizontal = 6.dp)) { Text(text.details + " ›") }
                }
                if (showFacts) Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOfNotNull(
                        Triple("L", text.shortTravel, result.travelMm),
                        Triple("X", text.shortAdvance, result.advanceMm),
                        if (geometryOnly) null else Triple("Z", text.shortTakeout, result.takeoutMm),
                    ).forEach { (key, label, value) ->
                        Column(Modifier.weight(1f)) {
                            Text("$label $key", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${mm(value)} ${text.unit}", Modifier.testTag("quick-fact-$key"),
                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                val extra = when (mode) {
                    OffsetMode.PLAIN -> ""
                    OffsetMode.BY_ADVANCE -> " · α ${degrees(result.angleDeg)}°"
                    OffsetMode.ROLLING -> " · T ${mm(result.offsetMm)} · β ${degrees(result.rollDeg)}°"
                }
                if (extra.isNotEmpty()) Text(extra.removePrefix(" · "), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun OffsetNumberField(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    error: Boolean,
    tag: String,
    modifier: Modifier,
) {
    MeasurementNumberField(value, onValue, label, modifier.testTag(tag), invalid = error)
}

@Composable
private fun OffsetResultCard(
    outcome: OffsetOutcome.Ready,
    mode: OffsetMode,
    text: OffsetText,
    geometryOnly: Boolean,
    onUseStockAngle: (Double) -> Unit,
) {
    val result = outcome.result
    ElevatedCard(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (geometryOnly || outcome.hasUsableCut) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (geometryOnly) {
                Text(text.geometryOnly, style = MaterialTheme.typography.titleMedium)
            } else if (outcome.hasUsableCut) {
                Text(text.cutPiece, style = MaterialTheme.typography.labelLarge)
                Text(
                    "${mm(result.cutLengthMm)} ${text.unit}",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Black,
                )
            } else {
                Text(
                    if (result.hasDisplayableCut) text.belowPressMinimum(mm(result.cutLengthMm), mm(requireNotNull(outcome.minimumCutMm)))
                    else text.tooSmall(outcome.smallestOffsetMm?.let(::mm)),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            if (mode == OffsetMode.ROLLING) {
                OffsetMetric(text.trueOffset, "${mm(result.offsetMm)} ${text.unit}")
                OffsetMetric(text.roll, "${degrees(result.rollDeg)}°")
            }
            if (mode == OffsetMode.BY_ADVANCE) {
                OffsetMetric(text.exactAngle, "${degrees(result.angleDeg)}°")
            }
            OffsetMetric(text.travel, "${mm(result.travelMm)} ${text.unit}")
            OffsetMetric(text.advance, "${mm(result.advanceMm)} ${text.unit}")
            if (!geometryOnly) {
                OffsetMetric(text.faceToFace, "${mm(result.faceToFaceMm)} ${text.unit}")
                OffsetMetric(
                    text.takeoutEach,
                    "${mm(result.takeoutMm)} ${text.unit}" + (outcome.radiusMm?.let { " (R ${mm(it)})" } ?: ""),
                )
                OffsetMetric(text.gapEach, "${mm(result.jointGapMm)} ${text.unit}")
                outcome.smallestOffsetMm?.let { OffsetMetric(text.minimum, "${mm(it)} ${text.unit}") }
                    ?: Text(text.noMinimum, style = MaterialTheme.typography.bodySmall)
            }
            outcome.nearestStockAngle?.let { stock ->
                if (abs(stock - result.angleDeg) > 0.05) {
                    TextButton(onClick = { onUseStockAngle(stock) }) {
                        Text(text.useStockAngle(measured(angleText(stock))))
                    }
                }
            }
        }
    }
}

@Composable
private fun OffsetTable(rows: List<OffsetTableRow>, text: OffsetText, showCut: Boolean, selected: String?, onPick: (Int) -> Unit) {
    @Composable fun line(cells: List<String>, bold: Boolean, modifier: Modifier) {
        Row(modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            cells.forEachIndexed { index, cell ->
                Text(cell, Modifier.weight(1f), textAlign = if (index == 0) TextAlign.Start else TextAlign.End,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (bold || index == 0 || (showCut && index == cells.lastIndex)) FontWeight.Bold else null)
            }
        }
    }
    Column(Modifier.fillMaxWidth().testTag("offset-table")) {
        line(listOfNotNull(if (selected == null) "T" else "H", "L", "X", text.shortCut.takeIf { showCut }), true, Modifier)
        rows.forEach { row ->
            HorizontalDivider()
            line(listOfNotNull(row.offsetMm.toString(), mm(row.travelMm), mm(row.advanceMm),
                (row.cutMm?.let(::mm) ?: "—").takeIf { showCut }), false,
                Modifier.background(if (selected == row.offsetMm.toString()) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable(enabled = selected != null) { onPick(row.offsetMm) }.testTag("offset-table-${row.offsetMm}"))
        }
    }
}

@Composable
private fun OffsetMetric(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun OffsetSketch(result: PipeOffsetResult, pipeOutsideDiameterMm: Double?, text: OffsetText,
    modifier: Modifier, showCut: Boolean, rolling: Boolean) {
    val pipeColor = Color(0xFF77BEF3)
    val cutColor = MaterialTheme.colorScheme.primary
    val dimensionColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelColor = MaterialTheme.colorScheme.onSurface
    val labelBackdrop = MaterialTheme.colorScheme.surface
    OutlinedCard(
        modifier.testTag("offset-dimensions")
            .semantics { contentDescription = if (showCut) text.sketchDescription else text.travel + " " + mm(result.travelMm) + " ${text.unit}" },
        colors = CardDefaults.outlinedCardColors(containerColor = labelBackdrop),
    ) {
        Canvas(Modifier.fillMaxSize().padding(6.dp)) {
            if (size.height <= 0f || size.width <= 0f) return@Canvas
            val diagramFont = minOf(13.sp.toPx(), size.width / 24f, size.height / 11f)
            val paint = Paint().apply {
                isAntiAlias = true
                textSize = diagramFont
                color = labelColor.toArgb()
            }
            val labelHeight = paint.fontMetrics.let { it.descent - it.ascent }
            val diagram = layoutOffsetDiagram(
                result = result,
                pipeOutsideDiameterMm = pipeOutsideDiameterMm,
                widthPx = size.width,
                heightPx = size.height,
                unitPx = 1.dp.toPx(),
                labelHeightPx = labelHeight,
                textWidth = paint::measureText,
                showCut = showCut,
                texts = OffsetDiagramTexts(
                    cut = "C = ${mm(result.cutLengthMm)}",
                    offset = (if (rolling) "T" else "H") + " = ${mm(result.offsetMm)}",
                    travel = "L = ${mm(result.travelMm)}",
                    advance = "X = ${mm(result.advanceMm)}",
                    angle = "${degrees(result.angleDeg)}°",
                    takeout = "Z = ${mm(result.takeoutMm)}".takeIf { result.takeoutMm > 0.0 },
                ),
            )
            drawOffsetDiagram(diagram, paint, pipeColor, cutColor, dimensionColor, labelBackdrop, labelColor)
        }
    }
}

private fun DrawScope.drawOffsetDiagram(
    diagram: OffsetDiagram,
    paint: Paint,
    pipeColor: Color,
    cutColor: Color,
    dimensionColor: Color,
    labelBackdrop: Color,
    labelColor: Color,
) {
    fun DiagramPoint.offset() = Offset(x, y)
    val pipe = diagram.pipeWidthPx.coerceAtLeast(minOf(8.dp.toPx(), size.height * .18f))
    // The bend is drawn inside the elbow when its length is known, so that the tinted elbow covers it.
    val bend = if (diagram.takeoutPx > 0f) minOf(pipe * 1.25f, diagram.takeoutPx) else pipe * 1.25f
    val body = Path().apply {
        val nodes = listOf(diagram.runIn.a, diagram.sloped.a, diagram.sloped.b, diagram.runOut.b).map { it.offset() }
        moveTo(nodes.first().x, nodes.first().y)
        for (i in 1..2) {
            val p = nodes[i]
            val a = nodes[i - 1] - p
            val b = nodes[i + 1] - p
            val trim = minOf(bend, a.getDistance() * .32f, b.getDistance() * .32f)
            val from = p + a * (trim / a.getDistance().coerceAtLeast(1f))
            val to = p + b * (trim / b.getDistance().coerceAtLeast(1f))
            lineTo(from.x, from.y)
            quadraticBezierTo(p.x, p.y, to.x, to.y)
        }
        lineTo(nodes.last().x, nodes.last().y)
    }
    val start = diagram.runIn.a.offset()
    val end = diagram.runOut.b.offset()
    drawPath(body, dimensionColor, style = Stroke(pipe + 2.dp.toPx()))
    drawPath(body, labelBackdrop, style = Stroke(pipe))
    // The two elbows, to scale, so that it is clear what Z covers and where the pipe begins.
    if (diagram.takeoutPx > 0f) {
        val corners = listOf(diagram.runIn.a, diagram.sloped.a, diagram.sloped.b, diagram.runOut.b).map { it.offset() }
        for (i in 1..2) {
            val p = corners[i]
            val a = corners[i - 1] - p
            val b = corners[i + 1] - p
            val from = p + a * (minOf(diagram.takeoutPx, a.getDistance() * .95f) / a.getDistance().coerceAtLeast(1f))
            val to = p + b * (minOf(diagram.takeoutPx, b.getDistance() * .5f) / b.getDistance().coerceAtLeast(1f))
            val trim = minOf(bend, a.getDistance() * .32f, b.getDistance() * .32f)
            val bendFrom = p + a * (trim / a.getDistance().coerceAtLeast(1f))
            val bendTo = p + b * (trim / b.getDistance().coerceAtLeast(1f))
            val elbow = Path().apply {
                moveTo(from.x, from.y)
                lineTo(bendFrom.x, bendFrom.y)
                quadraticBezierTo(p.x, p.y, bendTo.x, bendTo.y)
                lineTo(to.x, to.y)
            }
            drawPath(elbow, pipeColor, style = Stroke(pipe))
        }
    }
    drawPipeMouth(start, Offset(-1f, 0f), pipe, pipeColor)
    drawPipeMouth(end, Offset(1f, 0f), pipe, pipeColor)
    diagram.cut?.let { piece ->
        drawLine(cutColor.copy(alpha = .45f), piece.a.offset(), piece.b.offset(), strokeWidth = pipe * .75f, cap = StrokeCap.Butt)
        val dx = piece.b.x - piece.a.x
        val dy = piece.b.y - piece.a.y
        val length = hypot(dx, dy).coerceAtLeast(1f)
        val normal = Offset(-dy / length, dx / length) * pipe
        listOf(piece.a, piece.b).forEach { mark ->
            drawLine(cutColor, mark.offset() - normal, mark.offset() + normal, strokeWidth = 2.dp.toPx())
        }
    }
    val sweep = -diagram.angleDeg
    if (diagram.angleRadiusPx > 0f) drawArc(
        dimensionColor,
        startAngle = 0f,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = Offset(diagram.angleCenter.x - diagram.angleRadiusPx, diagram.angleCenter.y - diagram.angleRadiusPx),
        size = Size(diagram.angleRadiusPx * 2, diagram.angleRadiusPx * 2),
        style = Stroke(1.5.dp.toPx()),
    )
    diagram.dimensions.forEach { dimension ->
        dimension.extensions.forEach { drawLine(dimensionColor.copy(alpha = 0.7f), it.a.offset(), it.b.offset(), strokeWidth = 1.dp.toPx()) }
        val a = dimension.line.a.offset()
        val b = dimension.line.b.offset()
        drawLine(dimensionColor, a, b, strokeWidth = 1.5.dp.toPx())
        if (!dimension.ticks) {
            drawArrowHead(a, b, dimensionColor)
            drawArrowHead(b, a, dimensionColor)
        }
    }
    diagram.labels.forEach { label ->
        drawRoundRect(
            labelBackdrop.copy(alpha = 0.92f),
            topLeft = Offset(label.left, label.top),
            size = Size(label.width, label.height),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
        )
        val baseline = label.top + (label.height - (paint.fontMetrics.descent - paint.fontMetrics.ascent)) / 2f - paint.fontMetrics.ascent
        paint.isFakeBoldText = label.kind == DiagramLabelKind.CUT
        paint.color = (if (label.kind == DiagramLabelKind.CUT) cutColor else labelColor).toArgb()
        drawContext.canvas.nativeCanvas.drawText(
            label.text,
            label.left + (label.width - paint.measureText(label.text)) / 2f,
            baseline,
            paint,
        )
    }
    paint.isFakeBoldText = false
}

private fun DrawScope.drawArrowHead(tip: Offset, from: Offset, color: Color) {
    val angle = atan2(tip.y - from.y, tip.x - from.x)
    val length = 7.dp.toPx()
    listOf(angle + 2.7f, angle - 2.7f).forEach { side ->
        drawLine(
            color,
            tip,
            Offset(tip.x + kotlin.math.cos(side) * length, tip.y + kotlin.math.sin(side) * length),
            strokeWidth = 1.5.dp.toPx(),
        )
    }
}

private fun mm(value: Double): String = String.format(Locale.getDefault(), "%.1f", value)

private fun degrees(value: Double): String =
    if (abs(value - Math.round(value)) < 0.05) Math.round(value).toString()
    else String.format(Locale.getDefault(), "%.1f", value)

private class OffsetText(private val language: AppLanguage) {
    val unit = PipeSizeCopy(language).mm
    private fun t(russian: String, english: String) = localizedUi(language, russian, english)
    private fun six(ru: String, en: String, de: String, pl: String, fr: String, it: String) = when (language) {
        AppLanguage.RUSSIAN -> ru
        AppLanguage.ENGLISH -> en
        AppLanguage.GERMAN -> de
        AppLanguage.POLISH -> pl
        AppLanguage.FRENCH -> fr
        AppLanguage.ITALIAN -> it
    }

    fun mode(mode: OffsetMode) = when (mode) {
        OffsetMode.PLAIN -> when (language) {
            AppLanguage.RUSSIAN -> "В одной плоскости"
            AppLanguage.ENGLISH -> "Single plane"
            AppLanguage.GERMAN -> "Eine Ebene"
            AppLanguage.POLISH -> "Jedna płaszczyzna"
            AppLanguage.FRENCH -> "Un seul plan"
            AppLanguage.ITALIAN -> "Un piano"
        }
        OffsetMode.ROLLING -> t("В двух плоскостях", "Rolling offset")
        OffsetMode.BY_ADVANCE -> t("Угол по месту", "Angle from the run")
    }

    fun modeHint(mode: OffsetMode) = when (mode) {
        OffsetMode.PLAIN -> t(
            "Смещение H между осями двух параллельных труб. Для труб одного диаметра можно мерить по верху или по низу.",
            "Offset H between the axes of two parallel pipes. For pipes of one size you can measure top to top or bottom to bottom.",
        )
        OffsetMode.ROLLING -> t(
            "Смещение сразу вверх и в сторону: приложение сложит их в истинное смещение и покажет поворот отводов.",
            "The pipe moves up and sideways at once: both offsets add up to the true offset, and the roll of the elbows is shown.",
        )
        OffsetMode.BY_ADVANCE -> t(
            "Известны смещение и место вдоль трассы: приложение подберёт угол отводов.",
            "The offset and the room along the run are known: the elbow angle is worked out.",
        )
    }

    val chooseElbows get() = when (language) {
        AppLanguage.RUSSIAN -> "Отводы и рез"
        AppLanguage.ENGLISH -> "Elbows & cut"
        AppLanguage.GERMAN -> "Bögen & Zuschnitt"
        AppLanguage.POLISH -> "Kolana i cięcie"
        AppLanguage.FRENCH -> "Coudes et coupe"
        AppLanguage.ITALIAN -> "Curve e taglio"
    }
    val done get() = t("Готово", "Done")
    val newDrawing get() = when (language) {
        AppLanguage.RUSSIAN -> "Новый чертёж в изометрии"
        AppLanguage.ENGLISH -> "New isometric drawing"
        AppLanguage.GERMAN -> "Neue Isometrie"
        AppLanguage.POLISH -> "Nowy rysunek izometryczny"
        AppLanguage.FRENCH -> "Nouveau dessin isométrique"
        AppLanguage.ITALIAN -> "Nuovo disegno isometrico"
    }
    val details get() = when (language) {
        AppLanguage.RUSSIAN -> "Подробно"
        AppLanguage.ENGLISH -> "Details"
        AppLanguage.GERMAN -> "Details"
        AppLanguage.POLISH -> "Szczegóły"
        AppLanguage.FRENCH -> "Détails"
        AppLanguage.ITALIAN -> "Dettagli"
    }
    val geometryOnly get() = when (language) {
        AppLanguage.RUSSIAN -> "Только по осям"
        AppLanguage.ENGLISH -> "Centreline only"
        AppLanguage.GERMAN -> "Nur Achsmasse"
        AppLanguage.POLISH -> "Tylko wymiary w osi"
        AppLanguage.FRENCH -> "Cotes d’axe uniquement"
        AppLanguage.ITALIAN -> "Solo quote in asse"
    }
    val offset get() = t("Смещение H, мм", "Offset H, mm")
    val rise get() = t("Вверх / вниз, мм", "Up / down, mm")
    val side get() = t("В сторону, мм", "Sideways, mm")
    val availableAdvance get() = t("Место вдоль трассы X, мм", "Room along the run X, mm")
    val elbowAngle get() = t("Угол отводов", "Elbow angle")
    val customAngle get() = if (language == AppLanguage.GERMAN) "Winkel" else t("Свой угол", "Other angle")
    val angleDegrees get() = t("Угол, °", "Angle, °")
    val fittings get() = t("Тип отводов", "Elbow type")

    fun fittings(kind: OffsetFittings) = when (kind) {
        OffsetFittings.CATALOGUE -> PipeSizeCopy(language).catalogue
        OffsetFittings.WELDED_3D -> t("Сварные 3D", "Welded 3D")
        OffsetFittings.CUSTOM -> six("Свой размер Z", "Own Z", "Eigenes Z-Mass", "Własny wymiar Z", "Cote Z personnalisée", "Quota Z propria")
    }

    val takeout get() = six("Размер отвода Z, мм", "Elbow Z, mm", "Z-Mass des Bogens, mm", "Wymiar Z kolana, mm", "Cote Z du coude, mm", "Quota Z della curva, mm")
    fun brand(brand: PipeBrand) = when (brand) {
        PipeBrand.NUSSBAUM -> "Nussbaum"
        PipeBrand.GEBERIT -> "Geberit"
        PipeBrand.STEEL -> six("Сварная сталь", "Weld steel", "Schweissstahl", "Stal spawana", "Acier soudé", "Acciaio sald.")
    }
    val noMinimum get() = six(
        "Наименьшая длина трубы между отводами для этой системы неизвестна. Короткие отрезки проверьте по инструкции.",
        "The shortest pipe between elbows is not known for this system. Check short pieces in the manual.",
        "Die kleinste Rohrlänge zwischen den Bögen ist für dieses System nicht bekannt. Kurze Stücke in der Anleitung prüfen.",
        "Najmniejsza długość rury między kolanami dla tego systemu nie jest znana. Krótkie odcinki sprawdź w instrukcji.",
        "La longueur minimale du tube entre les coudes est inconnue pour ce système. Vérifiez les tubes courts dans la notice.",
        "La lunghezza minima del tubo tra le curve non è nota per questo sistema. Verificare i pezzi corti nelle istruzioni.",
    )
    val whichLeg get() = six("Какой стороной отвод стоит к отрезку трубы?", "Which leg faces the cut pipe?",
        "Welcher Schenkel zeigt zum Rohrstück?", "Którym ramieniem kolano jest zwrócone do odcinka rury?",
        "Quel côté du coude est tourné vers le tube coupé ?", "Quale lato della curva è rivolto al tubo tagliato?")
    fun leg(side: ElbowLeg) = when (side) {
        ElbowLeg.SHORT -> six("Короткая сторона", "Short leg", "Kurzer Schenkel", "Krótkie ramię", "Côté court", "Lato corto")
        ElbowLeg.LONG -> six("Длинная сторона", "Long leg", "Langer Schenkel", "Długie ramię", "Côté long", "Lato lungo")
    }
    val table get() = six("Таблица", "Table", "Tabelle", "Tabela", "Tableau", "Tabella")
    val shortCut get() = six("Рез", "Cut", "Zuschnitt", "Cięcie", "Coupe", "Taglio")
    val shortTravel get() = six("По осям", "Centres", "Achsmass", "W osi", "Entraxe", "Interasse")
    val shortAdvance get() = six("Вдоль трассы", "Along run", "Länge", "Wzdłuż", "Avancée", "Lungo")
    val shortTakeout get() = six("Отвод", "Elbow", "Bogen", "Kolano", "Coude", "Curva")
    fun smallest(value: String) = six("Наименьший отступ: $value мм.", "Smallest offset: $value mm.", "Kleinste Etage: $value mm.",
        "Najmniejsza odsadzka: $value mm.", "Plus petite baïonnette : $value mm.", "Sfalsamento minimo: $value mm.")
    val gap get() = t("Зазор на стык, мм", "Gap per joint, mm")
    val cutPiece get() = PipeSizeCopy(language).cutLength
    val trueOffset get() = t("Истинное смещение T", "True offset T")
    val roll get() = t("Поворот плоскости от вертикали", "Roll of the plane from vertical")
    val exactAngle get() = t("Нужный угол отводов", "Required elbow angle")
    val travel get() = t("Между центрами отводов L", "Elbow centre to centre L")
    val advance get() = t("Сдвиг вдоль трассы X", "Advance along the run X")
    val faceToFace get() = t("Между торцами отводов F", "Between elbow ends F")
    val takeoutEach get() = six("Размер одного отвода Z", "Z of one elbow", "Z-Mass eines Bogens", "Wymiar Z jednego kolana", "Cote Z d’un coude", "Quota Z di una curva")
    val gapEach get() = t("Зазор на стык g", "Gap per joint g")
    val minimum get() = t("Минимальный отступ с этими отводами", "Smallest offset with these elbows")
    val sketchDescription get() = t(
        "Схема отступа в масштабе: вставка C, смещение H, между центрами L и сдвиг X.",
        "Offset sketch to scale: piece C, offset H, centre to centre L and advance X.",
    )
    val formula get() = six(
        "L = T / sin α; X = T / tan α; C = L − 2Z − 2g; для сварных 3D-отводов Z = R × tan(α/2). Перед резкой сверьте Z с вашими отводами.",
        "L = T / sin α; X = T / tan α; C = L − 2Z − 2g; for welded 3D elbows Z = R × tan(α/2). Check Z against your actual elbows before cutting.",
        "L = T / sin α; X = T / tan α; C = L − 2Z − 2g; bei 3D-Schweissbögen Z = R × tan(α/2). Z vor dem Zuschnitt an den eigenen Bögen prüfen.",
        "L = T / sin α; X = T / tan α; C = L − 2Z − 2g; dla kolan spawanych 3D Z = R × tan(α/2). Przed cięciem sprawdź wymiar Z swoich kolan.",
        "L = T / sin α ; X = T / tan α ; C = L − 2Z − 2g ; pour des coudes à souder 3D, Z = R × tan(α/2). Vérifiez Z sur vos coudes avant de couper.",
        "L = T / sin α; X = T / tan α; C = L − 2Z − 2g; per curve a saldare 3D Z = R × tan(α/2). Verificare Z sulle proprie curve prima di tagliare.",
    )

    fun tooSmall(minimum: String?) = if (minimum == null) six(
        "Отступ слишком мал: между отводами не остаётся места для трубы. Возьмите угол поменьше или отводы меньшего размера.",
        "The offset is too small: there is no room for a pipe between the elbows. Use a smaller angle or smaller elbows.",
        "Die Etage ist zu klein: Zwischen den Bögen bleibt kein Platz für ein Rohr. Kleineren Winkel oder kleinere Bögen wählen.",
        "Odsadzka jest za mała: między kolanami nie ma miejsca na rurę. Użyj mniejszego kąta lub mniejszych kolan.",
        "La baïonnette est trop petite : il ne reste pas de place pour un tube entre les coudes. Prenez un angle ou des coudes plus petits.",
        "Lo sfalsamento è troppo piccolo: tra le curve non resta spazio per un tubo. Usare un angolo o curve più piccoli.",
    ) else t(
        "Отступ слишком мал для этих отводов — минимум %s мм. Возьмите угол поменьше или отводы меньшего размера.",
        "The offset is too small for these elbows — at least %s mm. Use a smaller angle or smaller elbows.",
    ).format(minimum)

    fun belowPressMinimum(cut: String, minimum: String) = when (language) {
        AppLanguage.RUSSIAN -> "Отрезок $cut мм слишком короткий для пресс-инструмента: между двумя соединениями нужно не меньше $minimum мм."
        AppLanguage.ENGLISH -> "A $cut mm piece is too short for the press tool: at least $minimum mm is needed between two joints."
        AppLanguage.GERMAN -> "Das Rohrstück von $cut mm ist zu kurz zum Verpressen: Zwischen zwei Verbindungen sind mindestens $minimum mm nötig."
        AppLanguage.POLISH -> "Odcinek $cut mm jest za krótki dla zaciskarki: między dwoma złączami potrzeba co najmniej $minimum mm."
        AppLanguage.FRENCH -> "Un tube de $cut mm est trop court pour la pince : il faut au moins $minimum mm entre deux raccords."
        AppLanguage.ITALIAN -> "Un tubo di $cut mm è troppo corto per la pressatrice: servono almeno $minimum mm tra due raccordi."
    }

    fun useStockAngle(angle: String) = t("Взять стандартные отводы %s°", "Use stock %s° elbows").format(angle)

    fun invalid(field: OffsetField) = when (field) {
        OffsetField.OFFSET -> t("Введите смещение больше нуля.", "Enter an offset greater than zero.")
        OffsetField.SECOND -> t("Введите смещение в сторону.", "Enter the sideways offset.")
        OffsetField.ADVANCE -> t(
            "Введите место вдоль трассы X. При очень большом X угол получается меньше 1°.",
            "Enter the room along the run X. A very long X needs an angle under 1°.",
        )
        OffsetField.ANGLE -> t("Угол отводов — от 1 до 90°.", "The elbow angle must be 1 to 90°.")
        OffsetField.TAKEOUT -> six("Введите размер отвода Z.", "Enter the elbow Z.", "Z-Mass des Bogens eingeben.", "Wpisz wymiar Z kolana.", "Saisissez la cote Z du coude.", "Inserire la quota Z della curva.")
        OffsetField.GAP -> t("Введите зазор на стык (0, если зазора нет).", "Enter the gap per joint (0 if there is none).")
    }
}
