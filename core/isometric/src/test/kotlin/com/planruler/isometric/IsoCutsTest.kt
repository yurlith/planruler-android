package com.planruler.isometric

import com.planruler.model.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class IsoCutsTest {
    private val engine = IsometricEngine(IsometricEngine.newSheet("cuts", "Cuts", 0L))
    private val network get() = IsoNetwork(engine.sheet)

    private fun <T> IsoResult<T>.ok(): T = when (this) {
        is IsoResult.Ok -> value
        is IsoResult.Error -> throw AssertionError("Unexpected error: $error")
    }

    private fun spec(family: String, diameter: Int): IsoPipeSpec {
        val variant = when (family) {
            "optipress" -> "Aquaplus 1.4401/1.4404"
            "mapress" -> "Edelstahl 1.4401"
            "flowfit" -> "FlowFit ML"
            else -> error(family)
        }
        val entry = SwissPipeLibrary.sizes(family, variant).single { it.size.outsideMm == diameter.toDouble() }
        return SwissPipeLibrary.spec(entry, IsoPipeSystem.COLD_WATER)
    }

    private fun runPipe(spec: IsoPipeSpec, delta: Vec3 = Vec3(1000.0, 0.0, 0.0), from: IsoNodeId? = null) =
        engine.addRun(if (from == null) RunStart.Point(Vec3.ZERO) else RunStart.Node(from), delta, spec).ok()

    private fun choices(node: IsoNodeId, article: String) =
        IsoCuts.choices(network, node, FittingCatalog.entries.single { it.article == article })

    private fun fit(node: IsoNodeId, article: String) = engine.setFitting(node, choices(node, article).single()).ok()
    private fun cut(run: RunAdded) = IsoCuts.of(network, network.pipesById.getValue(run.pipeId))

    @Test fun twoFlangesDeductZFromTheTrueLengthAndNotTheFlangeHeight() {
        val pipe = runPipe(spec("optipress", 22), Vec3(300.0, 0.0, 400.0))
        fit(pipe.startNodeId, "80049.24")
        assertEquals(453.0, cut(pipe).lengthMm)
        assertNull(cut(pipe).minimumMm)
        fit(pipe.endNodeId, "80049.24")
        assertEquals(406.0, cut(pipe).lengthMm)
        engine.setFitting(pipe.startNodeId, null).ok()
        assertEquals(453.0, cut(pipe).lengthMm)
    }

    @Test fun minimumPressLengthIsInclusiveAndNonPositiveCutsAreSuppressed() {
        val pipe = runPipe(spec("optipress", 22), Vec3(140.0, 0.0, 0.0))
        fit(pipe.startNodeId, "80049.24")
        fit(pipe.endNodeId, "80049.24")
        assertEquals(46.0, cut(pipe).minimumMm)
        assertEquals(46.0, cut(pipe).lengthMm)
        engine.setPipeLength(pipe.pipeId, 139.99).ok()
        assertEquals(IsoCutIssue.BELOW_MINIMUM, cut(pipe).issue)
        assertNull(cut(pipe).lengthMm)
        engine.setPipeLength(pipe.pipeId, 94.0).ok()
        assertEquals(IsoCutIssue.TOO_SHORT, cut(pipe).issue)
        assertNull(cut(pipe).lengthMm)
    }

    @Test fun explicitFlangeAndAutomaticElbowEachCountOnce() {
        val pipe = runPipe(spec("optipress", 22))
        fit(pipe.startNodeId, "80049.24")
        runPipe(spec("optipress", 22), Vec3(0.0, 0.0, 400.0), pipe.endNodeId)
        val result = cut(pipe)
        assertTrue(result.b.automatic)
        assertEquals("80000.24", result.b.article)
        assertEquals(927.0, result.lengthMm)
    }

    @Test fun nussbaumTeeBindsPerpendicularBranchAndFreesItOnDeletion() {
        val incoming = runPipe(spec("optipress", 15))
        val node = incoming.endNodeId
        val outgoing = runPipe(spec("optipress", 15), from = node)
        fit(node, "81010.56")
        val branch = runPipe(spec("optipress", 18), Vec3(0.0, 0.0, 500.0), node)
        assertEquals(977.0, cut(incoming).lengthMm)
        assertEquals(977.0, cut(outgoing).lengthMm)
        assertEquals(478.0, cut(branch).lengthMm)
        assertEquals("Z2", cut(branch).a.symbol)
        engine.deletePipe(branch.pipeId).ok()
        assertNull(network.nodesById.getValue(node).fitting!!.portPipes[1])
        assertEquals(977.0, cut(incoming).lengthMm)
        runPipe(spec("optipress", 18), Vec3(500.0, 500.0, 0.0), node)
        assertTrue(choices(node, "81010.56").isEmpty())
        assertEquals(IsoCutIssue.INCOMPATIBLE, cut(incoming).issue)
        assertNull(cut(outgoing).lengthMm)
    }

    @Test fun asymmetricGeberitTeeUsesManufacturerPortOrderEvenWhenDrawnInReverse() {
        val small = runPipe(spec("mapress", 18))
        val node = small.endNodeId
        val large = runPipe(spec("mapress", 22), from = node)
        val branch = runPipe(spec("mapress", 15), Vec3(0.0, -500.0, 0.0), node)
        assertEquals(IsoCutIssue.NEED_FITTING, cut(branch).issue)
        fit(node, "31227")
        assertEquals(listOf("Z", "Z1", "Z2"), listOf(cut(large).a.symbol, cut(branch).a.symbol, cut(small).b.symbol))
        assertEquals(984.0, cut(large).lengthMm)
        assertEquals(477.0, cut(branch).lengthMm)
        assertEquals(972.0, cut(small).lengthMm)
    }

    @Test fun flowFitReducerTakesOneZBetweenStopsWhicheverStopIsTheDatum() {
        val large = runPipe(spec("flowfit", 20))
        val node = large.endNodeId
        val small = runPipe(spec("flowfit", 16), from = node)
        val plans = choices(node, "620.031.00.1")
        assertEquals(2, plans.size)
        for (plan in plans) {
            engine.setFitting(node, plan).ok()
            val firstStop = plan.joint.referencePort == 0
            assertEquals(if (firstStop) 1000.0 else 981.0, cut(large).lengthMm)
            assertEquals(if (firstStop) 981.0 else 1000.0, cut(small).lengthMm)
        }
    }

    @Test fun nussbaumSpigotReducerDeductsOnlyOnTheSocketSide() {
        val small = runPipe(spec("optipress", 15))
        fit(small.startNodeId, "80021.24")
        assertEquals(970.0, cut(small).lengthMm)
        val large = runPipe(spec("optipress", 18), from = small.endNodeId)
        assertTrue(choices(large.endNodeId, "80021.24").isEmpty())
        assertTrue(choices(small.endNodeId, "80021.24").isEmpty())
    }

    @Test fun spigotEndIsNotASocketAndMissingZCannotBeReplacedByHOrL() {
        val small = runPipe(spec("mapress", 15))
        fit(small.startNodeId, "32305")
        assertEquals(IsoCutIssue.MISSING_Z, cut(small).issue)
        assertNull(cut(small).lengthMm)
        val large = runPipe(spec("mapress", 22), from = small.endNodeId)
        assertTrue(choices(large.endNodeId, "32305").isEmpty())
        assertTrue(choices(small.endNodeId, "32305").isEmpty())
    }

    @Test fun eligibilityChecksSeriesDiameterAndSocketTypeAndRejectsStaleSelection() {
        val pipe = runPipe(spec("mapress", 22))
        val node = pipe.startNodeId
        val allowed = IsoCuts.eligible(network, node)
        assertTrue("33734" in allowed)
        assertFalse("33732" in allowed) // 15 mm
        assertFalse("33744" in allowed) // spigot, not a socket
        assertFalse("80049.24" in allowed) // same diameter, other series
        val plan = choices(node, "33734").single()
        engine.setFitting(node, plan).ok()
        assertEquals(956.0, cut(pipe).lengthMm)
        engine.setPipeSpec(listOf(pipe.pipeId), spec("optipress", 22)).ok()
        assertEquals(IsoCutIssue.INCOMPATIBLE, cut(pipe).issue)
        assertNull(cut(pipe).lengthMm)
        assertTrue(engine.setFitting(node, plan) is IsoResult.Error)
        fit(node, "80049.24")
        assertEquals(953.0, cut(pipe).lengthMm)
    }

    @Test fun teeCannotConnectDifferentServicesEvenWhenTheDimensionsMatch() {
        val cold = runPipe(spec("optipress", 22))
        val hot = spec("optipress", 22).copy(system = IsoPipeSystem.HOT_WATER)
        runPipe(hot, Vec3(0.0, 0.0, 300.0), cold.endNodeId)
        assertTrue(choices(cold.endNodeId, "80010.24").isEmpty())
        assertEquals(IsoCutIssue.NEED_FITTING, cut(cold).issue)
        assertNull(cut(cold).lengthMm)
    }

    @Test fun selectingOnADnSketchAndPromotingThePipeIsOneUndoStep() {
        val sketch = IsoPipeSpec(IsoPipeSystem.COLD_WATER, nominalDiameter = 20)
        val run = runPipe(sketch)
        val plan = choices(run.endNodeId, "80049.24").single()
        assertEquals("81080.24", plan.pipeChanges.getValue(run.pipeId).article)
        assertEquals(sketch, engine.sheet.pipes.single().spec)
        engine.setFitting(run.endNodeId, plan).ok()
        assertEquals(953.0, cut(run).lengthMm)
        engine.undo().ok()
        assertEquals(sketch, engine.sheet.pipes.single().spec)
        assertEquals(1000.0, cut(run).lengthMm)
        engine.redo().ok()
        assertEquals("81080.24", engine.sheet.pipes.single().spec.catalogArticle)
        assertEquals(953.0, cut(run).lengthMm)
    }

    @Test fun splitAndHealRemapTheFarPortWithoutLosingItsArticle() {
        val pipe = runPipe(spec("optipress", 22))
        fit(pipe.startNodeId, "80049.24")
        fit(pipe.endNodeId, "80049.24")
        val middle = engine.splitPipe(pipe.pipeId, 400.0).ok()
        val far = engine.sheet.pipes.single { it.to == pipe.endNodeId }
        assertNotEquals(pipe.pipeId, far.id)
        assertEquals(far.id, network.nodesById.getValue(pipe.endNodeId).fitting!!.portPipes.single())
        assertEquals(47.0, IsoCuts.of(network, far).b.zMm)
        engine.deleteNode(middle).ok()
        assertEquals(906.0, IsoCuts.of(network, engine.sheet.pipes.single()).lengthMm)
    }

    @Test fun restoredJointMustStillMatchTheCatalogueBeforeCutting() {
        val pipe = runPipe(spec("mapress", 22))
        fit(pipe.startNodeId, "33734")
        fit(pipe.endNodeId, "31227")
        val json = Json.encodeToString(IsometricSheet.serializer(), engine.sheet)
        val saved = Json.decodeFromString(IsometricSheet.serializer(), json)
        assertEquals(engine.sheet, saved)
        engine.load(saved)
        assertEquals(940.0, cut(pipe).lengthMm)
        val stale = saved.nodes.map { node ->
            if (node.id == pipe.startNodeId) node.copy(fitting = node.fitting!!.copy(zMm = listOf(43.0))) else node
        }
        engine.load(saved.copy(nodes = stale))
        assertEquals(IsoCutIssue.INCOMPATIBLE, cut(pipe).issue)
        assertNull(cut(pipe).lengthMm)
    }

    /** Published 40/40/45 contradicts the mirror symmetry of the run, so no length may be offered. */
    @Test fun teeWithContradictoryPublishedZWithholdsEveryCut() {
        val conflicting = FittingCatalog.entries.filter { it.hasConflictingRunZ }
        assertEquals(listOf("84242.48"), conflicting.map { it.article })
        val sizes = SwissPipeLibrary.sizes("optiflex", "Flowpress formstabil")
        fun flowpress(d: Double) = SwissPipeLibrary.spec(sizes.single { it.size.outsideMm == d }, IsoPipeSystem.COLD_WATER)
        val incoming = runPipe(flowpress(50.0))
        val node = incoming.endNodeId
        val outgoing = runPipe(flowpress(50.0), from = node)
        val branch = runPipe(flowpress(25.0), Vec3(0.0, 0.0, 500.0), node)
        fit(node, "84242.48")
        for (run in listOf(incoming, outgoing, branch)) {
            assertEquals(IsoCutIssue.MISSING_Z, cut(run).issue)
            assertNull(cut(run).lengthMm)
        }
    }

    @Test fun componentsBlockTheCutUntilTheirDimensionsAreKnown() {
        val pipe = runPipe(spec("optipress", 22))
        val inline = engine.addComponent(IsoComponentKind.BALL_VALVE, pipe.pipeId).ok()
        assertEquals(IsoCutIssue.COMPONENT, cut(pipe).issue)
        assertNull(cut(pipe).lengthMm)
        engine.removeComponent(inline).ok()
        engine.addComponentAtNode(IsoComponentKind.PLUG, pipe.startNodeId).ok()
        assertTrue(choices(pipe.startNodeId, "80049.24").isEmpty())
        assertEquals(IsoCutIssue.COMPONENT, cut(pipe).issue)
    }
}
