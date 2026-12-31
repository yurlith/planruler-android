package com.planruler.app

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.planruler.testing.pdf.HostPdf
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.io.FileInputStream

/**
 * Robolectric has no PDFium, so its PdfRenderer reports an empty document. This one draws
 * the page with PDFBox on the host and keeps Android's contract: page size in whole points,
 * matrix from points to bitmap pixels.
 */
@Implements(PdfRenderer::class)
class HostPdfRenderer {
    @RealObject lateinit var real: PdfRenderer
    lateinit var document: HostPdf

    @Implementation
    fun __constructor__(input: ParcelFileDescriptor) {
        document = HostPdf(FileInputStream(input.fileDescriptor).readBytes())
    }

    @Implementation
    fun getPageCount(): Int = document.pageCount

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
    private lateinit var document: HostPdf
    private var pageIndex = 0

    @Implementation
    fun __constructor__(owner: PdfRenderer, index: Int) {
        document = Shadow.extract<HostPdfRenderer>(owner).document
        pageIndex = index
    }

    @Implementation
    fun getIndex(): Int = pageIndex

    @Implementation
    fun getWidth(): Int = document.width(pageIndex)

    @Implementation
    fun getHeight(): Int = document.height(pageIndex)

    @Implementation
    fun render(destination: Bitmap, clip: Rect?, transform: Matrix?, mode: Int) {
        val matrix = FloatArray(9).also { requireNotNull(transform).getValues(it) }
        val pixels = document.render(pageIndex, destination.width, destination.height, matrix)
        destination.setPixels(pixels, 0, destination.width, 0, 0, destination.width, destination.height)
    }

    @Implementation
    fun close() = Unit
}
