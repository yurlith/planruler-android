package com.planruler.feature.workspace

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.planruler.designsystem.localization.measured
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.planruler.isometric.IsoAxis
import com.planruler.isometric.IsoCutIssue
import com.planruler.model.AppLanguage
import com.planruler.model.IsoOffsetRequest
import com.planruler.model.IsoPipeSpec
import com.planruler.model.PressSpacing
import com.planruler.model.SwissPipeLibrary
import com.planruler.model.ElbowCatalog
import com.planruler.model.FittingCatalog
import com.planruler.designsystem.component.OffsetPipeBar
import com.planruler.designsystem.component.FittingBrowser
import com.planruler.designsystem.component.OffsetPipeProfile
import com.planruler.designsystem.component.PipeSizeCopy
import com.planruler.pipecalculator.STANDARD_OFFSET_ANGLES

/** Draw centreline geometry immediately. Fabrication numbers require a declared fitting. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IsoOffsetSheet(
    language: AppLanguage,
    spec: IsoPipeSpec,
    initialAxis: IsoAxis,
    onAdd: (IsometricOffsetPlan, IsoPipeSpec) -> Boolean,
    onDismiss: () -> Unit,
    initial: IsoOffsetRequest? = null,
) {
    val text = IsoWorkbenchText(language)
    val copy = OffsetSheetText(language)
    val sizes = PipeSizeCopy(language)
    fun displayLength(value: Double) = isoWorkbenchNumber(value).let { if (language == AppLanguage.RUSSIAN || language == AppLanguage.POLISH) it.replace('.', ',') else it }
    var pipeKey by rememberSaveable { mutableStateOf(SwissPipeLibrary.entryFor(spec)?.key) }
    val entry = SwissPipeLibrary.entry(pipeKey)
    val chosenSpec = if (entry != null && entry != SwissPipeLibrary.entryFor(spec)) SwissPipeLibrary.spec(entry, spec.system) else spec
    val family = SwissPipeLibrary.family(chosenSpec.libraryFamilyId)
    val steelRadius = offsetSteelReference(chosenSpec)
    val focus = LocalFocusManager.current
    val start = remember(initial, initialAxis) { IsometricOffsetDraft.fromRequest(initial, initialAxis) }
    var height by rememberSaveable { mutableStateOf(start.height) }
    var roll by rememberSaveable { mutableStateOf(start.roll) }
    val rolling by rememberSaveable { mutableStateOf(start.roll != "0") }
    var reverseRoll by rememberSaveable { mutableStateOf(false) }
    var lead by rememberSaveable { mutableStateOf(start.lead) }
    var tail by rememberSaveable { mutableStateOf(start.tail) }
    var angle by rememberSaveable { mutableStateOf(start.angle) }
    var radius by rememberSaveable { mutableStateOf(start.radius) }
    var takeout by rememberSaveable { mutableStateOf(start.takeout.orEmpty()) }
    var autoZ by rememberSaveable { mutableStateOf(start.takeout == null || initial?.useCatalogueZ == true) }
    val elbow = ElbowCatalog.find(entry, angle)
    var readingFitting by rememberSaveable { mutableStateOf(false) }
    val actualZ = if (autoZ) elbow?.zMm?.let(sizes::number).orEmpty() else takeout
    var gap by rememberSaveable { mutableStateOf(start.gap) }
    var withCuts by rememberSaveable { mutableStateOf(start.takeout != null || start.radius.isNotEmpty() || (initial == null && elbow != null)) }
    var useZ by rememberSaveable { mutableStateOf(start.takeout != null ||
        (start.radius.isEmpty() && family != null && steelRadius == null)) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var forward by rememberSaveable { mutableStateOf(start.forward) }
    var towards by rememberSaveable { mutableStateOf(start.towards) }
    val draft = IsometricOffsetDraft(height, angle, radius, gap, lead, tail, forward, towards,
        takeout = actualZ.takeIf { useZ }, roll = roll, reverseRoll = reverseRoll)
    val geometry = draft.calculate(withCuts = false)
    val minimum = if (useZ) PressSpacing.minimumMm(chosenSpec) else null
    val result = if (withCuts) draft.calculate(withCuts = true, minimumMm = minimum) else geometry
    val plan = result.plan
    val size = spec.outsideDiameterMm?.let { "Ø " + sizes.number(it) }
        ?: spec.nominalDiameter?.let { "DN $it" }.orEmpty()
    val changeSize: @Composable () -> Unit = {
        OffsetPipeBar(language, entry, "iso-offset-pipe", size) { next ->
            val sameSeries = entry?.familyId == next.familyId && entry.variant == next.variant
            val keepSteelReference = sameSeries && !useZ && steelRadius != null && isoDecimal(radius) == steelRadius
            pipeKey = next.key
            takeout = ""
            autoZ = true
            val reference = offsetSteelReference(SwissPipeLibrary.spec(next, spec.system))
            radius = if (keepSteelReference && reference != null) sizes.number(reference) else ""
            if (ElbowCatalog.find(next, angle) != null) withCuts = true
            if (!sameSeries) {
                gap = "0"
                useZ = reference == null
            }
        }
    }
    val formScroll = rememberScrollState()
    val mode: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!withCuts, { focus.clearFocus(); withCuts = false }, { Text(copy.geometry) },
                Modifier.weight(1f).testTag("iso-offset-geometry"))
            FilterChip(withCuts, { focus.clearFocus(); withCuts = true }, { Text(copy.cuts) },
                Modifier.weight(1f).testTag("iso-offset-cuts"))
        }
    }
    val details: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (withCuts) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(useZ, { useZ = true }, { Text(copy.z) },
                        Modifier.weight(1f).testTag("iso-offset-use-z"))
                    FilterChip(!useZ, { useZ = false }, { Text(copy.r) },
                        Modifier.weight(1f).testTag("iso-offset-use-radius"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (useZ) IsoNumberField(actualZ, { autoZ = false; takeout = it }, "Z, ${sizes.mm}", "iso-offset-z", Modifier.weight(1f))
                    else IsoNumberField(radius, { radius = it }, "R, ${sizes.mm}", "iso-offset-radius", Modifier.weight(1f))
                    IsoNumberField(gap, { gap = it }, copy.gap, "iso-offset-gap", Modifier.weight(1f))
                }
                if (!useZ && steelRadius != null) {
                    TextButton({ radius = isoWorkbenchNumber(steelRadius) }, Modifier.testTag("iso-offset-steel")) {
                        Text("3D · DN ${chosenSpec.nominalDiameter} · R = ${sizes.number(steelRadius)} ${sizes.mm}")
                    }
                }
                if (useZ && elbow != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ autoZ = true; takeout = "" }, Modifier.weight(1f).testTag("iso-offset-catalogue-z"),
                            contentPadding = PaddingValues(horizontal = 2.dp)) {
                            Text((if (autoZ) "✓ " else "") + sizes.catalogue + " · " + sizes.fitting(elbow))
                        }
                        // Drainage bends are not in the supply fitting reference.
                        if (FittingCatalog.forElbow(elbow) != null) OutlinedButton({ readingFitting = true }, Modifier.testTag("iso-fitting-details"),
                            shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 10.dp)) {
                            Text(copy.details + " ›")
                        }
                    }
                } else {
                    Text(when {
                        !useZ -> copy.rHint
                        entry != null && actualZ.isEmpty() -> sizes.missing
                        else -> copy.zHint
                    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OffsetAxisChoice(text.forward, forward, IsoAxis.entries, text, Modifier.weight(1f)) { candidate ->
                    forward = candidate
                    if (candidate.unit.dot(towards.unit) != 0.0) towards = if (candidate.vertical) IsoAxis.EAST else IsoAxis.UP
                }
                OffsetAxisChoice(text.offsetDirection, towards, IsoAxis.entries.filter { it.unit.dot(forward.unit) == 0.0 },
                    text, Modifier.weight(1f)) { towards = it }
            }
            TextButton({ expanded = !expanded }, Modifier.fillMaxWidth().testTag("iso-offset-legs")) {
                Text("${copy.straights} · A $lead / B $tail ${sizes.mm} " + if (expanded) "⌃" else "⌄",
                    style = MaterialTheme.typography.labelMedium)
            }
            if (expanded) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IsoNumberField(lead, { lead = it }, "A · ${text.before}", "iso-offset-lead", Modifier.weight(1f))
                IsoNumberField(tail, { tail = it }, "B · ${text.after}", "iso-offset-tail", Modifier.weight(1f))
            }
        }
    }
    val inputs: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IsoNumberField(height, { height = it }, "H, ${sizes.mm}", "iso-offset-height", Modifier.weight(1f))
            OffsetAngles(angle) { next ->
                if (next != angle) {
                    takeout = ""
                    autoZ = true
                    angle = next
                }
            }
        }
        if (rolling) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IsoNumberField(roll, { roll = it }, copy.side + ", ${sizes.mm}", "iso-offset-roll", Modifier.weight(1f))
            OffsetAxisChoice(copy.side, draft.sideAxis, listOf(draft.sideAxis, draft.sideAxis.opposite), text,
                Modifier.weight(1f).testTag("iso-offset-side-direction")) { chosen ->
                if (chosen != draft.sideAxis) reverseRoll = !reverseRoll
            }
        }
    }
    val summary: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(Modifier.fillMaxWidth().testTag("iso-offset-summary"), shape = MaterialTheme.shapes.medium,
                color = if (plan == null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (plan == null) {
                        val issue = requireNotNull(result.issue)
                        val cutText = IsoCutText(language)
                        Text(if (issue == OffsetIssue.BELOW_MINIMUM && minimum != null)
                            cutText.issue(IsoCutIssue.BELOW_MINIMUM) + " · " + cutText.minimum + " " + cutText.mm(minimum)
                            else copy.issue(issue, text), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (withCuts) sizes.cutLength else copy.centres, Modifier.weight(1f),
                                style = MaterialTheme.typography.labelLarge)
                            Text(displayLength(if (withCuts) plan.cuts[1] else plan.geometry.travelMm) + " ${sizes.mm}",
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag(if (withCuts) "iso-offset-cut" else "iso-offset-travel"))
                        }
                        if (withCuts) Text("A = ${displayLength(plan.cuts[0])} ${sizes.mm} · B = ${displayLength(plan.cuts[2])} ${sizes.mm}",
                            style = MaterialTheme.typography.bodySmall)
                        val distanceLabel = if (plan.geometry.rollDeg > 0.0) "T" else "H"
                        Text("$distanceLabel = ${displayLength(plan.geometry.offsetMm)} ${sizes.mm} · X = ${displayLength(plan.geometry.advanceMm)} ${sizes.mm}" +
                            if (withCuts) " · L = ${displayLength(plan.geometry.travelMm)} ${sizes.mm}" else "",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Button({ plan?.let { if (onAdd(it, chosenSpec)) onDismiss() } }, enabled = plan != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("iso-offset-add"),
                shape = MaterialTheme.shapes.medium) { Text(text.addOffset) }
        }
    }
    if (readingFitting && elbow != null) {
        FittingBrowser(language, entry, elbow) { readingFitting = false }
    } else ModalBottomSheet(onDismiss, modifier = Modifier.statusBarsPadding(), sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null) {
        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max = 740.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)) {
            val availableHeight = maxHeight
            val wide = maxWidth >= 480.dp && maxWidth > availableHeight
            val header: @Composable () -> Unit = {
                Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(text.offset, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onDismiss, contentPadding = PaddingValues(horizontal = 6.dp)) { Text(copy.close) }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxWidth().heightIn(max = maxHeight), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(formScroll), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        header()
                        changeSize()
                        inputs()
                        details()
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        mode()
                        if (availableHeight > 340.dp) OffsetSketch(plan, towards, chosenSpec.outsideDiameterMm, sizes, ::displayLength, Modifier.height(114.dp))
                        summary()
                    }
                }
            } else {
                val showSketch = maxHeight >= 495.dp && (!withCuts || maxHeight >= 675.dp)
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(formScroll),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        header()
                        changeSize()
                        mode()
                        if (showSketch) OffsetSketch(plan, towards, chosenSpec.outsideDiameterMm, sizes, ::displayLength, Modifier.height(if (availableHeight < 580.dp) 104.dp else 138.dp))
                        inputs()
                        details()
                    }
                    summary()
                }
            }
        }
    }
}

@Composable
private fun OffsetAngles(angle: Double, onSelect: (Double) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(45.0, 90.0).forEach { candidate ->
            FilterChip(angle == candidate, { onSelect(candidate) }, { Text(measured("${isoWorkbenchNumber(candidate)}°")) },
                Modifier.testTag("iso-offset-angle-${candidate.toInt()}"))
        }
        Box {
            val other = angle != 45.0 && angle != 90.0
            FilterChip(other, { expanded = true }, { Text(if (other) measured("${isoWorkbenchNumber(angle)}°") else "…") },
                Modifier.testTag("iso-offset-angles"))
            DropdownMenu(expanded, { expanded = false }) {
                STANDARD_OFFSET_ANGLES.forEach { candidate ->
                    DropdownMenuItem(text = { Text(measured("${isoWorkbenchNumber(candidate)}°")) },
                        onClick = { onSelect(candidate); expanded = false })
                }
            }
        }
    }
}

@Composable
private fun OffsetAxisChoice(
    label: String, axis: IsoAxis, values: List<IsoAxis>, words: IsoWorkbenchText, modifier: Modifier, onSelect: (IsoAxis) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton({ expanded = true }, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 8.dp),
            shape = MaterialTheme.shapes.medium) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(words.direction(axis), style = MaterialTheme.typography.labelLarge)
            }
            Text("⌄")
        }
        DropdownMenu(expanded, { expanded = false }) {
            values.forEach { candidate ->
                DropdownMenuItem(text = { Text(words.direction(candidate)) }, onClick = { onSelect(candidate); expanded = false },
                    modifier = Modifier.testTag("iso-offset-${candidate.name}"))
            }
        }
    }
}

/** Offset plane. Its transverse dimension is the true distance T for a rolling offset. */
@Composable
private fun OffsetSketch(
    plan: IsometricOffsetPlan?, towards: IsoAxis, diameter: Double?, sizes: PipeSizeCopy,
    number: (Double) -> String, modifier: Modifier,
) {
    if (plan == null) return
    val g = plan.geometry
    val piece = plan.cuts.getOrNull(1)
    val cut = piece?.let { number(it) + " " + sizes.mm }
    Surface(modifier.fillMaxWidth().testTag("iso-offset-sketch"), shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface) {
        OffsetPipeProfile(Modifier.fillMaxSize(), g.angleDeg, diameter, piece?.div(g.travelMm), cut,
            if (cut == null) sizes.forCut else "${sizes.cutLength} $cut", down = towards == IsoAxis.DOWN)
    }
}

