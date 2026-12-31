package com.planruler.planscale

import java.io.DataInputStream
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Recognised characters: digits, '.', ':', '/' and '#' for anything else. */
data class ReadText(val text: String, val confidence: Double)

/**
 * A small convolutional reader for numbers printed on drawings. It runs in plain Kotlin on the
 * device. The weights in digits.bin were trained on generated lines only, see tools/plan-scale.
 */
internal class DigitReader private constructor(private val layers: List<Layer>) {
    private class Layer(val outs: Int, val ins: Int, val kh: Int, val kw: Int, val weights: FloatArray, val bias: FloatArray)

    /** Reads the text line whose glyphs fill the box; the box edges are pixel edges. */
    fun read(image: GrayImage, left: Double, top: Double, right: Double, bottom: Double): ReadText? {
        val margin = MARGIN * (bottom - top)
        val x0 = left - margin
        val y0 = top - margin
        val k = ROWS / (bottom - top + 2 * margin)
        val w = ((right - left + 2 * margin) * k).roundToInt() and 1.inv()
        if (w < 8 || w > MAX_WIDTH) return null
        val input = FloatArray(ROWS * w)
        // Average several samples per target pixel when the source is larger.
        val n = max(1, (1 / k).roundToInt() + if (k < 1) 1 else 0)
        for (y in 0 until ROWS) for (x in 0 until w) {
            var sum = .0
            for (j in 0 until n) for (i in 0 until n) {
                sum += image.sample(x0 + (x + (i + .5) / n) / k, y0 + (y + (j + .5) / n) / k)
            }
            input[y * w + x] = (sum / (n * n)).toFloat()
        }
        val sorted = input.copyOf().also(FloatArray::sort)
        val lo = sorted[(sorted.size - 1) * 2 / 100]
        val hi = sorted[(sorted.size - 1) * 90 / 100]
        val span = max(hi - lo, 12f)
        for (i in input.indices) input[i] = ((hi - input[i]) / span).coerceIn(-.5f, 1.2f)

        var data = conv(layers[0], input, ROWS, w, 1, 1)
        data = pool(data, 12, ROWS, w, 2)
        val half = w / 2
        data = pool(conv(layers[1], data, 12, half, 1, 1), 24, 12, half, 1)
        data = pool(conv(layers[2], data, 6, half, 1, 1), 40, 6, half, 1)
        data = conv(layers[3], data, 3, half, 0, 1)
        data = conv(layers[4], data, 1, half, 0, 2)
        data = conv(layers[5], data, 1, half, 0, 0, relu = false)
        return decode(data, half)
    }

    private fun decode(scores: FloatArray, w: Int): ReadText {
        val text = StringBuilder()
        var confidence = 1.0
        var last = 0
        var peak = .0
        for (x in 0 until w) {
            var best = 0
            for (c in 1 until CLASSES) if (scores[c * w + x] > scores[best * w + x]) best = c
            var sum = .0
            for (c in 0 until CLASSES) sum += exp((scores[c * w + x] - scores[best * w + x]).toDouble())
            if (best != last) {
                if (last != 0) confidence = min(confidence, peak)
                peak = .0
                if (best != 0) text.append(ALPHABET[best - 1])
            }
            if (best != 0) peak = max(peak, 1 / sum)
            last = best
        }
        if (last != 0) confidence = min(confidence, peak)
        return ReadText(text.toString(), if (text.isEmpty()) .0 else confidence)
    }

    private fun conv(l: Layer, input: FloatArray, h: Int, w: Int, padY: Int, padX: Int, relu: Boolean = true): FloatArray {
        val oh = h + 2 * padY - l.kh + 1
        val out = FloatArray(l.outs * oh * w)
        for (o in 0 until l.outs) for (y in 0 until oh) {
            val to = (o * oh + y) * w
            java.util.Arrays.fill(out, to, to + w, l.bias[o])
            for (c in 0 until l.ins) for (j in 0 until l.kh) {
                val sy = y + j - padY
                if (sy < 0 || sy >= h) continue
                val from = (c * h + sy) * w
                for (i in 0 until l.kw) {
                    val shift = i - padX
                    val weight = l.weights[((o * l.ins + c) * l.kh + j) * l.kw + i]
                    val start = max(0, -shift)
                    val end = min(w, w - shift)
                    val base = from + shift
                    for (x in start until end) out[to + x] += weight * input[base + x]
                }
            }
            if (relu) for (x in to until to + w) if (out[x] < 0f) out[x] = 0f
        }
        return out
    }

    private fun pool(input: FloatArray, c: Int, h: Int, w: Int, sx: Int): FloatArray {
        val ow = w / sx
        val oh = h / 2
        val out = FloatArray(c * oh * ow)
        for (o in 0 until c) for (y in 0 until oh) for (x in 0 until ow) {
            var best = Float.NEGATIVE_INFINITY
            for (j in 0..1) for (i in 0 until sx) best = max(best, input[(o * h + 2 * y + j) * w + x * sx + i])
            out[(o * oh + y) * ow + x] = best
        }
        return out
    }

    companion object {
        const val ALPHABET = "0123456789.:/#"
        private const val CLASSES = ALPHABET.length + 1
        private const val ROWS = 24
        private const val MARGIN = .17
        private const val MAX_WIDTH = 192

        val shared: DigitReader by lazy { load() }

        private fun load(): DigitReader {
            val stream = requireNotNull(DigitReader::class.java.getResourceAsStream("/com/planruler/planscale/digits.bin"))
            return DataInputStream(stream.buffered()).use { data ->
                DigitReader(
                    List(data.readInt()) {
                        val outs = data.readInt()
                        val ins = data.readInt()
                        val kh = data.readInt()
                        val kw = data.readInt()
                        val per = ins * kh * kw
                        val weights = FloatArray(outs * per)
                        val bias = FloatArray(outs)
                        for (o in 0 until outs) {
                            bias[o] = data.readFloat()
                            val step = data.readFloat()
                            for (i in 0 until per) weights[o * per + i] = data.readByte() * step
                        }
                        Layer(outs, ins, kh, kw, weights, bias)
                    },
                )
            }
        }
    }
}
