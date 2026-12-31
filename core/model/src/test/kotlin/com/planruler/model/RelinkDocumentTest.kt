package com.planruler.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RelinkDocumentTest {
    private fun page(index: Int, width: Double = 612.0) =
        PageMetadata(index, width, 792.0, PageMetadata.CoordinateUnit.PDF_POINT)

    private val measurement = Measurement(
        MeasurementId("m"), MeasurementType.DISTANCE, listOf(DocPoint(1.0, 2.0), DocPoint(3.0, 4.0)), createdAtEpochMs = 1,
    )
    private val project = PlanProject(
        id = ProjectId("p"), name = "P", createdAtEpochMs = 1, modifiedAtEpochMs = 1,
        documentUri = "content://old", mimeType = "application/pdf", pages = listOf(page(0), page(1)),
        measurements = listOf(measurement),
    )

    private fun revision(uri: String, width: Double) = PageRevision(
        id = "r", logicalPageIndex = 0, revisionNumber = 1, createdAtEpochMs = 1,
        previousSource = RevisionPageSource("content://old", "application/pdf", 0, page(0)),
        currentSource = RevisionPageSource(uri, "application/pdf", 0, page(0, width)),
        alignment = requireNotNull(
            RevisionAlignment.calculate(
                listOf(
                    RevisionControlPoint(DocPoint(0.0, 0.0), DocPoint(0.0, 0.0)),
                    RevisionControlPoint(DocPoint(9.0, 0.0), DocPoint(9.0, 0.0)),
                ),
            ),
        ),
        archivedMeasurements = emptyList(), carriedMeasurementIds = emptyList(),
    )

    @Test
    fun `the same file from another place keeps everything else`() {
        val relinked = project.relinkDocument("content://old", "content://new", "application/pdf", listOf(page(0), page(1)))
        assertEquals(project.copy(documentUri = "content://new"), relinked)
    }

    @Test
    fun `a file with another page size or fewer pages is refused`() {
        assertNull(project.relinkDocument("content://old", "content://new", "application/pdf", listOf(page(0, 842.0), page(1))))
        assertNull(project.relinkDocument("content://old", "content://new", "application/pdf", listOf(page(0))))
    }

    @Test
    fun `a revised page keeps its own file when the original is relinked`() {
        val revised = project.copy(
            pages = listOf(page(0, 500.0), page(1)), pageRevisions = listOf(revision("content://revised", 500.0)),
        )
        val relinked = requireNotNull(
            revised.relinkDocument("content://old", "content://new", "application/pdf", listOf(page(0), page(1))),
        )
        assertEquals("content://new", relinked.documentUri)
        assertEquals("content://new", relinked.pageRevisions.single().previousSource.documentUri)
        assertEquals("content://revised", relinked.pageRevisions.single().currentSource.documentUri)
    }

    @Test
    fun `a lost revision file is relinked without touching the original`() {
        val revised = project.copy(
            pages = listOf(page(0, 500.0), page(1)), pageRevisions = listOf(revision("content://revised", 500.0)),
        )
        val relinked = requireNotNull(
            revised.relinkDocument("content://revised", "content://new", "application/pdf", listOf(page(0, 500.0))),
        )
        assertEquals("content://old", relinked.documentUri)
        assertEquals("content://new", relinked.currentPageSource(0)?.documentUri)
    }
}
