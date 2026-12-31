package com.planruler.planscale

import com.planruler.model.DocPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.imageio.ImageIO
import kotlin.math.hypot
import kotlin.random.Random

class PlanScaleTest {
    /** Generated photo with its projection from paper millimetres to photo pixels. */
    private class Photo(name: String, val paperW: Double, val paperH: Double, val real: Double, private vararg val m: Double) {
        val gray = ImageIO.read(requireNotNull(PlanScaleTest::class.java.getResourceAsStream("/photos/$name.jpg"))).let {
            GrayImage.fromArgb(it.width, it.height, it.getRGB(0, 0, it.width, it.height, null, 0, it.width))
        }
        fun see(x: Double, y: Double): DocPoint {
            val z = m[6] * x + m[7] * y + m[8]
            return DocPoint((m[0] * x + m[1] * y + m[2]) / z / gray.width, (m[3] * x + m[4] * y + m[5]) / z / gray.height)
        }
        val sheet = listOf(see(.0, .0), see(paperW, .0), see(paperW, paperH), see(.0, paperH))
    }

    private val metres = Photo(
        "sheet-metres", 297.0, 210.0, 70.72135785, 2008.2353711416201, 147.43346938555743, 73047.09608041935,
        95.93365537605322, 2082.7806995770356, 57124.80095639242, .04785328010907019, .18030049500652476, 296.2543717451458,
    )
    private val closeUp = Photo(
        "close-up-metres", 420.0, 297.0, 40.0, 1603.5238315312088, 313.12848173259044, -83666.75567115175,
        2.2346982391674923, 1678.4476797632624, -28457.741891120168, .08416049622025867, .2923670885584374, 151.22759719616639,
    )
    private val centimetres = Photo(
        "sheet-centimetres", 420.0, 297.0, 50.0, 3047.9004360765957, 143.58854199504813, 115374.88937744845, 97.79620177988998,
        3428.9707945352898, 52828.29421758118, -0.08391318369243818, 0.16071604330788405, 382.1338758640903,
    )

    @Test fun wholeSheetInMetresAgreesWithTheKnownGeometry() {
        val (reading, turn) = PlanPhotoReader.read(metres.gray, metres.sheet)!!
        assertEquals(0, turn)
        assertTrue(50 in reading.ratios)
        val scale = PlanScaleSolver.best(metres.sheet, true, null, reading, metres.gray.width, metres.gray.height)!!
        assertEquals(ScaleTrust.AGREED, scale.trust)
        assertFalse(scale.unitUncertain)
        assertEquals(50, scale.ratio)
        assertEquals(1.0, scale.widthMm / (metres.paperW * metres.real), .01)
        assertEquals(1.0, scale.heightMm / (metres.paperH * metres.real), .01)
    }

    @Test fun closeUpWithoutSheetEdgesIsStraightenedByItsWalls() {
        val frame = FrameFinder.find(closeUp.gray)!!
        val (reading) = PlanPhotoReader.read(closeUp.gray, frame, around = true)!!
        val scale = PlanScaleSolver.best(frame, false, null, reading, closeUp.gray.width, closeUp.gray.height)!!
        val paper = PlaneMap.of(closeUp.sheet)!!
        val corners = frame.map { p -> paper.toPlane(p).let { DocPoint(it.x * closeUp.paperW, it.y * closeUp.paperH) } }
        assertEquals(1.0, scale.widthMm / (hypot(corners[1].x - corners[0].x, corners[1].y - corners[0].y) * closeUp.real), .01)
        assertEquals(1.0, scale.heightMm / (hypot(corners[2].x - corners[1].x, corners[2].y - corners[1].y) * closeUp.real), .01)
    }

    @Test fun wholeNumbersNeedTheirUnit() {
        val (reading) = PlanPhotoReader.read(centimetres.gray, centimetres.sheet)!!
        fun solve(unit: DrawingUnit?) =
            PlanScaleSolver.best(centimetres.sheet, true, null, reading, centimetres.gray.width, centimetres.gray.height, integers = unit)!!
        assertTrue(solve(null).unitUncertain)
        assertEquals(ScaleTrust.CHECK, solve(null).trust)
        val chosen = solve(DrawingUnit.CENTIMETRE)
        assertFalse(chosen.unitUncertain)
        assertEquals(1.0, chosen.widthMm / (centimetres.paperW * centimetres.real), .01)
        assertEquals(10.0, chosen.widthMm / solve(DrawingUnit.MILLIMETRE).widthMm, .05)
    }

    private val full = listOf(DocPoint(.0, .0), DocPoint(1.0, .0), DocPoint(1.0, 1.0), DocPoint(.0, 1.0))
    private fun across(text: String, x: Double, length: Double, y: Double = .1) =
        PlanDimension(text, 1.0, listOf(PhotoSegment(DocPoint(x, y), DocPoint(x + length, y))))
    private fun down(text: String, y: Double, length: Double) =
        PlanDimension(text, 1.0, listOf(PhotoSegment(DocPoint(.1, y), DocPoint(.1, y + length))))

    // A 20 x 10 m area on a 2000 x 1000 photo.
    private val good = listOf(across("4.00", .1, .2), across("6.50", .3, .325), across("10.50", .1, .525, .05), down("2.50", .2, .25), down("5.00", .45, .5))
    private fun solve(list: List<PlanDimension>, ratios: List<Int> = emptyList(), excluded: Set<Int> = emptySet()) =
        PlanScaleSolver.best(full, false, null, PlanReading(list, ratios), 2000, 1000, excluded)

    @Test fun misreadNumberIsLeftOutAndCanBeSwitchedOff() {
        val list = good + across("8.10", .2, .21, .3)
        val scale = solve(list)!!
        assertEquals(20_000.0, scale.widthMm, 1.0)
        assertEquals(10_000.0, scale.heightMm, 1.0)
        assertEquals(5, scale.used.size)
        assertEquals(ScaleTrust.AGREED, scale.trust)
        assertEquals(4, solve(list, excluded = setOf(0))!!.used.size)
    }

    @Test fun tooFewDimensionsGiveNoScale() {
        assertNull(solve(good.take(2)))
        assertNull(solve(emptyList()))
        // One size repeated is one piece of evidence.
        assertNull(solve(List(6) { across("4.00", .1, .2, .1 + it * .1) }))
    }

    @Test fun oneDirectionAloneIsNeverSure() {
        val scale = solve(List(5) { across("${it + 2}.00", .1, (it + 2) / 20.0, .1 + it * .1) })
        assertNotNull(scale)
        assertEquals(ScaleTrust.CHECK, scale!!.trust)
    }

    @Test fun unrelatedNumbersAreNeverReportedAsSure() {
        val random = Random(7)
        repeat(400) {
            val list = List(12) { i ->
                val text = "%d.%02d".format(random.nextInt(1, 15), random.nextInt(100))
                val at = random.nextDouble(.05, .4)
                val length = random.nextDouble(.05, .5)
                if (i % 2 == 0) across(text, at, length) else down(text, at, length)
            }
            assertTrue(solve(list)?.trust != ScaleTrust.AGREED)
        }
    }
}
