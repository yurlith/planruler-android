package com.planruler.app

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.PDFRenderer
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.FileInputStream

/**
 * Robolectric has no PDFium, so its PdfRenderer reports an empty document. This one draws
 * the page with PDFBox on the host and keeps Android's contract: page size in whole points,
 * matrix from points to bitmap pixels.
 */
@Implements(PdfRenderer::class)
class HostPdfRenderer {
    @RealObject lateinit var real: PdfRenderer
    lateinit var document: PDDocument

    @Implementation
    fun __constructor__(input: ParcelFileDescriptor) {
        document = Loader.loadPDF(FileInputStream(input.fileDescriptor).readBytes())
    }

    @Implementation
    fun getPageCount(): Int = document.numberOfPages

    @Implementation
    fun openPage(index: Int): PdfRenderer.Page = ReflectionHelpers.callConstructor(
        PdfRenderer.Page::class.java,
        ClassParameter.from(PdfRenderer::class.java, real),
        ClassParameter.from(Int::class.javaPrimitiveType, index),
    )

    @Implementation
    fun close() = document.close()
}

@Implements(PdfRenderer.Page::class)
class HostPdfPage {
    private lateinit var document: PDDocument
    private var pageIndex = 0

    @Implementation
    fun __constructor__(owner: PdfRenderer, index: Int) {
        document = Shadow.extract<HostPdfRenderer>(owner).document
        pageIndex = index
    }

    @Implementation
    fun getIndex(): Int = pageIndex

    @Implementation
    fun getWidth(): Int = document.getPage(pageIndex).cropBox.width.toInt()

    @Implementation
    fun getHeight(): Int = document.getPage(pageIndex).cropBox.height.toInt()

    @Implementation
    fun render(destination: Bitmap, clip: Rect?, transform: Matrix?, mode: Int) {
        val image = BufferedImage(destination.width, destination.height, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        graphics.color = Color.WHITE
        graphics.fillRect(0, 0, image.width, image.height)
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val m = FloatArray(9).also { requireNotNull(transform).getValues(it) }
        graphics.transform(AffineTransform(m[0], m[3], m[1], m[4], m[2], m[5]))
        PDFRenderer(document).renderPageToGraphics(pageIndex, graphics)
        graphics.dispose()
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        destination.setPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
    }

    @Implementation
    fun close() = Unit
}
