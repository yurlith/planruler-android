package com.planruler.isometric

import com.planruler.model.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

/** Z dimensions have to be readable on the drawing, in the export and in the cut list. */
class IsoTakeoutLabelTest {
    private val engine = IsometricEngine(IsometricEngine.newSheet("z", "Z", 0L))
    private val network get() = IsoNetwork(engine.sheet)
    private val dn20 = IsoPipeSpec(IsoPipeSystem.HEATING_SUPPLY, 20)
    private val optipress = product("optipress", 22.0)
    private val screen = IsoSceneStyle.forScreen(pxPerMm = 0.6, textPx = 29.0)

    private fun <T> IsoResult<T>.ok(): T = (this as? IsoResult.Ok)?.value ?: throw AssertionError("$this")
    private fun product(family: String, d: Double) = SwissPipeLibrary.spec(
        SwissPipeLibrary.catalog.first { it.familyId == family && it.size.outsideMm == d }, IsoPipeSystem.HEATING_SUPPLY)
    private fun run(delta: Vec3, from: IsoNodeId? = null, spec: IsoPipeSpec = optipress) =
        engine.addRun(if (from == null) RunStart.Point(Vec3.ZERO) else RunStart.Node(from), delta, spec).ok()
    private fun z(scene: IsoScene) = scene.texts.filter { it.role == IsoRole.TAKEOUT }

    @Test fun automaticElbowsShowZOnceEachAndListEveryCut() {
        val a = run(Vec3(1000.0, 0.0, 0.0))
        val b = run(Vec3(0.0, 0.0, 800.0), a.endNodeId)
        run(Vec3(0.0, 600.0, 0.0), b.endNodeId)
        val labels = z(IsoSceneBuilder.build(engine.sheet, screen))
        assertEquals(listOf("Z 26", "Z 26"), labels.map { it.text })
        assertEquals(setOf(a.endNodeId, b.endNodeId), labels.map { it.nodeId }.toSet())
        // No fitting was picked by hand: this list used to be empty.
        assertEquals(listOf(974.0, 748.0, 574.0), IsoTakeoff.of(engine.sheet).cuts.map { it.lengthMm })
    }

    @Test fun teePortsKeepTheirOwnZ() {
        val pipe = product("optipress", 15.0)
        val a = run(Vec3(1000.0, 0.0, 0.0), spec = pipe)
        run(Vec3(1000.0, 0.0, 0.0), a.endNodeId, pipe)
        val row = requireNotNull(IsoCuts.article("81010.56"))
        engine.setFitting(a.endNodeId, IsoCuts.choices(network, a.endNodeId, row).single()).ok()
        run(Vec3(0.0, 0.0, 1000.0), a.endNodeId, SwissPipeLibrary.spec(SwissPipeLibrary.catalog.single {
            it.familyId == "optipress" && it.variant == pipe.libraryVariant && it.size.outsideMm == 18.0 }, IsoPipeSystem.HEATING_SUPPLY))
        val shown = z(IsoSceneBuilder.build(engine.sheet, screen)).map { it.text }
        assertEquals(3, shown.size)
        assertEquals(2, shown.count { it.endsWith(" 23") })
        assertEquals(1, shown.count { it.endsWith(" 22") })
        // Every value, or the leader it hangs on, starts at the run it is deducted from.
        val scene = IsoSceneBuilder.build(engine.sheet, screen)
        val projection = IsoProjection.of(engine.sheet.projection)
        engine.sheet.pipes.forEach { p ->
            val end = IsoCuts.end(network, p, a.endNodeId)
            val label = z(scene).filter { it.text == DefaultIsoLabeler.takeout(end.symbol, end.zMm!!) }
            val leaders = scene.strokes.filter { it.role == IsoRole.TAKEOUT }.map { it.points.first() }
            val line = listOf(p.from, p.to).map { projection.project(network.position(it)!!) }
            val reach = screen.textHeightMm
            assertTrue(end.symbol, label.any { t ->
                polygonSegmentDistance(IsoSceneBuilder.textBox(t), line[0], line[1]) < reach * 3.0
            } || leaders.any { segmentDistance(it, it, line[0], line[1]) < reach * 0.6 })
        }
    }

