package com.planruler.designsystem.component

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.planruler.designsystem.icon.PlanRulerIcons
import com.planruler.model.Fitting
import com.planruler.model.FittingKind

@Composable
internal fun ColumnScope.FittingDetail(
    row: Fitting, words: FittingCopy, saved: Boolean, toggle: () -> Unit, back: () -> Unit,
    alternatives: List<Fitting>, onSwitch: (Fitting) -> Unit, onPick: ((Fitting) -> Unit)?,
) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    val number = words.sizes::number
    val mm = words.sizes.mm
    val series = row.manufacturer + " · " + words.series(row)
    val data = remember(row) { row.dimensions.entries.sortedBy { if (it.key.startsWith("Z")) 0 else 1 } }
    val related = remember(row, alternatives) {
        if (row.kind == FittingKind.ELBOW) alternatives.filter {
            it.series == row.series && it.kind == row.kind && it.connection == row.connection &&
                it.diameters == row.diameters && it.angle != null
        }.sortedBy { it.angle } else emptyList()
    }
    fun browse(url: String) {
        runCatching { uri.openUri(url) }.onFailure { Toast.makeText(context, words.noBrowser, Toast.LENGTH_SHORT).show() }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(back, Modifier.testTag("fitting-detail-back")) { Icon(PlanRulerIcons.Back, words.back) }
        Column(Modifier.weight(1f)) {
            Text(series, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Art. " + row.article, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                modifier = Modifier.testTag("fitting-article"))
        }
        SaveFitting(row, words, saved, toggle)
    }
    key(row.article) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)
            .testTag("fitting-detail"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(words.name(row) + "   " + words.diameter(row), style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, modifier = Modifier.testTag("fitting-name"))
            val note = words.connection(row)
            if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            if (related.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                related.forEach { item ->
                    FilterChip(row == item, { onSwitch(item) }, { Text(number(requireNotNull(item.angle)) + "°") },
                        modifier = Modifier.testTag("fitting-switch-" + item.article))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.keySizes().forEach { symbol ->
                    val isZ = symbol.startsWith("Z")
                    Surface(Modifier.weight(1f), color = if (isZ) colors.primaryContainer else colors.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.medium) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            val caption = when {
                                isZ || symbol == "k" || symbol == "K" -> ""
                                symbol == "D" && row.endType !in listOf("STUB", "COLLAR") -> words.width
                                symbol == "L" -> words.length
                                else -> words.symbol(symbol, row)
                            }
                            Text(symbol + if (caption.isEmpty()) "" else " · " + caption,
                                style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(number(row.dimensions.getValue(symbol)) + " " + mm, fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("fitting-metric-$symbol"))
                        }
                    }
                }
            }
            Surface(color = colors.surfaceContainerLow, shape = MaterialTheme.shapes.medium) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    var face by rememberSaveable { mutableStateOf(false) }
                    if (row.kind == FittingKind.FLANGE && row.holes != null) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.Center) {
                            listOf(false, true).forEach { front ->
                                FilterChip(face == front, { face = front }, { Text(if (front) words.front else words.side) },
                                    Modifier.padding(horizontal = 4.dp).testTag(if (front) "fitting-front" else "fitting-side"))
                            }
                        }
                    }
                    val diagram = Modifier.fillMaxWidth().height(164.dp).testTag("fitting-diagram")
                    if (face) FlangeFace(row.dimensions, row.holes, diagram, blind = row.endType == "BLIND")
                    else FittingDiagram(row.kind.name, row.angle, row.diameters, row.dimensions, diagram, row.connection, number)
                    Text(words.schematic, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            if (row.kind == FittingKind.ELBOW && "Z" in row.dimensions)
                Text(words.elbowZ, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            if (row.kind == FittingKind.TEE) {
                val port = if ("Z3" in row.dimensions) "d2" else "d1"
                Text(words.branch + " · " + (if (row.dimensions.keys.any { it.startsWith("Z") }) "$port " else "") +
                    "Ø" + number(row.diameters[1]) + " " + mm, style = MaterialTheme.typography.labelMedium)
            }
            Text(words.dimensions + " · " + mm, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            data.forEach { (symbol, value) ->
                HorizontalDivider(color = colors.outlineVariant)
                Row(Modifier.fillMaxWidth().heightIn(min = 27.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(symbol, Modifier.widthIn(min = 54.dp).padding(end = 6.dp),
                        style = MaterialTheme.typography.labelLarge, color = colors.primary)
                    Text(words.symbol(symbol, row), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(number(value), fontWeight = FontWeight.Bold, modifier = Modifier.testTag("fitting-value-$symbol"))
                }
            }
            row.holes?.let {
                HorizontalDivider(color = colors.outlineVariant)
                Row(Modifier.fillMaxWidth()) {
                    Text(words.holes, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(it, fontWeight = FontWeight.Bold)
                }
            }
            val missing = listOfNotNull(
                "Z".takeIf { row.dimensions.keys.none { it.startsWith("Z") } },
                words.height.takeIf { "H" !in row.dimensions },
                words.width.takeIf { "B" !in row.dimensions && "D" !in row.dimensions },
            )
            if (missing.isNotEmpty()) Text(missing.joinToString(", ") + " — " + words.notListed,
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.testTag("fitting-unlisted"))
            row.dnSource?.let { url ->
                TextButton({ browse(url) }, modifier = Modifier.testTag("fitting-dn-source")) { Text(words.dnSource + " · Geberit DE ↗") }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton({
            browse(row.source)
        }, Modifier.weight(1f).testTag("fitting-source"), shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(6.dp)) {
            Text(words.source + " ↗", style = MaterialTheme.typography.labelMedium)
        }
        if (onPick != null) {
            Button({ onPick(row) }, Modifier.weight(1f).testTag("fitting-apply"),
                shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(6.dp)) {
                Icon(PlanRulerIcons.Check, null, Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text(words.pick, style = MaterialTheme.typography.labelMedium)
            }
        } else Button({
            val lines = listOf(series + " · " + row.article, words.name(row) + " " + words.diameter(row) + if (row.diameters.isEmpty()) "" else " " + mm,
                words.connection(row), data.joinToString(" · ") { (k,v) -> "$k " + number(v) + " $mm" },
                row.holes?.let { words.holes + " " + it }.orEmpty(), row.source, row.dnSource.orEmpty()).filter { it.isNotBlank() }
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                ClipData.newPlainText(row.article, lines.joinToString("\n")))
            if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(context, words.copied, Toast.LENGTH_SHORT).show()
        }, Modifier.weight(1f).testTag("fitting-copy"), shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(6.dp)) {
            Icon(PlanRulerIcons.Duplicate, null, Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(words.copy, style = MaterialTheme.typography.labelMedium)
        }
    }
}