private class OffsetSheetText(private val language: AppLanguage) {
    private fun t(ru: String, en: String, de: String, pl: String, fr: String, it: String) = when (language) {
        AppLanguage.RUSSIAN -> ru
        AppLanguage.ENGLISH -> en
        AppLanguage.GERMAN -> de
        AppLanguage.POLISH -> pl
        AppLanguage.FRENCH -> fr
        AppLanguage.ITALIAN -> it
    }

    val close get() = t("Закрыть", "Close", "Schliessen", "Zamknij", "Fermer", "Chiudi")
    val geometry get() = t("Геометрия", "Geometry", "Geometrie", "Geometria", "Géométrie", "Geometria")
    val side get() = t("Вбок", "Side", "Seitlich", "W bok", "Latéral", "Laterale")
    val cuts get() = t("Размеры реза", "Cut lengths", "Zuschnitte", "Cięcie", "Coupes", "Tagli")
    val details get() = t("Размеры", "Dimensions", "Masse", "Wymiary", "Cotes", "Quote")
    val centres get() = t("По осям L", "Centre to centre L", "Achsabstand L", "Rozstaw osi L", "Entraxe L", "Interasse L")
    val straights get() = t("Прямые", "Straight runs", "Geraden", "Proste", "Droites", "Tratti diritti")
    val z get() = t("Размер Z", "Takeout Z", "Z-Mass", "Wymiar Z", "Cote Z", "Quota Z")
    val r get() = t("Радиус R", "Radius R", "Radius R", "Promień R", "Rayon R", "Raggio R")
    val gap get() = t("Зазор, мм", "Gap, mm", "Spalt, mm", "Luz, mm", "Jeu, mm", "Gioco, mm")
    val zHint get() = t("Z — монтажный размер одного отвода выбранного угла. Зазор указан на одно соединение.",
        "Use the actual Z of one elbow at this angle. Gap applies to each joint.",
        "Z-Mass eines Bogens für diesen Winkel eingeben. Spalt je Verbindung.",
        "Podaj wymiar Z jednego kolana dla wybranego kąta. Luz na złącze.",
        "Saisissez la cote Z d’un coude à cet angle. Jeu par raccord.",
        "Inserisci la quota Z di una curva a questo angolo. Gioco per giunto.")
    val rHint get() = t("R — радиус отвода по оси. Зазор указан на одно соединение.",
        "R is the bend centreline radius. Gap applies to each joint.",
        "R ist der Bogenradius auf der Achse. Spalt je Verbindung.",
        "R to promień osi kolana. Luz na złącze.",
        "R est le rayon à l’axe du coude. Jeu par raccord.",
        "R è il raggio all’asse della curva. Gioco per giunto.")