    @Test fun labelsNeverCoverRunsOrOtherText() {
        var node = run(Vec3(700.0, 0.0, 0.0)).endNodeId
        listOf(Vec3(0.0, 0.0, 500.0), Vec3(0.0, 600.0, 0.0), Vec3(400.0, 0.0, 0.0), Vec3(0.0, 0.0, -700.0), Vec3(0.0, 500.0, 0.0))
            .forEach { node = run(it, node).endNodeId }
        val scene = IsoSceneBuilder.build(engine.sheet, screen)
        System.getProperty("iso.svg")?.let { java.io.File(it).writeText(IsoExport.svg(scene, screen, "z")) }
        val labels = z(scene)
        assertEquals(5, labels.size)
        labels.forEach { label ->
            val box = IsoSceneBuilder.textBox(label)
            scene.strokes.filter { it.role == IsoRole.PIPE }.forEach { pipe ->
                assertTrue(polygonSegmentDistance(box, pipe.points[0], pipe.points[1]) > label.heightMm * 0.7)
            }
            scene.texts.filter { it !== label }.forEach { assertTrue(it.text, polygonDistance(box, IsoSceneBuilder.textBox(it)) > 0.0) }
        }
    }

    @Test fun exportsCarryZAndTheSwitchHidesIt() {
        val a = run(Vec3(1000.0, 0.0, 0.0))
        run(Vec3(0.0, 0.0, 800.0), a.endNodeId)
        val style = IsoSceneStyle.forPaper(IsoExport.paperScaleFor(engine.sheet))
        fun scene() = IsoSceneBuilder.build(engine.sheet, style)
        assertTrue(IsoExport.svg(scene(), style, "Z").contains("Z 26"))
        assertTrue(IsoExport.dxf(scene(), style).contains("Z 26"))
        engine.setDisplay(takeouts = false)
        assertTrue(z(scene()).isEmpty())
        engine.undo()
        assertEquals(1, z(scene()).size)
    }

    @Test fun sheetsSavedBeforeThisSwitchShowZ() {
        val json = Json { encodeDefaults = true }
        val saved = json.encodeToString(IsometricSheet.serializer(), engine.sheet)
        assertTrue(saved.contains("\"showTakeouts\":true"))
        assertTrue(json.decodeFromString(IsometricSheet.serializer(), saved.replace(",\"showTakeouts\":true", "")).showTakeouts)
    }

    @Test fun oneProductGivesZToAWholeSketchedLine() {
        val a = run(Vec3(1000.0, 0.0, 0.0), spec = dn20)
        val b = run(Vec3(0.0, 0.0, 800.0), a.endNodeId, dn20)
        val d = run(Vec3(0.0, 0.0, 500.0), b.endNodeId, dn20.copy(material = "Steel"))
        val e = run(Vec3(0.0, -600.0, 0.0), b.endNodeId, dn20.copy(system = IsoPipeSystem.COLD_WATER))
        assertTrue(z(IsoSceneBuilder.build(engine.sheet, screen)).isEmpty())
        assertEquals(0, engine.applyProductToLine(a.pipeId).ok())

        engine.setPipeSpec(listOf(a.pipeId), optipress).ok()
        val before = engine.sheet
        assertEquals(1, engine.applyProductToLine(a.pipeId).ok())
        val specs = engine.sheet.pipes.associate { it.id to it.spec }
        assertEquals(optipress, specs[b.pipeId])
        // A deliberate material and another service stay as they were.
        listOf(d, e).forEach { run -> assertEquals(before.pipes.single { it.id == run.pipeId }.spec, specs[run.pipeId]) }
        assertEquals(listOf("Z 26"), z(IsoSceneBuilder.build(engine.sheet, screen)).map { it.text })
        engine.undo()
        assertEquals(before, engine.sheet)
        // Press pipes have no DN of their own, so a line sketched in two sizes is not guessed.
        run(Vec3(0.0, 600.0, 0.0), b.endNodeId, dn20.copy(nominalDiameter = 32))
        assertEquals(0, engine.applyProductToLine(a.pipeId).ok())
    }

