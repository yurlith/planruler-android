package com.planruler.isometric

import com.planruler.model.*
import kotlin.math.abs

data class IsoPlacement(
    val joint: IsoJoint,
    /** DN-only sketch pipes that will acquire a concrete product after confirmation. */
    val pipeChanges: Map<IsoPipeId, PipeCatalogSize>,
)

enum class IsoCutIssue { NEED_FITTING, INCOMPATIBLE, MISSING_Z, COMPONENT, TOO_SHORT, BELOW_MINIMUM }

data class IsoEndCut(
    val article: String? = null,
    val zMm: Double? = null,
    val symbol: String = "Z",
    val issue: IsoCutIssue? = null,
    val automatic: Boolean = false,
    /** Kind of an [automatic] fitting. */
    val kind: FittingKind = FittingKind.ELBOW,
    /** Weld gap deducted besides [zMm]; zero for press fittings and open ends. */
    val gapMm: Double = 0.0,
)

data class IsoCut(
    val pipe: IsoPipe,
    val spanMm: Double,
    val a: IsoEndCut,
    val b: IsoEndCut,
    val minimumMm: Double?,
    val issue: IsoCutIssue?,
) {
    val lengthMm: Double? get() = if (issue == null && a.zMm != null && b.zMm != null) spanMm - a.zMm - b.zMm - a.gapMm - b.gapMm else null

    /** Everything subtracted from [spanMm], in the order it is written out. */
    val deductionsMm: List<Double?> get() = listOf(a.zMm, b.zMm) + listOf(a.gapMm, b.gapMm).filter { it > 0.0 }
}

/** All calculations use true 3D length. Display rounding happens only in the UI. */
object IsoCuts {
    private val byArticle by lazy { FittingCatalog.entries.associateBy { it.article } }
    fun article(id: String): Fitting? = byArticle[id]

    private val sizes by lazy {
        SwissPipeLibrary.catalog.filterNot { it.familyId == "stainless" || it.familyId == "pex" }
            .groupBy { FittingCatalog.seriesFor(it) to it.size.outsideMm }
    }

    private fun socketPorts(row: Fitting): List<Int> = when (row.kind) {
        FittingKind.FLANGE -> if (row.endType == null && "Z" in row.dimensions) listOf(0) else emptyList()
        FittingKind.TEE -> listOf(0, 1, 2)
        FittingKind.REDUCER -> if (row.isSpigot) listOf(1) else listOf(0, 1)
        FittingKind.ELBOW -> if (row.isSpigot) emptyList() else listOf(0, 1)
        FittingKind.COUPLING -> listOf(0, 1)
    }

    /** Symbols in Swiss drawings are case sensitive and numbering differs by manufacturer. */
    fun symbol(row: Fitting, port: Int): String {
        if (row.kind != FittingKind.TEE) return "Z"
        val dims = row.dimensions
        return when {
            "Z3" in dims -> "Z" + (port + 1)
            port == 0 -> "Z"
            "Z$port" in dims -> "Z$port"
            port == 2 && row.diameters[0] == row.diameters[2] -> "Z"
            row.diameters.distinct().size == 1 && "Z1" !in dims -> "Z"
            else -> "Z$port"
        }
    }

    private fun references(row: Fitting): List<Int?> = when (row.kind) {
        FittingKind.REDUCER -> if (row.isSpigot) listOf(0) else listOf(0, 1)
        FittingKind.COUPLING -> listOf(0, 1)
        else -> listOf(null)
    }

    /** One Z on a reducer/coupling is the entire distance between the two stops.
     * Place the node at ONE stop. Never charge that distance to both adjoining pipes. */
    private fun makeJoint(row: Fitting, ports: List<IsoPipeId?>, reference: Int?): IsoJoint {
        val z = ports.indices.map { i ->
            if (row.hasConflictingRunZ) null else if (i == reference) 0.0 else row.dimensions[symbol(row, i)]
        }
        return IsoJoint(row.article, row.kind, row.diameters, ports, z, reference)
    }

