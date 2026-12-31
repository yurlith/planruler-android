package com.planruler.feature.workspace

import com.planruler.model.AppLanguage
import com.planruler.model.DocPoint
import com.planruler.model.Measurement
import com.planruler.model.MeasurementId
import com.planruler.model.PlanProject
import com.planruler.model.ProjectId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

class StarterTemplateCopyTest {
    private val project = PlanProject(
        id = ProjectId("p"), name = "P", createdAtEpochMs = 1, modifiedAtEpochMs = 1,
        documentUri = "blank", mimeType = "application/pdf", pages = emptyList(),
    )

    @Test
    fun `every starter template follows the interface language and can switch back`() {
        val cyrillic = Regex("[а-яА-Я]")
        AppLanguage.entries.forEach { language ->
            val localized = project.withLocalizedStarterTemplates(language)
            localized.takeoffTemplates.forEach {
                assertEquals(language == AppLanguage.RUSSIAN, cyrillic.containsMatchIn(it.name + it.takeoff.material))
            }
            assertEquals(project, localized.withLocalizedStarterTemplates(AppLanguage.RUSSIAN))
        }
        assertSame(project, project.withLocalizedStarterTemplates(AppLanguage.RUSSIAN))
    }

    @Test
    fun `renamed and used templates stay as the user left them`() {
        val renamed = project.takeoffTemplates.first().copy(name = "Моя труба")
        val used = project.takeoffTemplates[1]
        val own = project.copy(
            takeoffTemplates = listOf(renamed, used) + project.takeoffTemplates.drop(2),
            measurements = listOf(
                Measurement(
                    MeasurementId("m"), used.measurementType, listOf(DocPoint(0.0, 0.0), DocPoint(1.0, 1.0)),
                    templateId = used.id, createdAtEpochMs = 1,
                ),
            ),
        )
        val localized = own.withLocalizedStarterTemplates(AppLanguage.GERMAN).takeoffTemplates
        assertEquals("Моя труба", localized[0].name)
        assertEquals(used, localized[1])
        assertFalse(localized[2] == project.takeoffTemplates[2])
    }
}