    @Test fun weldedSteelDeductsZAndTheWeldGap() {
        val steel = product("steel", 60.3)
        val a = run(Vec3(1000.0, 0.0, 0.0), spec = steel)
        val b = run(Vec3(0.0, 0.0, 800.0), a.endNodeId, steel)
        val c = run(Vec3(0.0, 500.0, 500.0), b.endNodeId, steel)
        run(Vec3(0.0, 300.0, 300.0), c.endNodeId, steel)
        fun lengths() = IsoTakeoff.of(engine.sheet).cuts.map { it.lengthMm!! }
        // DN 50, R 76: Z 76 at 90° and 31.48 at 45°, the numbers of the offset calculator.
        val z45 = 76.0 * kotlin.math.tan(Math.toRadians(22.5))
        val slope = 500.0 * kotlin.math.sqrt(2.0)
        listOf(1000.0 - 76 - 2, 800.0 - 76 - z45 - 4, slope - z45 - 2 - 1, slope * 0.6 - 1).zip(lengths())
            .forEach { (expected, actual) -> assertEquals(expected, actual, 1e-6) }
        assertEquals(4, lengths().size)
        assertEquals(listOf("Z 76", "Z 31.5"), z(IsoSceneBuilder.build(engine.sheet, screen)).map { it.text })
        engine.setWeldGap(0.0).ok()
        assertEquals(924.0, lengths()[0], 1e-6)
        engine.undo()
        assertTrue(engine.setWeldGap(10.5) is IsoResult.Error)

        run(Vec3(0.0, 400.0, 0.0), a.endNodeId, steel)
        // Three pipes at right angles without a through run are not a tee.
        assertEquals(IsoCutIssue.MISSING_Z, IsoCuts.end(network, network.pipesById.getValue(a.pipeId), a.endNodeId).issue)
        engine.undo()
        run(Vec3(600.0, 0.0, 0.0), a.endNodeId, steel)
        val tee = IsoCuts.end(network, network.pipesById.getValue(b.pipeId), a.endNodeId)
        assertEquals(FittingKind.TEE, tee.kind)
        assertEquals(64.0, tee.zMm!!, 0.0)
        // Another diameter is never paired with the equal tee, and a bare DN is not steel.
        engine.setPipeSpec(listOf(b.pipeId), product("steel", 48.3)).ok()
        assertEquals(IsoCutIssue.MISSING_Z, IsoCuts.end(network, network.pipesById.getValue(a.pipeId), a.endNodeId).issue)
        assertNull(IsoWeld.dn(dn20))
    }

    @Test fun zAndLevelMarksKeepOffTheEndCircles() {
        val a = run(Vec3(1000.0, 0.0, 0.0))
        val b = run(Vec3(0.0, 0.0, 800.0), a.endNodeId)
        run(Vec3(0.0, 600.0, 0.0), b.endNodeId)
        val projection = IsoProjection.of(engine.sheet.projection)
        val markers = listOf(a.endNodeId, b.endNodeId).map {
            IsoMarker(projection.project(network.position(it)!!), screen.textHeightMm * 1.4)
        }
        fun covered(scene: IsoScene) = scene.texts.filter { it.role == IsoRole.TAKEOUT || it.role == IsoRole.ELEVATION }
            .filter { text -> markers.any { polygonSegmentDistance(IsoSceneBuilder.textBox(text), it.center, it.center) < it.radiusMm } }
        val scene = IsoSceneBuilder.build(engine.sheet, screen, markers = markers)
        assertEquals(2, z(scene).size)
        assertTrue(scene.texts.any { it.role == IsoRole.ELEVATION })
        assertTrue(covered(scene).isEmpty())
    }
}