    fun options(network: IsoNetwork, node: IsoNodeId, row: Fitting): List<IsoPlacement> {
        val pipes = network.incident[node].orEmpty()
        val ports = socketPorts(row)
        if (pipes.isEmpty() || pipes.size > ports.size || network.componentsAt(node).isNotEmpty() ||
            pipes.any { it.spec.system != pipes[0].spec.system }) return emptyList()
        if (row.kind == FittingKind.COUPLING && pipes.size != 2) return emptyList()
        if (row.kind == FittingKind.ELBOW && pipes.size != 2) return emptyList()
        val available = mutableListOf<IsoPlacement>()
        val bindings = MutableList<IsoPipeId?>(row.diameters.size) { null }
        val changes = mutableMapOf<IsoPipeId, PipeCatalogSize>()
        val directions = pipes.map { network.directionFrom(it, node) ?: return emptyList() }
        val chart = pipes.map { SwissPipeLibrary.entryFor(it.spec) }
        fun bind(index: Int) {
            if (index == pipes.size) {
                for (ref in references(row)) {
                    if (ref != null && pipes.size == 1 && bindings[ref] != null) continue
                    available += IsoPlacement(makeJoint(row, bindings.toList(), ref), changes.toMap())
                }
                return
            }
            val pipe = pipes[index]
            val known = chart[index]
            for (port in ports) {
                if (bindings[port] != null) continue
                val d = row.diameters[port]
                if (known != null) {
                    if (known.size.outsideMm != d || FittingCatalog.seriesFor(known) != row.series) continue
                } else {
                    // An unconfigured DN sketch is only promoted through an explicit confirmation.
                    // Custom/other series must first be changed in the pipe size selector.
                    val spec = pipe.spec
                    if (spec.libraryFamilyId != null || spec.outsideDiameterMm != null || !spec.material.isNullOrBlank()) continue
                    if (sizes[row.series to d]?.singleOrNull() == null) continue
                }
                val ok = (0 until index).all { previous ->
                    val other = bindings.indexOf(pipes[previous].id)
                    val dot = directions[index].dot(directions[previous])
                    val expected = when {
                        row.kind == FittingKind.TEE && (port == 1 || other == 1) -> 0.0
                        row.kind == FittingKind.ELBOW -> -kotlin.math.cos(Math.toRadians(row.angle ?: return@all false))
                        else -> -1.0
                    }
                    abs(dot - expected) < 1e-7
                }
                if (!ok) continue
                if (known == null) changes[pipe.id] = sizes.getValue(row.series to d).single()
                bindings[port] = pipe.id
                bind(index + 1)
                bindings[port] = null
                changes.remove(pipe.id)
            }
        }
        bind(0)
        return available
    }

    /** Collapse symmetric permutations in the picker only. Validation still honours saved port order. */
    fun choices(network: IsoNetwork, node: IsoNodeId, row: Fitting): List<IsoPlacement> =
        options(network, node, row).distinctBy { option ->
            val joint = option.joint
            network.incident[node].orEmpty().map {
                val p = joint.portPipes.indexOf(it.id)
                Triple(row.diameters[p], joint.zMm[p], row.kind == FittingKind.TEE && p == 1)
            }
        }

    fun eligible(network: IsoNetwork, node: IsoNodeId): Set<String> =
        FittingCatalog.entries.asSequence().filter { options(network, node, it).isNotEmpty() }
            .mapTo(linkedSetOf()) { it.article }

    fun verified(network: IsoNetwork, node: IsoNodeId, joint: IsoJoint): Boolean {
        val row = byArticle[joint.article] ?: return false
        return options(network, node, row).any { it.pipeChanges.isEmpty() && it.joint == joint }
    }

    /** Extend an existing tee into a new branch, or free a port after deleting its pipe.
     * Keep incompatible fittings visible for correction, never manufacture a stale cut. */
    internal fun reconcile(sheet: IsometricSheet): IsometricSheet {
        if (sheet.nodes.none { it.fitting != null }) return sheet
        val network = IsoNetwork(sheet)
        return sheet.copy(nodes = sheet.nodes.map { node ->
            val old = node.fitting ?: return@map node
            val row = byArticle[old.article] ?: return@map node
            val ids = network.incident[node.id].orEmpty().map { it.id }
            if (old.portPipes.filterNotNull().toSet() == ids.toSet()) return@map node
            val matches = options(network, node.id, row).filter { plan ->
                val joint = plan.joint
                plan.pipeChanges.isEmpty() && old.copy(portPipes = joint.portPipes) == joint &&
                    old.portPipes.withIndex().all { (i, id) -> id !in ids || joint.portPipes[i] == id }
            }
            // A new connection with more than one possible deduction needs the user's choice.
            val deductions = matches.distinctBy { plan -> ids.map { id ->
                plan.joint.zMm[plan.joint.portPipes.indexOf(id)]
            } }
            if (deductions.size != 1) node else node.copy(fitting = deductions.single().joint)
        })
    }

