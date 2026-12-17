package com.planruler.isometric

import com.planruler.model.*
import org.junit.Assert.*
import org.junit.Test

class IsoTakeoffCutTest {
    private fun node(id: String, x: Double, y: Double = 0.0) = IsoNode(IsoNodeId(id), IsoPoint(x, y, 0.0))

    private fun pipe(id: String, from: IsoNode, to: IsoNode, article: String): IsoPipe {
        // The same ML tube is also listed under PushFit. These tests use FlowFit sockets.
        val product = SwissPipeLibrary.catalog.single {
            it.article == article && (it.familyId == "optipress" || it.familyId == "flowfit")
        }
        return IsoPipe(IsoPipeId(id), from.id, to.id, SwissPipeLibrary.spec(product, IsoPipeSystem.HEATING_SUPPLY))
    }

    private fun sheet(nodes: List<IsoNode>, pipes: List<IsoPipe>) = IsometricSheet(
        IsometricSheetId("sheet"), "Test", nodes = nodes, pipes = pipes, createdAtEpochMs = 0, modifiedAtEpochMs = 0,
    )

    @Test fun twoFlangesAreTwoPartsButOnePipeCut() {
        val a = node("a", 0.0)
        val b = node("b", 1_000.25)
        val run = pipe("ab", a, b, "55080.26")
        val model = sheet(listOf(a, b), listOf(run))
        val flange = IsoCuts.choices(IsoNetwork(model), a.id, requireNotNull(IsoCuts.article("55049.26"))).single().joint
        val selected = model.copy(nodes = model.nodes.map { it.copy(fitting = flange) })
        val bom = IsoTakeoff.of(selected)
        assertEquals(1_000.25, bom.totalLengthMm, 0.0)
        assertEquals(912.25, bom.cuts.single().lengthMm!!, 0.0)
        assertEquals("55049.26", bom.articles.single().fitting.article)
        assertEquals(2, bom.articles.single().count)
        assertEquals(IsoPipeSystem.HEATING_SUPPLY, bom.articles.single().system)
        assertTrue(bom.fittings.isEmpty())

        val short = selected.copy(nodes = listOf(selected.nodes.first(), node("b", 140.0).copy(fitting = flange)))
        val blocked = IsoTakeoff.of(short).cuts.single()
        assertEquals(IsoCutIssue.BELOW_MINIMUM, blocked.issue)
        assertNull(blocked.lengthMm)

        val cleared = IsoTakeoff.of(model)
        assertTrue(cleared.articles.isEmpty())
        assertTrue(cleared.cuts.isEmpty())
        assertEquals(2, cleared.fittings.single().count)
    }

    @Test fun geberitReducerDeductsItsLengthOnlyOnceAndSkipsUnrelatedRuns() {
        val a = node("a", 0.0)
        val b = node("b", 1_000.0)
        val c = node("c", 1_500.0)
        val d = node("d", 2_000.0)
        val e = node("e", 2_300.0)
        val model = sheet(listOf(a, b, c, d, e), listOf(
            pipe("ab", a, b, "619.011.00.1"), pipe("bc", b, c, "619.010.00.1"), pipe("de", d, e, "619.011.00.1"),
        ))
        val fitting = requireNotNull(IsoCuts.article("620.031.00.1"))
        val reducer = IsoCuts.choices(IsoNetwork(model), b.id, fitting).single { it.joint.referencePort == 0 }.joint
        val bom = IsoTakeoff.of(model.copy(nodes = listOf(a, b.copy(fitting = reducer), c, d, e)))
        assertEquals(1_800.0, bom.totalLengthMm, 0.0)
        assertEquals(listOf(1_000.0, 481.0), bom.cuts.map { it.lengthMm })
        assertEquals(listOf(20.0, 16.0), bom.articles.single().fitting.diameters)
        assertTrue(bom.fittings.none { it.kind == IsoFittingKind.REDUCER })
    }

    @Test fun teeUsesThreePortsAndNeverFallsBackToAnAutomaticTeeOnMismatch() {
        val p = node("p", 0.0)
        val a = node("a", -1_000.0)
        val b = node("b", 0.0, 1_000.0)
        val c = node("c", 1_000.0)
        val model = sheet(listOf(p, a, b, c), listOf(a, b, c).map { pipe(it.id.value, p, it, "55080.24") })
        val tee = IsoCuts.choices(IsoNetwork(model), p.id, requireNotNull(IsoCuts.article("55010.24"))).single().joint
        val selected = model.copy(nodes = listOf(p.copy(fitting = tee), a, b, c))
        val bom = IsoTakeoff.of(selected)
        assertEquals(1, bom.teeCount)
        assertEquals(1, bom.articles.single().count)
        assertEquals(listOf(976.0, 973.0, 976.0), bom.cuts.map { it.lengthMm })

        val changed = selected.copy(pipes = selected.pipes.map {
            if (it.to == b.id) pipe(it.id.value, p, b, "55080.26") else it
        })
        val invalid = IsoTakeoff.of(changed)
        assertEquals(0, invalid.teeCount)
        assertTrue(invalid.articles.isEmpty())
        assertEquals(3, invalid.cuts.size)
        assertTrue(invalid.cuts.all { it.lengthMm == null && it.issue == IsoCutIssue.INCOMPATIBLE })
    }
}
