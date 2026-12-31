package com.planruler.feature.pipecalculator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.planruler.fabrication3d.ParametricAssembly3D
import com.planruler.fabrication3d.Vec3
import com.planruler.model.AppLanguage
import kotlin.math.abs

/** Dimensions taken from the assembly that is actually on screen, never from calculator input. */
internal data class AssemblyDimensions3D(
    val start: Vec3,
    val end: Vec3,
    val deltaXmm: Double,
    val deltaYmm: Double,
    val deltaZmm: Double,
    val directDistanceMm: Double,
    val centerlineHeight: CenterlineHeight3D?,
)

internal fun assemblyDimensions3D(
    assembly: ParametricAssembly3D,
    selectedPartId: String? = null,
): AssemblyDimensions3D? {
    val allPorts = assembly.parts.flatMap { part ->
        part.definition.ports.mapNotNull { port -> part.worldPortOrNull(port.id)?.frame?.position }
    }
    if (allPorts.isEmpty()) return null
    val free = assembly.freePorts().mapNotNull { assembly.worldPortOrNull(it)?.frame?.position }
    val (start, end) = farthestPair(if (free.size >= 2) free else allPorts) ?: (allPorts.first() to allPorts.first())
    val delta = end - start
    return AssemblyDimensions3D(
        start = start,
        end = end,
        deltaXmm = abs(delta.x),
        deltaYmm = abs(delta.y),
        deltaZmm = abs(delta.z),
        directDistanceMm = start.distanceTo(end),
        centerlineHeight = centerlineHeight3D(assembly, selectedPartId),
    )
}

private fun farthestPair(points: List<Vec3>): Pair<Vec3, Vec3>? = points
    .flatMapIndexed { index, first -> points.drop(index + 1).map { first to it } }
    .maxByOrNull { (first, second) -> first.distanceTo(second) }

/** Height between the pipe axes and the size from end to end, always visible under the 3D scene. */
@Composable
internal fun AssemblyDimensionsPanel3D(
    assembly: ParametricAssembly3D,
    selectedPartId: String?,
    language: AppLanguage,
) {
    val dimensions = remember(assembly, selectedPartId) { assemblyDimensions3D(assembly, selectedPartId) } ?: return
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().testTag(PipeCalculatorTags.Assembly3DDimensions),
    ) {
        Column(
            Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            dimensions.centerlineHeight?.let { height ->
                Text(heightTitle(language), style = MaterialTheme.typography.labelMedium)
                DimensionValue(
                    "H ${sceneNumber(height.heightMm)}" +
                        (if (height.usesParallelPipeAxes) " · D ${sceneNumber(height.axisOffsetMm)}" else "") +
                        " mm (${height.lowerCode} ↔ ${height.upperCode})",
                )
            }
            Text(endToEndTitle(language), style = MaterialTheme.typography.labelMedium)
            DimensionValue(
                "ΔX ${sceneNumber(dimensions.deltaXmm)} · ΔY ${sceneNumber(dimensions.deltaYmm)} · " +
                    "ΔH ${sceneNumber(dimensions.deltaZmm)} mm",
            )
            DimensionValue("L ${sceneNumber(dimensions.directDistanceMm)} mm")
        }
    }
}

@Composable
private fun DimensionValue(value: String) =
    Text(measured(value), fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)

private fun heightTitle(language: AppLanguage) = when (language) {
    AppLanguage.POLISH -> "Między osiami: wysokość H, odległość D"
    AppLanguage.ENGLISH -> "Between axes: height H, distance D"
    AppLanguage.GERMAN -> "Zwischen den Achsen: Höhe H, Abstand D"
    AppLanguage.FRENCH -> "Entre axes : hauteur H, distance D"
    AppLanguage.ITALIAN -> "Tra gli assi: altezza H, distanza D"
    AppLanguage.RUSSIAN -> "Между осями: высота H, расстояние D"
}

private fun endToEndTitle(language: AppLanguage) = when (language) {
    AppLanguage.POLISH -> "Od końca do końca"
    AppLanguage.ENGLISH -> "End to end"
    AppLanguage.GERMAN -> "Von Ende zu Ende"
    AppLanguage.FRENCH -> "D'une extrémité à l'autre"
    AppLanguage.ITALIAN -> "Da un'estremità all'altra"
    AppLanguage.RUSSIAN -> "От конца до конца"
}