    /**
     * Pipes joined to [pipe] in the same service that carry only a DN. A pipe with its own
     * product, dimensions or material was chosen on purpose and is never listed. Press products
     * publish no DN, so a line sketched in several sizes is left for the user to set by size.
     */
    fun sketchPipesOnLine(network: IsoNetwork, pipe: IsoPipe): List<IsoPipeId> {
        if (SwissPipeLibrary.entryFor(pipe.spec) == null) return emptyList()
        val seen = linkedSetOf(pipe.id)
        val queue = ArrayDeque(listOf(pipe))
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            listOf(current.from, current.to).flatMap { network.incident[it].orEmpty() }.forEach { next ->
                if (next.spec.system == pipe.spec.system && seen.add(next.id)) queue.addLast(next)
            }
        }
        val sketch = seen.map { network.pipesById.getValue(it) }.filter {
            it.spec.libraryFamilyId == null && it.spec.outsideDiameterMm == null && it.spec.material.isNullOrBlank()
        }
        val dn = pipe.spec.nominalDiameter
        val matching = when {
            dn != null -> sketch.filter { it.spec.nominalDiameter == dn }
            sketch.map { it.spec.nominalDiameter }.distinct().size == 1 -> sketch
            else -> emptyList()
        }
        return matching.map { it.id }
    }

    /** Deduction of the fitting at [node] for [pipe], from a chosen article or a matching elbow. */
    fun end(network: IsoNetwork, pipe: IsoPipe, node: IsoNodeId): IsoEndCut {
        val joint = network.nodesById[node]?.fitting
        if (joint != null) {
            if (!verified(network, node, joint)) return IsoEndCut(joint.article, issue = IsoCutIssue.INCOMPATIBLE)
            val row = byArticle.getValue(joint.article)
            val port = joint.portPipes.indexOf(pipe.id)
            val z = joint.zMm[port] ?: return IsoEndCut(joint.article, issue = IsoCutIssue.MISSING_Z)
            return IsoEndCut(joint.article, z, symbol(row, port))
        }
        if (network.componentsAt(node).isNotEmpty()) return IsoEndCut(issue = IsoCutIssue.COMPONENT)
        val pipes = network.incident[node].orEmpty()
        if (pipes.size == 1) return IsoEndCut(zMm = 0.0)
        if (IsoWeld.dn(pipe.spec) != null) {
            return IsoWeld.end(network, pipe, node) ?: IsoEndCut(issue = IsoCutIssue.MISSING_Z)
        }
        if (pipes.size == 2 && pipes.all { it.spec.system == pipe.spec.system }) {
            val angle = network.fittingAt(node)?.angleDeg
            if (angle != null) {
                val elbow = ElbowCatalog.find(SwissPipeLibrary.entryFor(pipe.spec), angle)
                if (elbow != null && pipes.all { ElbowCatalog.find(SwissPipeLibrary.entryFor(it.spec), angle) == elbow }) {
                    return IsoEndCut(elbow.article, elbow.zMm, automatic = true)
                }
            }
        }
        return IsoEndCut(issue = IsoCutIssue.NEED_FITTING)
    }

    fun of(network: IsoNetwork, pipe: IsoPipe): IsoCut {
        val a = end(network, pipe, pipe.from)
        val b = end(network, pipe, pipe.to)
        val span = network.length(pipe)
        val net = span - (a.zMm ?: 0.0) - (b.zMm ?: 0.0) - a.gapMm - b.gapMm
        val min = if (a.article != null && b.article != null) PressSpacing.minimumMm(pipe.spec) else null
        val issue = a.issue ?: b.issue ?: when {
            network.componentsOn(pipe.id).isNotEmpty() -> IsoCutIssue.COMPONENT
            !net.isFinite() || net < 0.1 -> IsoCutIssue.TOO_SHORT
            min != null && net + 1e-8 < min -> IsoCutIssue.BELOW_MINIMUM
            else -> null
        }
        return IsoCut(pipe, span, a, b, min, issue)
    }
}
