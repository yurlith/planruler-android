package com.planruler.designsystem.localization

import com.planruler.model.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class MeasureTextTest {
    private fun ru(text: String) = localizedMeasure(AppLanguage.RUSSIAN, text)

    @Test
    fun `russian writes Cyrillic units and a decimal comma`() {
        assertEquals("DN 50 · Ø 60,3 × 2,9 мм", ru("DN 50 · Ø 60.3 × 2.9 mm"))
        assertEquals("1,50 м · 12,00 м²", ru("1.50 m · 12.00 m²"))
        assertEquals("4,11 кг/м", ru("4.11 kg/m"))
        assertEquals("мм", ru("mm"))
    }

    @Test
    fun `article numbers dates and words are left alone`() {
        assertEquals("619.010.00.1 · 31.12.2026", ru("619.010.00.1 · 31.12.2026"))
        assertEquals("Therm m/px Dimm", ru("Therm m/px Dimm"))
    }

    @Test
    fun `polish changes only the decimal sign and other languages nothing`() {
        assertEquals("2,9 mm", localizedMeasure(AppLanguage.POLISH, "2.9 mm"))
        listOf(AppLanguage.ENGLISH, AppLanguage.GERMAN, AppLanguage.FRENCH, AppLanguage.ITALIAN)
            .forEach { assertEquals("2.9 mm", localizedMeasure(it, "2.9 mm")) }
    }

    @Test
    fun `russian interface strings use Cyrillic millimetres`() {
        assertEquals("Общая длина, мм", localizedUi(AppLanguage.RUSSIAN, "Общая длина, mm", "Overall length, mm"))
    }
}
