package com.planruler.feature.workspace

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.planruler.document.api.RenderedPage
import java.io.File

/** The gateway has already applied EXIF orientation. No user annotations are burned into the copy. */
internal fun PhotoPlane.writePng(source: RenderedPage, raster: PlaneRaster, file: File) {
    val from = FloatArray(8)
    corners.forEachIndexed { i, point ->
        from[2 * i] = (point.x * source.pixelWidth).toFloat()
        from[2 * i + 1] = (point.y * source.pixelHeight).toFloat()
    }
    val w = raster.exactWidth.toFloat()
    val h = raster.exactHeight.toFloat()
    val matrix = Matrix()
    check(matrix.setPolyToPoly(from, 0, floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, 4))
    val target = Bitmap.createBitmap(raster.width, raster.height, Bitmap.Config.ARGB_8888)
    try {
        val input = Bitmap.createBitmap(source.argb, source.pixelWidth, source.pixelHeight, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(target)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(input, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        } finally {
            input.recycle()
        }
        file.parentFile?.mkdirs()
        file.outputStream().buffered().use { check(target.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    } finally {
        target.recycle()
    }
}
