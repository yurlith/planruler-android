package com.planruler.feature.pipecalculator

import android.graphics.Paint
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.text.style.TextOverflow
import com.planruler.designsystem.component.OffsetPipeProfile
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
import com.planruler.model.AppLanguage
import com.planruler.model.IsoOffsetRequest
import com.planruler.model.ElbowCatalog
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

private enum class OffsetPanel { MODE, ANGLE, ELBOWS, DETAILS }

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
    val pipe = SwissPipeLibrary.entry(pipeKey)
    val sizes = PipeSizeCopy(language)
    val form = OffsetForm(mode, offset, second, advance, angle, fittings, dn, takeout, gap, takeoutAngleDeg, pipeKey)
    fun changePipe(next: PipeCatalogSize) {
        val sameSeries = next.familyId == pipe?.familyId && next.variant == pipe.variant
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
    val fittingLabel = when (fittings) {
        null -> text.chooseElbows
        OffsetFittings.WELDED_3D -> {
            val radius = (outcome as? OffsetOutcome.Ready)?.radiusMm?.let { "R" + sizes.number(it) }.orEmpty()
            "3D $radius · ${sizes.jointGap} ${gap.ifBlank { "?" }} ${text.unit}"
        }
        OffsetFittings.CATALOGUE -> catalogueElbow?.let { sizes.fitting(it) } ?: sizes.manual
        OffsetFittings.CUSTOM -> if (result != null && invalid == OffsetField.TAKEOUT) {
            "A (Z) · ${degrees(result.angleDeg)}° = ?"
        } else "A = ${manualTakeout.ifEmpty { "—" }} ${text.unit}"
    }

    fun open(next: OffsetPanel) {
        focus.clearFocus()
        panel = next
    }

    val diagram: @Composable (Modifier) -> Unit = { area ->
        if (result != null) {
            val piece = result.cutLengthMm.takeIf { !geometryOnly && (outcome as? OffsetOutcome.Ready)?.hasUsableCut == true }
            val cut = piece?.let { "${mm(it)} ${text.unit}" }
            OutlinedCard(area.testTag(PipeCalculatorTags.OffsetSketch),
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                OffsetPipeProfile(Modifier.fillMaxSize().padding(4.dp), result.angleDeg, pipe?.size?.outsideMm,
                    piece?.div(result.travelMm), cut, if (cut != null) "${text.cutPiece} $cut" else sizes.forCut)
            }
        } else {
            Box(area, contentAlignment = Alignment.Center) {
                Text(text.modeHint(mode), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
            }
        }
    }
    val settings: @Composable () -> Unit = {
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
                listOf("45", "90").forEach { value ->
                    FilterChip(angle == value, { focus.clearFocus(); angle = value },
                        label = { Text("$value°", fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.weight(1f).testTag(PipeCalculatorTags.offsetAngle(value)))
                }
                val other = angle != "45" && angle != "90"
                FilterChip(other, { open(OffsetPanel.ANGLE) },
                    label = { Text(if (other) "$angle° ▾" else text.customAngle + " ▾",
                        style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1.65f).testTag("pipe_offset_other_angle"))
            }
        }
    }
    val summary: @Composable () -> Unit = {
        QuickOffsetResult(outcome, mode, text, geometryOnly,
            onDetails = { open(OffsetPanel.DETAILS) },
            onSpecify = {
                if (invalid != OffsetField.GAP && catalogueElbow == null &&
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
        if (wide) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                diagram(Modifier.weight(1f).fillMaxHeight().padding(vertical = 4.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        measures()
                        settings()
                    }
                    summary()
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
                summary()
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
                        STANDARD_OFFSET_ANGLES.chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { value ->
                                    val label = angleText(value)
                                    FilterChip(angle == label, { angle = label; panel = null },
                                        label = { Text("$label°") }, modifier = Modifier.weight(1f).testTag("pipe_offset_preset_$label"))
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
                            if (catalogueElbow != null) add(OffsetFittings.CATALOGUE)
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
                            if (catalogueElbow == null) Text(sizes.missing, style = MaterialTheme.typography.bodyMedium)
                            else {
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
                                val limit = if (invalid == OffsetField.TAKEOUT) " A (Z) > 0 ${text.unit}" else ""
                                Text(text.invalid(invalid) + limit, color = MaterialTheme.colorScheme.error)
                            }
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
    onDetails: () -> Unit,
    onSpecify: () -> Unit,
    action: String,
) {
    val result = (outcome as? OffsetOutcome.Ready)?.result
    val error = when {
        outcome is OffsetOutcome.Invalid -> text.invalid(outcome.field)
        !geometryOnly && result != null && !result.hasDisplayableCut -> text.tooSmall(mm(result.minimumOffsetMm))
        !geometryOnly && outcome is OffsetOutcome.Ready && outcome.belowMinimum ->
            text.belowPressMinimum(mm(outcome.result.cutLengthMm), mm(requireNotNull(outcome.minimumCutMm)))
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
                    TextButton(onDetails, modifier = Modifier.testTag(PipeCalculatorTags.OffsetDetails)) { Text(text.details + " ›") }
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
                    else text.tooSmall(mm(result.minimumOffsetMm)),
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
                OffsetMetric(text.minimum, "${mm(result.minimumOffsetMm)} ${text.unit}")
            }
            outcome.nearestStockAngle?.let { stock ->
                if (abs(stock - result.angleDeg) > 0.05) {
                    TextButton(onClick = { onUseStockAngle(stock) }) {
                        Text(text.useStockAngle(angleText(stock)))
                    }
                }
            }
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
                ),
            )
            drawOffsetDiagram(diagram, paint, pipeColor, cutColor, dimensionColor, labelBackdrop)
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
) {
    fun DiagramPoint.offset() = Offset(x, y)
    val pipe = diagram.pipeWidthPx.coerceAtLeast(minOf(8.dp.toPx(), size.height * .18f))
    val body = Path().apply {
        val nodes = listOf(diagram.runIn.a, diagram.sloped.a, diagram.sloped.b, diagram.runOut.b).map { it.offset() }
        moveTo(nodes.first().x, nodes.first().y)
        for (i in 1..2) {
            val p = nodes[i]
            val a = nodes[i - 1] - p
            val b = nodes[i + 1] - p
            val trim = minOf(pipe * 1.25f, a.getDistance() * .32f, b.getDistance() * .32f)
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
        drawArrowHead(a, b, dimensionColor)
        drawArrowHead(b, a, dimensionColor)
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
        AppLanguage.GERMAN -> "Nur Achsmaße"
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
        OffsetFittings.CUSTOM -> t("Свой размер A", "Own take-out A")
    }

    val takeout get() = t("Размер отвода A (Z), мм", "Elbow take-out A (Z), mm")
    val gap get() = t("Зазор на стык, мм", "Gap per joint, mm")
    val cutPiece get() = PipeSizeCopy(language).cutLength
    val trueOffset get() = t("Истинное смещение T", "True offset T")
    val roll get() = t("Поворот плоскости от вертикали", "Roll of the plane from vertical")
    val exactAngle get() = t("Нужный угол отводов", "Required elbow angle")
    val travel get() = t("Между центрами отводов L", "Elbow centre to centre L")
    val advance get() = t("Сдвиг вдоль трассы X", "Advance along the run X")
    val faceToFace get() = t("Между торцами отводов F", "Between elbow ends F")
    val takeoutEach get() = t("Размер одного отвода A", "Take-out of one elbow A")
    val gapEach get() = t("Зазор на стык g", "Gap per joint g")
    val minimum get() = t("Минимальный этаж с этими отводами", "Smallest offset with these elbows")
    val sketchDescription get() = t(
        "Схема этажа в масштабе: вставка C, смещение H, между центрами L и сдвиг X.",
        "Offset sketch to scale: piece C, offset H, centre to centre L and advance X.",
    )
    val formula get() = t(
        "L = T / sin α; X = T / tan α; C = L − 2A − 2g; для сварных 3D-отводов A = R × tan(α/2). Перед резкой сверьте размер A с вашими отводами.",
        "L = T / sin α; X = T / tan α; C = L − 2A − 2g; for welded 3D elbows A = R × tan(α/2). Check A against your actual elbows before cutting.",
    )

    fun tooSmall(minimum: String) = t(
        "Этаж слишком мал для этих отводов — минимум %s мм. Возьмите угол поменьше или отводы меньшего размера.",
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
        OffsetField.TAKEOUT -> t("Введите размер отвода A.", "Enter the elbow take-out A.")
        OffsetField.GAP -> t("Введите зазор на стык (0, если зазора нет).", "Enter the gap per joint (0 if there is none).")
    }
}
