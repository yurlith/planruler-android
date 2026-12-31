package com.planruler.feature.pipecalculator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.planruler.designsystem.localization.measured
import com.planruler.fabrication3d.AssemblyIssue3D
import com.planruler.fabrication3d.AssemblyProfile3D
import com.planruler.fabrication3d.ParametricAssembly3D
import com.planruler.fabrication3d.PortConnectionKind
import com.planruler.fabrication3d.StraightPipeGeometry3D
import com.planruler.fabrication3d.Vec3
import com.planruler.model.AppLanguage

/** What a fitter checks before cutting, taken only from the assembly shown on screen. */
internal data class AssemblyFieldCheck3D(
    val weldCount: Int,
    /** Pipe or fitting ends nothing is joined to. A flange face is a finished end, not an open one. */
    val openEnds: List<AssemblyOpenEnd3D>,
    val flangeEnds: Int,
    val cuts: List<AssemblyCutGroup3D>,
    val totalPipeLengthMm: Double,
    val minimumPipeLengthMm: Double,
    val shortCuts: List<AssemblyCutGroup3D>,
    /** Null while the clash check is still running. */
    val clashes: Int?,
) {
    val ready: Boolean get() = shortCuts.isEmpty() && clashes == 0
}

internal data class AssemblyOpenEnd3D(val code: String, val position: Vec3)

internal data class AssemblyCutGroup3D(
    val lengthMm: Double,
    val outsideDiameterMm: Double,
    val wallThicknessMm: Double,
    val codes: List<String>,
)

internal fun buildAssemblyFieldCheck3D(
    assembly: ParametricAssembly3D,
    profile: AssemblyProfile3D,
    intersections: List<AssemblyIssue3D>?,
): AssemblyFieldCheck3D {
    val pipes = assembly.parts.mapNotNull { part ->
        (part.definition.geometry as? StraightPipeGeometry3D)?.let { part.code to it }
    }
    // Grouped as it is read on the saw: to a tenth of a millimetre.
    val cuts = pipes
        .groupBy { (_, pipe) -> Triple(Math.round(pipe.lengthMm * 10.0), pipe.outsideDiameterMm, pipe.wallThicknessMm) }
        .map { (_, rows) ->
            val pipe = rows.first().second
            AssemblyCutGroup3D(pipe.lengthMm, pipe.outsideDiameterMm, pipe.wallThicknessMm, rows.map { it.first })
        }
        .sortedWith(compareByDescending<AssemblyCutGroup3D> { it.lengthMm }.thenBy { it.outsideDiameterMm })
    val freeEnds = assembly.freePorts().mapNotNull { reference ->
        assembly.worldPortOrNull(reference)?.let { port -> reference to port }
    }
    val (flanges, open) = freeEnds.partition { (_, port) -> port.connectionKind == PortConnectionKind.FLANGE_FACE }
    return AssemblyFieldCheck3D(
        weldCount = assembly.connections.count { connection ->
            listOf(connection.first, connection.second).any {
                assembly.worldPortOrNull(it)?.connectionKind == PortConnectionKind.BUTT_WELD
            }
        },
        openEnds = open.map { (reference, port) ->
            AssemblyOpenEnd3D(assembly.partOrNull(reference.partId)?.code ?: reference.partId, port.frame.position)
        },
        flangeEnds = flanges.size,
        cuts = cuts,
        totalPipeLengthMm = pipes.sumOf { it.second.lengthMm },
        minimumPipeLengthMm = profile.rules.minPipeLengthMm,
        shortCuts = cuts.filter { it.lengthMm + EPSILON_MM < profile.rules.minPipeLengthMm },
        clashes = intersections?.size,
    )
}

private const val EPSILON_MM = 1e-6

