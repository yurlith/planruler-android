package com.planruler.isometric

import com.planruler.model.Fitting
import com.planruler.model.FittingKind
import com.planruler.model.IsoComponentKind
import com.planruler.model.IsoPipeSystem
import com.planruler.model.IsometricSheet
import com.planruler.model.SwissPipeLibrary
import kotlin.math.abs
import kotlin.math.roundToInt

data class IsoPipeTotal(
    val system: IsoPipeSystem,
    val nominalDiameter: Int?,
    val material: String?,
    val runCount: Int,
    val lengthMm: Double,
    /** Part of [lengthMm] that runs vertically (risers and drops). */
    val verticalMm: Double,
)

data class IsoFittingTotal(
    val kind: IsoFittingKind,
    val system: IsoPipeSystem,
    val nominalDiameter: Int?,
    val branchDiameter: Int?,
    /** Catalogue angle for elbows; null for other kinds or special bends. */
    val standardAngleDeg: Int?,
    /** Rounded bend of a special elbow, so 37° bends are not merged with 52° bends. */
    val specialAngleDeg: Int?,
    val count: Int,
    val physicalSizeLabel: String? = null,
    val material: String? = null,
)

data class IsoComponentTotal(val kind: IsoComponentKind, val nominalDiameter: Int?, val count: Int)

data class IsoArticleTotal(val fitting: Fitting, val system: IsoPipeSystem, val count: Int)

data class IsoBillOfMaterials(
    val pipes: List<IsoPipeTotal>,
    val fittings: List<IsoFittingTotal>,
    val components: List<IsoComponentTotal>,
    val articles: List<IsoArticleTotal> = emptyList(),
    /** Individual pipe cuts, in sheet order. Blocked cuts have a reason instead of a length. */
    val cuts: List<IsoCut> = emptyList(),
) {
    val totalLengthMm: Double get() = pipes.sumOf { it.lengthMm }
    val elbowCount: Int get() = fittings.filter { it.kind == IsoFittingKind.ELBOW }.sumOf { it.count } +
        articles.filter { it.fitting.kind == FittingKind.ELBOW }.sumOf { it.count }
    val teeCount: Int get() = fittings.filter { it.kind == IsoFittingKind.TEE }.sumOf { it.count } +
        articles.filter { it.fitting.kind == FittingKind.TEE }.sumOf { it.count }
}

/** The bill of materials of a sheet: one calculation for the screen, CSV and drawings. */
object IsoTakeoff {
    fun of(sheet: IsometricSheet): IsoBillOfMaterials {
        val network = IsoNetwork(sheet)
        val pipes = sheet.pipes
            .groupBy { Triple(it.spec.system, it.spec.nominalDiameter, it.spec.material?.trim()?.takeIf(String::isNotEmpty)) }
            .map { (key, group) ->
                var vertical = 0.0
                val length = group.sumOf { pipe ->
                    val a = network.position(pipe.from) ?: return@sumOf 0.0
                    val b = network.position(pipe.to) ?: return@sumOf 0.0
                    vertical += abs(b.z - a.z).takeIf { horizontalLength(a, b) < VERTICAL_SLACK_MM } ?: 0.0
                    a.distanceTo(b)
                }
                IsoPipeTotal(key.first, key.second, key.third, group.size, length, vertical)
            }
            .sortedWith(compareBy<IsoPipeTotal> { it.system.ordinal }.thenByDescending { it.nominalDiameter ?: 0 })

        // A saved selection owns its node even when it needs fixing. Never silently
        // replace a stale article by a topology-based fitting or an open end.
        val assigned = sheet.nodes.filter { it.fitting != null }
        val articles = assigned.mapNotNull { node ->
            val joint = node.fitting ?: return@mapNotNull null
            if (!IsoCuts.verified(network, node.id, joint)) return@mapNotNull null
            val fitting = IsoCuts.article(joint.article) ?: return@mapNotNull null
            val system = network.incident[node.id]?.firstOrNull()?.spec?.system ?: return@mapNotNull null
            fitting to system
        }.groupingBy { it }.eachCount()
            .map { (key, count) -> IsoArticleTotal(key.first, key.second, count) }
            .sortedWith(compareBy({ it.fitting.kind }, { it.system }, { it.fitting.article }))
        // Elbows found automatically deduct their Z exactly like chosen articles. A catalogue pipe
        // still waiting for a fitting is listed with that reason instead of being left out.
        val cuts = sheet.pipes.mapNotNull { pipe ->
            val cut = IsoCuts.of(network, pipe)
            val ends = listOf(cut.a, cut.b)
            val open = ends.any { it.issue == IsoCutIssue.NEED_FITTING }
            val welded = IsoWeld.dn(pipe.spec) != null && ends.any { it.automatic || it.issue != null }
            cut.takeIf {
                it.a.article != null || it.b.article != null || welded || (open && SwissPipeLibrary.entryFor(pipe.spec) != null)
            }
        }
        val fittings = network.fittings()
            .filter { it.kind != IsoFittingKind.COUPLING && network.nodesById[it.nodeId]?.fitting == null }
            .groupBy {
                FittingKey(
                    it.kind,
                    it.system,
                    it.nominalDiameter,
                    it.branchDiameter,
                    it.standardAngleDeg,
                    if (it.kind == IsoFittingKind.ELBOW && it.standardAngleDeg == null) it.angleDeg?.roundToInt() else null,
                    it.physicalSizeLabel, it.material,
                )
            }
            .map { (key, group) ->
                IsoFittingTotal(
                    key.kind,
                    key.system,
                    key.nominal,
                    key.branch,
                    key.standardAngle,
                    key.specialAngle,
                    group.size,
                    key.physicalSizeLabel, key.material,
                )
            }
            .sortedWith(
                compareBy<IsoFittingTotal> { it.kind.ordinal }
                    .thenBy { it.system.ordinal }
                    .thenByDescending { it.nominalDiameter ?: 0 }
                    .thenByDescending { it.standardAngleDeg ?: it.specialAngleDeg ?: 0 },
            )

        val components = sheet.components
            .groupBy { component ->
                val size = component.pipeId?.let { network.pipesById[it]?.spec?.nominalDiameter }
                    ?: component.nodeId?.let { node -> network.incident[node].orEmpty().mapNotNull { it.spec.nominalDiameter }.maxOrNull() }
                component.kind to size
            }
            .map { (key, group) -> IsoComponentTotal(key.first, key.second, group.size) }
            .sortedWith(compareBy<IsoComponentTotal> { it.kind.ordinal }.thenByDescending { it.nominalDiameter ?: 0 })

        return IsoBillOfMaterials(pipes, fittings, components, articles, cuts)
    }

    private fun horizontalLength(a: Vec3, b: Vec3) = kotlin.math.hypot(b.x - a.x, b.y - a.y)

    private data class FittingKey(
        val kind: IsoFittingKind,
        val system: IsoPipeSystem,
        val nominal: Int?,
        val branch: Int?,
        val standardAngle: Int?,
        val specialAngle: Int?,
        val physicalSizeLabel: String?,
        val material: String?,
    )

    private const val VERTICAL_SLACK_MM = 1.0
}
