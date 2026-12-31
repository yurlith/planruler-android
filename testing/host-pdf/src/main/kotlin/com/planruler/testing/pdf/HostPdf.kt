package com.planruler.testing.pdf

import org.apache.pdfbox.Loader
import org.apache.pdfbox.rendering.PDFRenderer
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage

/**
 * PDF drawing on the build machine for screenshot tests. A separate JVM module because
 * Android modules compile without java.awt.
 */
class HostPdf(bytes: ByteArray) : AutoCloseable {
    private val document = Loader.loadPDF(bytes)

    val pageCount: Int get() = document.numberOfPages

    /** Whole points, as Android's PdfRenderer reports them. */
    fun width(page: Int): Int = document.getPage(page).cropBox.width.toInt()

    fun height(page: Int): Int = document.getPage(page).cropBox.height.toInt()

    /** [matrix] holds the nine row-major values of an Android Matrix: page points to pixels. */
    fun render(page: Int, pixelWidth: Int, pixelHeight: Int, matrix: FloatArray): IntArray {
        val image = BufferedImage(pixelWidth, pixelHeight, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        graphics.background = Color.WHITE
        graphics.clearRect(0, 0, pixelWidth, pixelHeight)
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        graphics.transform(AffineTransform(matrix[0], matrix[3], matrix[1], matrix[4], matrix[2], matrix[5]))
        PDFRenderer(document).renderPageToGraphics(page, graphics)
        graphics.dispose()
        return image.getRGB(0, 0, pixelWidth, pixelHeight, null, 0, pixelWidth)
    }

    override fun close() = document.close()
}