    fun issue(issue: OffsetIssue, text: IsoWorkbenchText): String {
        val field = when (issue) {
            OffsetIssue.HEIGHT -> "H"
            OffsetIssue.ROLL -> side
            OffsetIssue.ANGLE -> "α"
            OffsetIssue.DIRECTION -> text.offsetDirection
            OffsetIssue.LEAD -> "A"
            OffsetIssue.TAIL -> "B"
            OffsetIssue.RADIUS -> "R"
            OffsetIssue.TAKEOUT -> "Z"
            OffsetIssue.GAP -> gap
            OffsetIssue.TOO_SHORT, OffsetIssue.BELOW_MINIMUM -> return text.offsetInvalid
        }
        return when (issue) {
            OffsetIssue.RADIUS, OffsetIssue.TAKEOUT -> t("Для расчёта реза укажите $field отвода.",
                "Enter the elbow’s $field for cut lengths.", "Für Zuschnitte $field des Bogens eingeben.",
                "Podaj $field kolana do obliczenia cięcia.", "Indiquez $field du coude pour les coupes.",
                "Inserisci $field della curva per i tagli.")
            else -> t("Проверьте $field", "Check $field", "$field prüfen", "Sprawdź $field", "Vérifiez $field", "Verifica $field")
        }
    }
}
