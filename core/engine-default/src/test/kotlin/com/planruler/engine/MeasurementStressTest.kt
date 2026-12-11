package com.planruler.engine

import com.planruler.engine.api.EngineResult
import com.planruler.engine.default.DefaultMeasurementEngine
import com.planruler.model.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

class MeasurementStressTest {
    @Test fun referenceCalibrationRemainsAccurateAcrossUnitsAndFiveThousandSegments() {
        val engine = DefaultMeasurementEngine()
        val random = Random(20261211)
        LengthUnit.entries.forEach { unit ->
            // 800 image pixels represent 8 physical metres, independently of input unit.
            assertTrue(engine.calibrateByReference(DocPoint(0.0, 0.0), DocPoint(800.0, 0.0), unit.fromMeters(8.0), unit) is EngineResult.Ok)
            repeat(1_000) { n ->
                val dx = random.nextDouble(-4000.0, 4000.0)
                val dy = random.nextDouble(-3000.0, 3000.0)
                val line = Measurement(MeasurementId("$unit-$n"), MeasurementType.DISTANCE,
                    listOf(DocPoint(500.0, 600.0), DocPoint(500.0 + dx, 600.0 + dy)), createdAtEpochMs = 1)
                val result = (engine.evaluate(line) as EngineResult.Ok).value as MeasureValue.Length
                assertEquals(hypot(dx, dy) * .01, result.meters, 1e-9)
            }
        }
    }

    @Test fun invalidScaleNeverReplacesTheLastValidCalibration() {
        val engine = DefaultMeasurementEngine()
        engine.calibratePdfRatio(50.0)
        val before = engine.state.value
        listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY).forEach { invalid ->
            assertTrue(engine.calibratePdfRatio(invalid) is EngineResult.Error)
            assertTrue(engine.calibrateByReference(DocPoint(0.0, 0.0), DocPoint(100.0, 0.0), invalid, LengthUnit.METER) is EngineResult.Error)
            assertEquals(before, engine.state.value)
        }
    }

    @Test fun repeatedViewportGesturesAndRecalibrationDoNotAlterStoredGeometry() {
        val engine = DefaultMeasurementEngine()
        val lines = List(2_000) { i -> Measurement(MeasurementId("m$i"), MeasurementType.DISTANCE,
            listOf(DocPoint(i.toDouble(), 100.0), DocPoint(i + 3.0, 104.0)), createdAtEpochMs = 1) }
        engine.restore(Calibration.pdfRatio(50.0), LengthUnit.METER, lines)
        var viewport = ViewportState(1.0, 1000.0, 500.0)
        repeat(500) {
            val transform = ViewportTransform(720.0, 1280.0, viewport)
            val focus = ScreenPoint(230.0, 370.0)
            val before = transform.screenToDocument(focus)
            viewport = transform.zoomAt(if (it % 2 == 0) 1.2 else 1 / 1.2, focus)
            val after = ViewportTransform(720.0, 1280.0, viewport).screenToDocument(focus)
            assertEquals(before.x, after.x, 1e-9)
            assertEquals(before.y, after.y, 1e-9)
        }
        repeat(20) { engine.calibratePdfRatio(100.0); engine.undo(); engine.redo(); engine.undo() }
        assertEquals(lines, engine.state.value.measurements)
        val length = (engine.evaluate(lines.last()) as EngineResult.Ok).value as MeasureValue.Length
        assertEquals(5 * .0254 / 72 * 50, length.meters, 1e-12)
    }
}
