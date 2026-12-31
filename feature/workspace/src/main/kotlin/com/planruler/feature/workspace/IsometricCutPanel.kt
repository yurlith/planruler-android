package com.planruler.feature.workspace

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.planruler.designsystem.component.FittingBrowser
import com.planruler.isometric.*
import com.planruler.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun IsoCutDock(language: AppLanguage, network: IsoNetwork, pipe: IsoPipe, open: (String) -> Unit) {
    val w = remember(language) { IsoCutText(language) }
    val cut = remember(network, pipe) { IsoCuts.of(network, pipe) }
    val colors = MaterialTheme.colorScheme
    val known = remember(pipe.spec) { SwissPipeLibrary.entryFor(pipe.spec) != null || IsoWeld.dn(pipe.spec) != null }
    // A DN alone has no Z: say what to choose instead of a bare warning.
    val label = cut.lengthMm?.let { w.mm(it) } ?: if (known) w.check else w.choosePipe
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        @Composable fun RowScope.end(letter: String, end: IsoEndCut) {
            val joint = network.nodesById[if (letter == "A") pipe.from else pipe.to]?.fitting
            val part = joint?.kind?.let(w::kind) ?: if (end.automatic) w.automatic(end) else "+ " + w.part
            OutlinedButton({ open(letter) }, Modifier.weight(1f).testTag("iso-fitting-" + letter.lowercase()),
                shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 3.dp)) {
                Text(letter, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(4.dp))
                Column {
                    Text(part, maxLines = 1, style = MaterialTheme.typography.labelMedium, overflow = TextOverflow.Ellipsis)
                    end.zMm?.takeIf { end.article != null }?.let {
                        Text(end.symbol + " " + w.mm(it), Modifier.testTag("iso-z-" + letter.lowercase()), maxLines = 1,
                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        end("A", cut.a)
        Surface(onClick = { open("") }, modifier = Modifier.weight(1.22f).heightIn(min = 46.dp).testTag("iso-cut-value"),
            shape = MaterialTheme.shapes.medium,
            color = if (cut.issue == null) colors.primaryContainer else colors.errorContainer) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(if (cut.issue == null) w.cut else w.part + " · Z", style = MaterialTheme.typography.labelMedium)
                Text(label, style = if (cut.lengthMm == null && !known) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        end("B", cut.b)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IsoCutPanel(
    language: AppLanguage,
    network: IsoNetwork,
    pipe: IsoPipe,
    start: String,
    onSet: (IsoNodeId, IsoPlacement?) -> Unit,
    onPipe: () -> Unit,
    onWholeLine: () -> Unit,
    onWeldGap: (Double) -> Unit,
    onClose: () -> Unit,
) {
    val w = remember(language) { IsoCutText(language) }
    val cut = remember(network, pipe) { IsoCuts.of(network, pipe) }
    var letter by rememberSaveable { mutableStateOf(start) }
    var article by rememberSaveable { mutableStateOf<String?>(null) }
    val node = if (letter == "A") pipe.from else pipe.to
    fun back() {
        when {
            article != null -> article = null
            letter.isNotEmpty() && start.isEmpty() -> letter = ""
            else -> onClose()
        }
    }
    // Welded steel takes its elbows and tees from the table, so there is no article to pick.
    val steel = IsoWeld.dn(pipe.spec) != null
    if (letter.isNotEmpty() && !steel) {
        val allowed by produceState<Set<String>?>(null, network, node) {
            value = withContext(Dispatchers.Default) { IsoCuts.eligible(network, node) }
        }
        val rows = allowed
        if (rows == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth().statusBarsPadding())
            return
        }
        if (rows.isNotEmpty()) {
            val fitting = article?.takeIf { it in rows }?.let(IsoCuts::article)
            if (fitting == null) {
                FittingBrowser(language, eligibleArticles = rows, onPick = { row ->
                    val only = IsoCuts.choices(network, node, row).singleOrNull()
                    if (only != null && only.pipeChanges.isEmpty() && only.joint.referencePort == null) {
                        onSet(node, only)
                    } else article = row.article
                }, onClose = ::back)
            } else {
                ModalBottomSheet(::back, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                    PlacementChoices(network, node, pipe, letter, fitting, w) { onSet(node, it) }
                }
            }
            return
        }
    }
    ModalBottomSheet(::back, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (letter.isNotEmpty() && !steel) {
                Text(letter + " · " + w.noParts, color = MaterialTheme.colorScheme.error)
            }
            Text(w.size.cutLength, style = MaterialTheme.typography.titleMedium)
            val entry = SwissPipeLibrary.entryFor(pipe.spec)
            if (entry == null && !steel) Button(onPipe, Modifier.fillMaxWidth().testTag("iso-cut-pipe")) { Text(w.choosePipe) }
            val sketch = remember(network, pipe) { IsoCuts.sketchPipesOnLine(network, pipe).size }
            if (sketch > 0) OutlinedButton(onWholeLine, Modifier.fillMaxWidth().testTag("iso-cut-line")) { Text(w.wholeLine(sketch)) }
            cut.lengthMm?.let { mm ->
                Text(w.mm(mm), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold)
            }
            cut.issue?.let { Text(w.issue(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium) }
            val formula = (listOf(cut.spanMm) + cut.deductionsMm).joinToString(" − ") { it?.let(w::mm) ?: "?" }
            Text("A–B   " + formula, Modifier.testTag("iso-cut-formula"))
            if (steel) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val gap = network.sheet.weldGapMm
                Text(w.weldGap, Modifier.weight(1f))
                OutlinedButton({ onWeldGap(gap - 0.5) }, Modifier.testTag("iso-weld-less"), enabled = gap >= 0.5) { Text("−") }
                Text(w.mm(gap), Modifier.padding(horizontal = 10.dp).testTag("iso-weld-gap"), fontWeight = FontWeight.SemiBold)
                OutlinedButton({ onWeldGap(gap + 0.5) }, Modifier.testTag("iso-weld-more"),
                    enabled = gap + 0.5 <= IsoWeld.MAX_GAP_MM) { Text("+") }
            }
            cut.minimumMm?.let { Text(w.minimum + " " + w.mm(it), style = MaterialTheme.typography.bodySmall) }
            listOf("A" to cut.a, "B" to cut.b).forEach { (side, end) ->
                val id = if (side == "A") pipe.from else pipe.to
                val joint = network.nodesById[id]?.fitting
                HorizontalDivider()
                val row = end.article?.let(IsoCuts::article)
                val name = row?.kind?.let(w::kind) ?: if (end.automatic) w.automatic(end) else w.open
                Text("$side   " + (end.issue?.let(w::issue) ?: name) + "    " + end.symbol + " " +
                    (end.zMm?.let(w::mm) ?: "—"), fontWeight = FontWeight.SemiBold)
                if (end.article != null) Text(listOfNotNull(row?.manufacturer, end.article,
                    if (end.automatic) w.auto else null).joinToString(" · "))
                if (joint?.kind == FittingKind.TEE) {
                    val i = joint.portPipes.indexOf(pipe.id)
                    if (i >= 0) Text(if (i == 1) w.branch else w.run, style = MaterialTheme.typography.bodySmall)
                }
                joint?.referencePort?.let { port ->
                    val d = joint.diameters.getOrNull(port)
                    if (d != null) Text((if (row?.isSpigot == true) w.spigot else w.stop) + " Ø" + w.size.number(d))
                }
                if (!steel || joint != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!steel) OutlinedButton({ letter = side }, Modifier.testTag("iso-replace-" + side.lowercase()),
                        enabled = letter != side) { Text(if (end.article == null) "+ " + w.part else w.replace) }
                    if (joint != null) TextButton({ onSet(id, null) }, Modifier.testTag("iso-remove-" + side.lowercase())) {
                        Text(w.remove, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            HorizontalDivider()
            Text(w.datum, style = MaterialTheme.typography.bodySmall)
            if (entry != null) TextButton(onPipe, Modifier.testTag("iso-cut-pipe")) {
                Text(w.size.series(entry) + " · " + w.size.physical(entry))
            }
        }
    }
}

@Composable
private fun PlacementChoices(
    network: IsoNetwork, node: IsoNodeId, pipe: IsoPipe, letter: String, fitting: Fitting,
    w: IsoCutText, apply: (IsoPlacement) -> Unit,
) {
    val plans = remember(network, node, fitting) { IsoCuts.choices(network, node, fitting) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(letter + " · " + w.kind(fitting.kind) + "   " + fitting.article, style = MaterialTheme.typography.titleLarge)
        Text(if (plans.any { it.pipeChanges.isNotEmpty() }) w.setPipe else w.port)
        plans.forEachIndexed { index, plan ->
            val joint = plan.joint
            ElevatedCard({ apply(plan) }, Modifier.fillMaxWidth().testTag("iso-placement-$index")) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    joint.referencePort?.let { ref ->
                        val d = joint.diameters[ref]
                        Text((if (fitting.isSpigot) w.spigot else w.stop) + " Ø" + w.size.number(d),
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    network.incident[node].orEmpty().sortedBy { it.id != pipe.id }.forEach { run ->
                        val p = joint.portPipes.indexOf(run.id)
                        val role = when {
                            fitting.kind != FittingKind.TEE -> ""
                            p == 1 -> w.branch + " · "
                            else -> w.run + " · "
                        }
                        val name = if (run.id == pipe.id) w.thisPipe else run.label
                            ?: "#" + (network.sheet.pipes.indexOf(run) + 1) + " · " + w.mm(network.length(run))
                        val z = joint.zMm[p]?.let { IsoCuts.symbol(fitting, p) + " " + w.mm(it) }
                            ?: w.issue(IsoCutIssue.MISSING_Z)
                        Text("$name · " + role + "Ø" + w.size.number(joint.diameters[p]) + " · " + z,
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        plan.pipeChanges[run.id]?.let { size ->
                            Text(w.size.series(size) + "   " + w.size.physical(size) + " " + w.size.mm)
                        }
                    }
                }
            }
        }
    }
}