@Composable
internal fun AssemblyFieldCheckCard(
    assembly: ParametricAssembly3D,
    profile: AssemblyProfile3D,
    intersections: List<AssemblyIssue3D>?,
    language: AppLanguage,
) {
    val check = remember(assembly, profile, intersections) { buildAssemblyFieldCheck3D(assembly, profile, intersections) }
    if (check.cuts.isEmpty()) return
    val text = FieldCheckText(language)
    ElevatedCard(
        Modifier.fillMaxWidth().testTag(PipeCalculatorTags.Assembly3DFieldCheck),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
            val problem = check.shortCuts.isNotEmpty() || (check.clashes ?: 0) > 0
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when {
                    problem -> MaterialTheme.colorScheme.errorContainer
                    check.ready -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    when {
                        problem -> text.problem
                        check.ready -> text.ready
                        else -> text.checking
                    },
                    Modifier.padding(10.dp),
                    fontWeight = FontWeight.Bold,
                )
            }
            CheckLine(
                passed = check.shortCuts.isEmpty(),
                label = if (check.shortCuts.isEmpty()) {
                    "${text.noShortCuts} ${measured("${sceneNumber(check.minimumPipeLengthMm)} mm")}"
                } else {
                    "${text.shortCuts} ${measured("${sceneNumber(check.minimumPipeLengthMm)} mm")}: " +
                        check.shortCuts.joinToString { "${it.codes.joinToString()} (${measured("${sceneNumber(it.lengthMm)} mm")})" }
                },
            )
            check.clashes?.let { clashes ->
                CheckLine(clashes == 0, if (clashes == 0) text.noClashes else "${text.clashes}: $clashes")
            }
            Text("${text.welds}: ${check.weldCount}", fontWeight = FontWeight.Bold)
            Text("${text.openEnds}: ${check.openEnds.size}", fontWeight = FontWeight.Bold)
            check.openEnds.forEach { end ->
                CheckRow(
                    end.code,
                    measured(
                        "X ${coordinate(end.position.x)} · Y ${coordinate(end.position.y)} · H ${coordinate(end.position.z)} mm",
                    ),
                )
            }
            if (check.flangeEnds > 0) Text("${text.flangeEnds}: ${check.flangeEnds}", fontWeight = FontWeight.Bold)
            Text(text.cuts, fontWeight = FontWeight.Bold)
            check.cuts.forEach { cut ->
                CheckRow(
                    cut.codes.joinToString(),
                    measured("${cut.codes.size} × ${sceneNumber(cut.lengthMm)} mm · Ø ${sceneNumber(cut.outsideDiameterMm)} × ${sceneNumber(cut.wallThicknessMm)}"),
                    error = cut in check.shortCuts,
                )
            }
            CheckRow(text.total, measured("${sceneNumber(check.totalPipeLengthMm)} mm"))
        }
    }
}

/** A tiny negative rounding error must not read as "-0.0". */
private fun coordinate(value: Double) = sceneNumber(if (kotlin.math.abs(value) < SHOWN_MM) 0.0 else value)

@Composable
private fun CheckLine(passed: Boolean, label: String) {
    val color = if (passed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
    Text("${if (passed) "✓" else "!"} $label", color = color)
}

@Composable
private fun CheckRow(code: String, value: String, error: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        Text(code, Modifier.weight(1f), color = color)
        Text(value, Modifier.weight(3f), color = color, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
    }
}

private class FieldCheckText(private val language: AppLanguage) {
    private fun t(pl: String, en: String, de: String, fr: String, it: String, ru: String) = when (language) {
        AppLanguage.POLISH -> pl
        AppLanguage.ENGLISH -> en
        AppLanguage.GERMAN -> de
        AppLanguage.FRENCH -> fr
        AppLanguage.ITALIAN -> it
        AppLanguage.RUSSIAN -> ru
    }

    val title get() = t("Kontrola przed montażem", "Check before installation", "Kontrolle vor der Montage", "Contrôle avant montage", "Controllo prima del montaggio", "Проверка перед монтажом")
    val ready get() = t("Nie znaleziono błędów. Sprawdź wymiary na miejscu.", "No errors found. Verify the sizes on site.", "Keine Fehler gefunden. Masse vor Ort prüfen.", "Aucune erreur trouvée. Vérifiez les cotes sur place.", "Nessun errore trovato. Verifica le misure sul posto.", "Ошибок не найдено. Сверьте размеры на месте.")
    val problem get() = t("Popraw zaznaczone pozycje przed cięciem", "Fix the marked items before cutting", "Markierte Punkte vor dem Zuschnitt korrigieren", "Corrigez les points signalés avant la coupe", "Correggi i punti segnalati prima del taglio", "Исправьте отмеченное до резки")
    val checking get() = t("Sprawdzanie…", "Checking…", "Wird geprüft…", "Vérification…", "Controllo in corso…", "Проверяю…")
    val noShortCuts get() = t("Brak odcinków krótszych niż", "No cut shorter than", "Kein Zuschnitt kürzer als", "Aucune coupe plus courte que", "Nessun taglio più corto di", "Нет кусков короче")
    val shortCuts get() = t("Odcinki krótsze niż", "Cuts shorter than", "Zuschnitte kürzer als", "Coupes plus courtes que", "Tagli più corti di", "Куски короче")
    val noClashes get() = t("Rury się nie przecinają", "No pipes clash", "Keine Rohre kreuzen sich", "Aucun tube ne se croise", "Nessun tubo si interseca", "Трубы не пересекаются")
    val clashes get() = t("Rury się przecinają", "Pipes clash", "Rohre kreuzen sich", "Des tubes se croisent", "Tubi che si intersecano", "Трубы пересекаются")
    val welds get() = t("Spoiny", "Welds", "Schweissnähte", "Soudures", "Saldature", "Швы")
    val openEnds get() = t("Otwarte końce", "Open ends", "Offene Enden", "Extrémités ouvertes", "Estremità aperte", "Открытые концы")
    val flangeEnds get() = t("Końce z kołnierzem", "Flanged ends", "Enden mit Flansch", "Extrémités à bride", "Estremità flangiate", "Концы с фланцем")
    val cuts get() = t("Cięcia rur", "Pipe cuts", "Rohrzuschnitte", "Coupes de tube", "Tagli dei tubi", "Резы труб")
    val total get() = t("Razem", "Total", "Total", "Total", "Totale", "Всего")
}
