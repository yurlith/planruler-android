package com.planruler.feature.workspace

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.planruler.model.AppLanguage
import com.planruler.model.DocPoint
import com.planruler.planscale.DrawingUnit
import com.planruler.planscale.PlanReading
import com.planruler.planscale.PlanScale
import com.planruler.planscale.ScaleTrust
import java.util.Locale
import kotlin.math.abs

/** What was read from a photo. Dimension positions are fractions of the photo, so the frame may still move. */
internal class PhotoReading(val corners: List<DocPoint>, val plan: PlanReading, val width: Int, val height: Int)

internal class PhotoScaleWords(private val language: AppLanguage) {
    private fun tr(ru: String, de: String, pl: String, en: String, fr: String, it: String) = when (language) {
        AppLanguage.RUSSIAN -> ru
        AppLanguage.GERMAN -> de
        AppLanguage.POLISH -> pl
        AppLanguage.ENGLISH -> en
        AppLanguage.FRENCH -> fr
        AppLanguage.ITALIAN -> it
    }

    private fun number(value: Double, digits: Int) = "%.${digits}f".format(language.locale(), value)

    val reading = tr("Ищу размеры на плане…", "Masse werden gesucht…", "Szukam wymiarów na planie…", "Looking for dimensions…", "Recherche des cotes…", "Cerco le quote…")
    val found = tr("Масштаб найден", "Massstab gefunden", "Skala znaleziona", "Scale found", "Échelle trouvée", "Scala trovata")
    val check = tr("Масштаб примерный, проверьте", "Massstab unsicher, bitte prüfen", "Skala niepewna, sprawdź", "Scale is uncertain, check it", "Échelle incertaine, à vérifier", "Scala incerta, da verificare")
    val none = tr(
        "Масштаб по размерам не определился. Снимите план ближе и без бликов или введите размеры рамки.",
        "Kein Massstab aus den Massen. Näher und ohne Reflexe fotografieren oder Rahmenmasse eingeben.",
        "Nie udało się ustalić skali z wymiarów. Zrób zdjęcie z bliska, bez odblasków, albo podaj wymiary ramki.",
        "No scale from the dimensions. Take the photo closer and without glare, or enter the frame size.",
        "Échelle introuvable d’après les cotes. Photographiez de plus près, sans reflets, ou saisissez le cadre.",
        "Scala non ricavata dalle quote. Fotografa più da vicino e senza riflessi oppure inserisci il riquadro.",
    )
    val again = tr("Искать в рамке ещё раз", "Im Rahmen erneut suchen", "Szukaj ponownie w ramce", "Search the frame again", "Relancer dans le cadre", "Cerca di nuovo nel riquadro")
    val manual = tr("Ввести вручную", "Manuell eingeben", "Wpisz ręcznie", "Enter manually", "Saisie manuelle", "Inserisci a mano")
    val automatic = tr("По размерам с плана", "Aus Planmassen", "Z wymiarów planu", "From plan dimensions", "D’après les cotes", "Dalle quote")
    val units = tr(
        "В чём указаны целые числа на плане?", "Einheit der ganzen Zahlen im Plan?", "W czym podano liczby całkowite na planie?",
        "Unit of the whole numbers on the plan?", "Unité des nombres entiers du plan ?", "Unità dei numeri interi del piano?",
    )
    val millimetre = if (language == AppLanguage.RUSSIAN) "мм" else "mm"
    val centimetre = if (language == AppLanguage.RUSSIAN) "см" else "cm"
    private val metre = if (language == AppLanguage.RUSSIAN) "м" else "m"

    fun agreement(count: Int, spread: Double): String {
        val percent = number(maxOf(.1, spread * 100), 1)
        return tr(
            "Совпало размеров: $count, расхождение до $percent %.", "Übereinstimmende Masse: $count, Abweichung bis $percent %.",
            "Zgodne wymiary: $count, różnica do $percent %.", "Matching dimensions: $count, deviation up to $percent %.",
            "Cotes concordantes : $count, écart jusqu’à $percent %.", "Quote concordanti: $count, scarto fino a $percent %.",
        )
    }

