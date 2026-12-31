package com.planruler.designsystem.component

import com.planruler.model.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedMaterialNameTest {
    private val russian = PipeSizeCopy(AppLanguage.RUSSIAN)

    @Test
    fun `saved library pipes are shown in the user's language`() {
        assertEquals("Сталь · EN 10220 · Ø60,3 × 2,9 мм", russian.material("Stahl · EN 10220 · ŽP · Ø60.3 × 2.9 mm"))
        assertEquals(
            "Geberit Mapress · Нержавеющая сталь 1.4401 · Ø22 × 1,2 мм",
            russian.material("Geberit Mapress · Edelstahl 1.4401 · Ø22.0 × 1.2 mm"),
        )
        assertEquals("Steel · EN 10220 · Ø60.3 × 2.9 mm",
            PipeSizeCopy(AppLanguage.ENGLISH).material("Stahl · EN 10220 · ŽP · Ø60.3 × 2.9 mm"))
    }

    @Test
    fun `materials typed by the user stay as written`() {
        listOf("Сталь; ВГП", "PN 2.5 mm / мой запас", "Stahl · schwarz").forEach { assertEquals(it, russian.material(it)) }
    }
}
