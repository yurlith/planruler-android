package com.planruler.planscale

import com.planruler.model.DocPoint
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.hypot

/** Runs the reader over a folder made by tools/plan-scale/synth_photos.py and compares it with the known geometry. */
object PhotoBench {
    @JvmStatic fun main(args: Array<String>) {
        val files = File(args[0]).listFiles { f -> f.extension == "jpg" }!!.sortedBy { it.nameWithoutExtension.drop(1).toInt() }
        for (file in files) {
            val json = File(file.path.replace(".jpg", ".json")).readText()
            fun field(name: String) = Regex("\"$name\": \"?([^,\"}]+)").find(json)!!.groupValues[1]
            val m = Regex("\"H\": \\[\\[(.*?)]]").find(json)!!.groupValues[1].replace("], [", ", ").split(", ").map { it.toDouble() }
            val photo = ImageIO.read(file).let { i -> GrayImage.fromArgb(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width)) }
            val t0 = System.nanoTime()
            val whole = field("mode") == "sheet"
            fun see(x: Double, y: Double): DocPoint {
                val z = m[6] * x + m[7] * y + m[8]
                return DocPoint((m[0] * x + m[1] * y + m[2]) / z / photo.width, (m[3] * x + m[4] * y + m[5]) / z / photo.height)
            }
            val w = field("W").toDouble(); val h = field("Hh").toDouble()
            val corners = if (whole) listOf(see(.0, .0), see(w, .0), see(w, h), see(.0, h)) else FrameFinder.find(photo)
            if (corners == null) { println("${file.name} NOFRAME ${field("mode")}"); continue }
            if (!whole) {
                val inv = PlaneMap.of(listOf(see(.0, .0), see(w, .0), see(w, h), see(.0, h)))!!
                val q = corners.map { val r = inv.toPlane(it); DocPoint(r.x * w, r.y * h) }
                fun off(i: Int, j: Int): Double { val a = abs(q[i].x - q[j].x); val b = abs(q[i].y - q[j].y); return minOf(a, b) / maxOf(a, b) * 100 }
                println("   frame ${field("mode")} tilt ${field("tilt").take(4)} off-axis % " + (0..3).joinToString { "%.2f".format(off(it, (it + 1) % 4)) } + " size " + "%.0f x %.0f of %.0f x %.0f".format(q[1].distanceTo(q[0]), q[2].distanceTo(q[1]), w, h))
                if (args.size > 2) continue
            } else if (args.size > 2) continue
            val (reading, turn) = PlanPhotoReader.read(photo, corners, !whole)!!
            val map = PlaneMap.of(corners)!!
            // Odd photos carry camera data: the aspect is then known to about one per cent.
            val aspect = if (!whole && file.nameWithoutExtension.last().digitToInt() % 2 == 1) {
                val inv = PlaneMap.of(listOf(see(.0, .0), see(w, .0), see(w, h), see(.0, h)))!!
                val q = corners.map { val r = inv.toPlane(it); DocPoint(r.x * w, r.y * h) }
                q[0].distanceTo(q[1]) / q[1].distanceTo(q[2]) * 1.01
            } else null
            val scale = PlanScaleSolver.best(corners, whole, aspect, reading, photo.width, photo.height)
            val ms = (System.nanoTime() - t0) / 1_000_000
            var error = Double.NaN
            if (scale != null) {
                val real = field("real").toDouble()
                val inv = PlaneMap.of(listOf(see(.0, .0), see(w, .0), see(w, h), see(.0, h)))!!
                error = .0
                for ((a, b) in listOf((.1 to .1) to (.9 to .1), (.1 to .1) to (.1 to .9), (.1 to .1) to (.9 to .9), (.9 to .1) to (.1 to .9), (.4 to .4) to (.6 to .6))) {
                    val pa = inv.toPlane(map.toPhoto(a.first, a.second)); val pb = inv.toPlane(map.toPhoto(b.first, b.second))
                    val truth = hypot((pa.x - pb.x) * w, (pa.y - pb.y) * h) * real
                    val got = hypot((a.first - b.first) * scale.widthMm, (a.second - b.second) * scale.heightMm)
                    if (abs(got / truth - 1) > abs(error)) error = got / truth - 1
                }
            }
            println(
                "%-8s %-11s %-3s %-5s %-3s txt %4.1fpx dims %2s read %2d used %2s %-6s err %7.2f%% spread %5.2f%% ratio %s/%s u=%s %s turn %d %dms".format(
                    file.name, field("mode"), field("unit"), field("mark"), field("font"), field("textpx").toDouble(), field("dims"),
                    reading.dimensions.size, scale?.used?.size ?: "-", scale?.trust ?: "none", error * 100, (scale?.spread ?: .0) * 100,
                    scale?.ratio, field("ratio"), scale?.unit, if (scale?.unitUncertain == true) "UNIT?" else "", turn, ms,
                ),
            )
            if (args.size > 1) println("   " + reading.dimensions.joinToString { it.text } + " | " + reading.ratios)
        }
    }
}