    fun area(scale: PlanScale): String {
        val size = "${number(scale.widthMm / 1000, 2)} × ${number(scale.heightMm / 1000, 2)} $metre"
        return tr("Рамка в натуре: $size.", "Rahmen in Wirklichkeit: $size.", "Ramka w rzeczywistości: $size.", "Real size of the frame: $size.", "Cadre en réalité : $size.", "Riquadro reale: $size.") +
            (scale.ratio?.let { n -> " " + tr("Подпись 1:$n подходит.", "Angabe 1:$n passt.", "Opis 1:$n pasuje.", "The printed 1:$n fits.", "La mention 1:$n concorde.", "L’indicazione 1:$n corrisponde.") } ?: "")
    }

    fun deviation(error: Double): String = (if (error < 0) "−" else "+") + number(abs(error) * 100, 1) + " %"
}

private fun AppLanguage.locale(): Locale = when (this) {
    AppLanguage.RUSSIAN -> Locale.forLanguageTag("ru")
    AppLanguage.GERMAN -> Locale.forLanguageTag("de-CH")
    AppLanguage.POLISH -> Locale.forLanguageTag("pl")
    AppLanguage.ENGLISH -> Locale.ENGLISH
    AppLanguage.FRENCH -> Locale.FRENCH
    AppLanguage.ITALIAN -> Locale.ITALIAN
}

/** Result of reading: how many dimensions agree, how well, and which ones to switch off. */
@Composable
internal fun PhotoScalePanel(
    busy: Boolean,
    failed: Boolean,
    scale: PlanScale?,
    reading: PhotoReading?,
    excluded: Set<Int>,
    unit: DrawingUnit?,
    words: PhotoScaleWords,
    enabled: Boolean,
    onExclude: (Set<Int>) -> Unit,
    onUnit: (DrawingUnit) -> Unit,
    onAgain: () -> Unit,
) {
    if (!busy && !failed && scale == null) return
    val sure = scale?.trust == ScaleTrust.AGREED
    Surface(
        Modifier.fillMaxWidth().testTag("photo-scale"),
        shape = MaterialTheme.shapes.medium,
        color = if (sure) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when {
                busy -> {
                    Text(words.reading, style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                scale != null && reading != null -> {
                    Text(if (sure) words.found else words.check, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("photo-scale-title"))
                    Text(words.agreement(scale.used.size, scale.spread), style = MaterialTheme.typography.bodyMedium)
                    if (!scale.unitUncertain) Text(words.area(scale), style = MaterialTheme.typography.bodyMedium)
                    if (scale.unitUncertain || unit != null) {
                        Text(words.units, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error.takeIf { unit == null } ?: MaterialTheme.colorScheme.onSurface)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for ((candidate, label) in listOf(DrawingUnit.MILLIMETRE to words.millimetre, DrawingUnit.CENTIMETRE to words.centimetre)) {
                                FilterChip(
                                    selected = unit == candidate, onClick = { onUnit(candidate) }, enabled = enabled,
                                    label = { Text(label) }, modifier = Modifier.testTag("photo-unit-${candidate.name}"),
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        reading.plan.dimensions.forEachIndexed { i, dimension ->
                            val used = scale.used.firstOrNull { it.dimension === dimension }
                            if (used != null || i in excluded) FilterChip(
                                selected = used != null,
                                onClick = { onExclude(if (i in excluded) excluded - i else excluded + i) },
                                enabled = enabled,
                                label = { Text(dimension.text + (used?.let { "  " + words.deviation(it.error) } ?: "")) },
                            )
                        }
                    }
                }
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(words.none, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onAgain, enabled = enabled) { Text(words.again) }
                }
            }
        }
    }
}
