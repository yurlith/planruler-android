package com.planruler.planscale

import kotlin.math.max
import kotlin.math.min

/** A horizontal group of glyph-sized blobs. */
internal class TextLine(val blobs: List<Blob>) {
    val left = blobs.minOf { it.left }
    val top = blobs.minOf { it.top }
    val right = blobs.maxOf { it.right }
    val bottom = blobs.maxOf { it.bottom }
    val width get() = right - left + 1
    val height get() = bottom - top + 1
    fun overlaps(o: TextLine) = min(right, o.right) - max(left, o.left) > .3 * min(width, o.width) &&
        min(bottom, o.bottom) - max(top, o.top) > .3 * min(height, o.height)
    val centreX get() = (left + right + 1) / 2.0
}

internal object TextLines {
    private const val MIN_HEIGHT = 7

    fun find(blobs: List<Blob>, maxHeight: Int): List<TextLine> {
        val tall = blobs.filter { it.height in MIN_HEIGHT..maxHeight && it.width <= 8 * it.height && it.width * 16 >= it.height }
        val small = blobs.filter { it.height < MIN_HEIGHT * 3 && it.width < MIN_HEIGHT * 3 }
        val cell = max(16, maxHeight)
        val grid = HashMap<Long, MutableList<Int>>()
        fun key(x: Int, y: Int) = (x.toLong() shl 32) or (y.toLong() and 0xffffffffL)
        tall.forEachIndexed { i, b -> grid.getOrPut(key(b.left / cell, (b.top + b.bottom) / 2 / cell)) { mutableListOf() } += i }
        val parent = IntArray(tall.size) { it }
        fun find(i: Int): Int { var a = i; while (parent[a] != a) { parent[a] = parent[parent[a]]; a = parent[a] }; return a }
        for ((i, a) in tall.withIndex()) {
            val cy = (a.top + a.bottom) / 2 / cell
            for (gx in a.left / cell..(a.right + a.height) / cell + 1) for (gy in cy - 1..cy + 1) {
                for (j in grid[key(gx, gy)] ?: continue) {
                    val b = tall[j]
                    if (j == i || b.left < a.left) continue
                    val low = min(a.height, b.height)
                    val high = max(a.height, b.height)
                    if (low < high * .5) continue
                    val overlap = min(a.bottom, b.bottom) - max(a.top, b.top) + 1
                    if (overlap < low * .6) continue
                    if (b.left - a.right - 1 > .85 * high) continue
                    parent[find(i)] = find(j)
                }
            }
        }
        val groups = tall.indices.groupBy(::find).values
        // Points and colons are too small to seed a line, so they join the line that surrounds them.
        val dots = HashMap<Int, MutableList<Blob>>()
        small.forEach { dots.getOrPut(it.left / cell) { mutableListOf() } += it }
        val lines = mutableListOf<TextLine>()
        for (group in groups) {
            val line = TextLine(group.map { tall[it] })
            if (line.width < .6 * line.height) continue
            val h = line.height
            val members = line.blobs.toHashSet()
            val near = (line.left / cell - 1..line.right / cell + 1).flatMap { dots[it].orEmpty() }.filter {
                it !in members && it.height <= .45 * h && it.width <= .45 * h &&
                    it.left > line.left && it.right < line.right && it.top >= line.top && it.bottom <= line.bottom + .2 * h
            }
            val whole = TextLine(line.blobs + near)
            if (whole.width <= 7.2 * whole.height) lines += whole
            // Long captions such as "Grundriss EG  M 1:50" are read word by word.
            else lines += words(whole)
        }
        return lines
    }

    private fun words(line: TextLine): List<TextLine> {
        val sorted = line.blobs.sortedBy { it.left }
        val out = mutableListOf<MutableList<Blob>>()
        var edge = Int.MIN_VALUE / 2
        for (b in sorted) {
            if (b.left - edge > .32 * line.height) out += mutableListOf<Blob>()
            out.last() += b
            edge = max(edge, b.right)
        }
        return out.filter { word -> word.any { it.height >= MIN_HEIGHT } }.map(::TextLine)
            .filter { it.width in (.6 * it.height).toInt()..(7.2 * it.height).toInt() }
    }
}
