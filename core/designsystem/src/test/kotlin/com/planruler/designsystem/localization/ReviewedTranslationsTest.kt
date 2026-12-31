package com.planruler.designsystem.localization

import com.planruler.model.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewedTranslationsTest {
    private val catalogues = mapOf(
        AppLanguage.GERMAN to germanUi + addedGermanUi,
        AppLanguage.POLISH to polishUi + addedPolishUi,
        AppLanguage.FRENCH to frenchUi + addedFrenchUi,
        AppLanguage.ITALIAN to italianUi + addedItalianUi,
    )

    @Test
    fun `trade words are not taken from another meaning`() {
        assertWords("Tees", "T-Stücke", "Trójniki", "Tés", "Raccordi a T")
        assertWords("Installation", "Montage", "Montaż", "Montage", "Montaggio")
        assertWords("Calculate vessel", "Gefäss berechnen", "Oblicz naczynie", "Calculer le vase", "Calcola il vaso")
        assertWords("Take-out A, mm", "Baumass A, mm", "Wymiar montażowy A, mm", "Encombrement A, mm", "Ingombro A, mm")
        assertWords("Scale confirmed", "Massstab bestätigt", "Skala potwierdzona", "Échelle confirmée", "Scala confermata")
        assertWords("Takeoff templates", "Aufmassvorlagen", "Szablony przedmiaru", "Modèles de métré", "Modelli di computo")
    }

    @Test
    fun `known machine translation mistakes do not come back`() {
        val mistakes = mapOf(
            AppLanguage.GERMAN to listOf("T-Shirt", "Ellbogen", "Spule", "Vorschuss", "Umfrage", "Zitiert"),
            AppLanguage.POLISH to listOf("łok", "szpul", "Zaliczka", "Ołów", "Głośność", "Koperta"),
            AppLanguage.FRENCH to listOf("T-shirt", "navire", "balance", "décollage", "bobine", "plaquette"),
            AppLanguage.ITALIAN to listOf("Magliette", "nave", "bilancia ", "decoll", "bobina", "gomito", "asporto"),
        )
        mistakes.forEach { (language, words) ->
            catalogues.getValue(language).forEach { (english, translated) ->
                words.forEach { word -> assertFalse("$language: $english = $translated", word in translated) }
                assertFalse("$language: $english has a line break", '\n' in translated || '\r' in translated)
            }
        }
    }

    @Test
    fun `added copy is complete and keeps its placeholders`() {
        val keys = addedFrenchUi.keys
        assertEquals(keys, addedItalianUi.keys)
        assertEquals(addedGermanUi.keys, addedPolishUi.keys)
        assertTrue(keys.containsAll(addedGermanUi.keys))
        val placeholder = Regex("%(?:\\d+\\$)?s")
        listOf(addedGermanUi, addedPolishUi, addedFrenchUi, addedItalianUi).forEach { map ->
            map.forEach { (english, translated) ->
                assertTrue(english, translated.isNotBlank())
                assertEquals(
                    english,
                    placeholder.findAll(english).map { it.value }.toList().sorted(),
                    placeholder.findAll(translated).map { it.value }.toList().sorted(),
                )
            }
        }
        val older = germanUi.keys + polishUi.keys
        assertEquals(emptySet<String>(), addedGermanUi.keys.intersect(older))
        assertEquals(emptySet<String>(), keys.intersect(frenchUi.keys + italianUi.keys))
    }

    @Test
    fun `german copy uses swiss spelling`() {
        catalogues.getValue(AppLanguage.GERMAN).keys.forEach { english ->
            assertFalse(english, 'ß' in localizedUi(AppLanguage.GERMAN, "", english))
        }
        typedUiCatalog().values.forEach { assertFalse(it.german, 'ß' in it.german) }
    }

    @Test
    fun `calculation errors are explained in the interface language`() {
        val tooSmall = "Offset is too small for the selected elbows"
        assertEquals("Отступ слишком мал для выбранных отводов", technicalMessage(AppLanguage.RUSSIAN, tooSmall))
        assertEquals("Odsadzka jest za mała dla wybranych kolan", technicalMessage(AppLanguage.POLISH, tooSmall))
        assertEquals(tooSmall, technicalMessage(AppLanguage.ENGLISH, tooSmall))
        assertEquals("Winkel: 0.1–89.9", technicalMessage(AppLanguage.GERMAN, "Angle must be between 0.1 and 89.9"))
        assertEquals("Угол отвода: 15–90", technicalMessage(AppLanguage.RUSSIAN, "Elbow angle must be between 15.0 and 90.0"))
        assertEquals("Lunghezza totale: > 0", technicalMessage(AppLanguage.ITALIAN, "Overall length must be greater than zero"))
        assertEquals(
            "Le tube DN 17 n’est pas au catalogue",
            technicalMessage(AppLanguage.FRENCH, "Pipe DN 17 is not available in the installation series"),
        )
        assertNull(technicalMessage(AppLanguage.RUSSIAN, "Something new"))
        assertNull(technicalMessage(AppLanguage.RUSSIAN, null))
    }

    private fun assertWords(english: String, german: String, polish: String, french: String, italian: String) {
        assertEquals(german, localizedUi(AppLanguage.GERMAN, "", english))
        assertEquals(polish, localizedUi(AppLanguage.POLISH, "", english))
        assertEquals(french, localizedUi(AppLanguage.FRENCH, "", english))
        assertEquals(italian, localizedUi(AppLanguage.ITALIAN, "", english))
    }
}
