package com.planruler.designsystem.localization

import com.planruler.model.AppLanguage
import java.util.Locale

private val decimalPoint = Regex("""(?<![\d.,])(\d+)\.(\d+)(?![\d.])""")
private val latinUnit = Regex("""(?<![\p{L}\p{N}_/])(kg/m|mm|cm|kg|m)(?![\p{L}\d_/])""")
private val russianUnits = mapOf("kg/m" to "кг/м", "mm" to "мм", "cm" to "см", "kg" to "кг", "m" to "м")

/**
 * A ready-made dimension such as `Ø 60.3 × 2.9 mm` the way [language] writes it.
 * Only for text that is shown: values that are parsed again and article numbers stay as they are.
 */
fun localizedMeasure(language: AppLanguage, text: String): String = when (language) {
    AppLanguage.RUSSIAN -> russianMeasureUnits(decimalPoint.replace(text, "$1,$2"))
    AppLanguage.POLISH -> decimalPoint.replace(text, "$1,$2")
    else -> text
}

/** [localizedMeasure] for on-screen text; the app keeps the default locale equal to its language. */
fun measured(text: String): String = when (Locale.getDefault().language) {
    "ru" -> localizedMeasure(AppLanguage.RUSSIAN, text)
    "pl" -> localizedMeasure(AppLanguage.POLISH, text)
    else -> text
}

internal fun russianMeasureUnits(text: String): String =
    latinUnit.replace(text) { russianUnits.getValue(it.value) }
