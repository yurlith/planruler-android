package com.planruler.feature.workspace

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import com.planruler.designsystem.component.MeasurementNumberField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.planruler.isometric.IsoAxis
import com.planruler.isometric.IsoProjection
import com.planruler.model.AppLanguage
import com.planruler.model.IsoGridStyle
import java.util.Locale
import com.planruler.designsystem.component.PipeSizeCopy

internal val isoStepChoices = listOf(1.0, 5.0, 10.0, 25.0, 50.0, 100.0, 250.0, 500.0)

@Composable
internal fun IsoStepMenu(
    step: Double, words: IsoWorkbenchText, sizes: PipeSizeCopy, choose: (Double) -> Unit, custom: () -> Unit,
) {
    val open = remember { mutableStateOf(false) }
    Box {
        FilterChip(false, { open.value = true }, {
            Text(sizes.number(step) + " " + sizes.mm + " ▾", maxLines = 1, style = MaterialTheme.typography.labelMedium)
        }, Modifier.testTag("iso-snap-step"))
        DropdownMenu(open.value, { open.value = false }) {
            isoStepChoices.forEach { value ->
                DropdownMenuItem(
                    text = { Text((if (value == step) "✓ " else "") + sizes.number(value) + " " + sizes.mm) },
                    onClick = { open.value = false; choose(value) },
                    modifier = Modifier.testTag("iso-step-" + value.toInt()),
                )
            }
            DropdownMenuItem(text = { Text(words.snap + "…") }, onClick = { open.value = false; custom() },
                modifier = Modifier.testTag("iso-step-custom"))
        }
    }
}

/** Small, always reachable controls; the drawing retains most of the screen. */
@Composable
internal fun IsoDrawingDock(
    language: AppLanguage,
    projection: IsoProjection,
    axis: IsoAxis,
    onAxis: (IsoAxis) -> Unit,
    length: String,
    onLength: (String) -> Unit,
    onAdd: () -> Unit,
    onFinish: () -> Unit,
    hasHead: Boolean,
    canAdd: Boolean = true,
    onLengthFocus: (Boolean) -> Unit = {},
) {
    val words = IsoWorkbenchText(language)
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        IsoDirectionPad(projection, axis, onAxis, words, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IsoNumberField(length, onLength, words.length, "iso-run-length",
                Modifier.weight(1f).onFocusChanged { onLengthFocus(it.isFocused) },
                invalid = length.isNotEmpty() && isometricTypedLength(length) == null)
            Button({ focus.clearFocus(); keyboard?.hide(); onAdd() }, enabled = canAdd && isometricTypedLength(length) != null,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("iso-add-run"), shape = MaterialTheme.shapes.medium,
                contentPadding = PaddingValues(horizontal = 8.dp)) { Text("+ " + words.add, maxLines = 1) }
            if (hasHead) TextButton({ focus.clearFocus(); keyboard?.hide(); onFinish() }, Modifier.testTag("iso-finish-run"), contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(words.finish, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun IsoDirectionPad(
    projection: IsoProjection, selected: IsoAxis, onSelect: (IsoAxis) -> Unit,
    words: IsoWorkbenchText, modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(IsoAxis.NORTH, IsoAxis.UP, IsoAxis.EAST, IsoAxis.WEST, IsoAxis.DOWN, IsoAxis.SOUTH).forEach { axis ->
            val active = selected == axis
            val color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            Surface(onClick = { onSelect(axis) }, shape = MaterialTheme.shapes.medium,
                border = androidx.compose.foundation.BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                modifier = Modifier.weight(1f).height(48.dp).testTag("iso-direction-${axis.name}")
                    .semantics { contentDescription = words.direction(axis) }) {
                Canvas(Modifier.fillMaxSize().padding(12.dp)) {
                    val projected = projection.project(axis.unit).normalized()
                    val vector = Offset(projected.x.toFloat(), -projected.y.toFloat())
                    val a = center - vector * (size.minDimension * .42f)
                    val b = center + vector * (size.minDimension * .42f)
                    val normal = Offset(-vector.y, vector.x)
                    drawLine(color, a, b, 2.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(color, b, b - vector * 7.dp.toPx() + normal * 4.dp.toPx(), 2.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(color, b, b - vector * 7.dp.toPx() - normal * 4.dp.toPx(), 2.dp.toPx(), cap = StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
internal fun IsoNumberField(
    value: String, onValue: (String) -> Unit, label: String, tag: String, modifier: Modifier = Modifier,
    invalid: Boolean = value.isNotEmpty() && isoDecimal(value) == null,
) {
    MeasurementNumberField(value, onValue, label, modifier.testTag(tag), invalid = invalid)
}

internal fun isoWorkbenchNumber(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.US, "%.1f", value)

internal class IsoWorkbenchText(private val language: AppLanguage) {
    private fun t(ru: String, en: String, de: String, pl: String, fr: String, it: String) = when (language) {
        AppLanguage.RUSSIAN -> ru; AppLanguage.ENGLISH -> en; AppLanguage.GERMAN -> de
        AppLanguage.POLISH -> pl; AppLanguage.FRENCH -> fr; AppLanguage.ITALIAN -> it
    }
    val firstRun get() = t("Первый участок", "First run", "Erster Abschnitt", "Pierwszy odcinek", "Premier tronçon", "Primo tratto")
    val continueRun get() = t("Продолжить трассу", "Continue the run", "Leitung fortsetzen", "Kontynuuj trasę", "Continuer le tracé", "Continua il percorso")
    val finish get() = t("Завершить", "Finish", "Beenden", "Zakończ", "Terminer", "Termina")
    val add get() = t("Добавить", "Add", "Einfügen", "Dodaj", "Ajouter", "Aggiungi")
    val continuePipe get() = t("Продолжить", "Continue", "Fortsetzen", "Kontynuuj", "Continuer", "Continua")
    val branch get() = t("Тройник", "Branch", "Abzweig", "Odgałęź", "Piquage", "Deriva")
    val continueHint get() = t("Тяните от зелёной точки или введите длину", "Drag from the green dot or enter a length", "Vom grünen Punkt ziehen oder Länge eingeben", "Przeciągnij od zielonego punktu lub wpisz długość", "Partez du point vert ou saisissez la longueur", "Trascina dal punto verde o inserisci la lunghezza")
    val length get() = t("Длина, мм", "Length, mm", "Länge, mm", "Długość, mm", "Longueur, mm", "Lunghezza, mm")
    val addPipe get() = t("Добавить трубу", "Add pipe", "Rohr hinzufügen", "Dodaj rurę", "Ajouter un tube", "Aggiungi tubo")
    val offset get() = t("Отступ", "Offset", "Etage", "Odsadzka", "Baïonnette", "Sfalsamento")
    val offsetHint get() = t("Два отвода и три участка трубы. Размеры схемы — по осям.", "Two elbows and three pipe runs. Drawing dimensions follow the centreline.", "Zwei Bögen und drei Rohrstücke. Zeichnungsmasse auf der Achse.", "Dwa kolana i trzy odcinki rury. Wymiary rysunku w osi.", "Deux coudes et trois tubes. Cotes du dessin sur l’axe.", "Due curve e tre tubi. Quote del disegno sull’asse.")
    val forward get() = t("Направление трассы", "Run direction", "Leitungsrichtung", "Kierunek trasy", "Direction du tracé", "Direzione del percorso")
    val offsetDirection get() = t("Куда сместить", "Offset towards", "Versatz nach", "Przesunięcie w", "Décaler vers", "Sposta verso")
    val offsetHeight get() = t("Смещение H, мм", "Offset H, mm", "Versatz H, mm", "Przesunięcie H, mm", "Décalage H, mm", "Spostamento H, mm")
    val radius get() = t("Радиус по оси R, мм", "Centreline R, mm", "Achsradius R, mm", "Promień osi R, mm", "Rayon à l’axe R, mm", "Raggio in asse R, mm")
    val before get() = t("До отвода", "Before elbow", "Vor Bogen", "Przed kolanem", "Avant coude", "Prima della curva")
    val after get() = t("После отвода", "After elbow", "Nach Bogen", "Za kolanem", "Après coude", "Dopo la curva")
    val gap get() = t("Зазор у отвода, мм", "Elbow weld gap, mm", "Schweissspalt am Bogen, mm", "Szczelina przy kolanie, mm", "Jeu de soudure au coude, mm", "Gioco alla curva, mm")
    val cut get() = t("Отрезать вставку", "Cut the insert", "Zwischenstück schneiden", "Długość wstawki", "Couper la manchette", "Tagliare l’inserto")
    val cutHint get() = t("Резы для открытых концов: зазоры учтены у отводов. Сверьте R с реальными деталями. L — между центрами, C — заготовка.", "Cuts for open ends, allowing gaps at the elbows. Check R on your actual fittings. L is centre-to-centre; C is the cut length.", "Zuschnitte für offene Enden mit Spalt an den Bögen. R am Bauteil prüfen. L: Achsabstand; C: Zuschnitt.", "Cięcie dla otwartych końców ze szczeliną przy kolanach. Sprawdź R kształtek. L: między osiami; C: cięcie.", "Coupes pour extrémités ouvertes avec jeu aux coudes. Vérifiez R sur vos pièces. L : entraxe ; C : coupe.", "Tagli per estremità aperte con gioco alle curve. Verifica R sui pezzi. L: interasse; C: taglio.")
    val offsetInvalid get() = t("Проверьте размеры: каждый отрезок после вычета отводов и зазоров должен быть не короче 1 мм.", "Check the dimensions: every cut must remain at least 1 mm after elbows and gaps.", "Masse prüfen: jeder Zuschnitt muss nach Bögen und Spalten mindestens 1 mm bleiben.", "Sprawdź wymiary: po odjęciu kolan i szczelin każdy odcinek musi mieć co najmniej 1 mm.", "Vérifiez les cotes : chaque coupe doit rester d’au moins 1 mm après coudes et jeux.", "Verifica le quote: ogni taglio deve restare almeno 1 mm dopo curve e giochi.")
    val addOffset get() = t("Добавить отступ в схему", "Add offset to drawing", "Etage einfügen", "Dodaj odsadzkę do rysunku", "Ajouter la baïonnette", "Aggiungi sfalsamento")
    val pipeSettings get() = t("Труба и система", "Pipe and system", "Rohr und System", "Rura i instalacja", "Tube et réseau", "Tubo e impianto")
    val grid get() = t("Поле и привязка", "Paper and snap", "Raster und Fang", "Siatka i przyciąganie", "Grille et accrochage", "Griglia e aggancio")
    val snap get() = t("Шаг", "Snap", "Schritt", "Krok", "Pas", "Passo")
    val parts get() = t("Детали", "Parts", "Teile", "Części", "Pièces", "Pezzi")
    val pan get() = t("Переместить поле", "Pan paper", "Raster verschieben", "Przesuń siatkę", "Déplacer la grille", "Sposta la griglia")
    val move get() = t("Сдвиг", "Pan", "Schieben", "Przesuń", "Déplacer", "Sposta")
    val panHint get() = t("Тяните эскиз одним пальцем. Снова нажмите «Сдвиг» для выхода.",
        "Drag anywhere to pan. Tap Pan again to exit.", "Zum Verschieben ziehen. Zum Beenden erneut Schieben antippen.",
        "Przeciągnij szkic. Ponownie dotknij Przesuń, aby zakończyć.", "Faites glisser le dessin. Touchez Déplacer pour quitter.",
        "Trascina lo schema. Tocca di nuovo Sposta per uscire.")
    val newPipe get() = t("Новая труба", "New pipe", "Neues Rohr", "Nowa rura", "Nouveau tube", "Nuovo tubo")
    val axes get() = t("По осям", "Axes", "Achsen", "Po osiach", "Axes", "Assi")
    val drawHint get() = t("Ведите пальцем — рисовать. Нажмите трубу — изменить.", "Drag to draw. Tap a pipe to edit.", "Ziehen: zeichnen. Rohr antippen: bearbeiten.", "Przeciągnij, by rysować. Dotknij rury, by edytować.", "Glissez pour tracer. Touchez un tube pour modifier.", "Trascina per disegnare. Tocca un tubo per modificarlo.")
    val startHint get() = t("Коснитесь начала или сразу проведите новую трубу", "Tap a new start or drag to draw a separate pipe", "Start antippen oder neues Rohr ziehen", "Dotknij początku lub przeciągnij nową rurę", "Touchez le départ ou tracez un nouveau tube", "Tocca il punto di partenza o traccia un nuovo tubo")
    val selectHint get() = t("Нажмите трубу: длина, продолжение, удаление", "Tap a pipe: length, continue, delete", "Rohr antippen: Länge, Fortsetzen, Löschen", "Dotknij rury: długość, kontynuuj, usuń", "Touchez un tube : longueur, continuer, supprimer", "Tocca un tubo: lunghezza, continua, elimina")
    val crossNoJoin get() = t("Пересечь без соединения", "Cross without joining", "Kreuzen ohne Verbinden", "Krzyżuj bez łączenia", "Croiser sans raccorder", "Incrocia senza collegare")
    val actions get() = t("Действия", "Actions", "Aktionen", "Działania", "Actions", "Azioni")
    val service get() = t("Назначение трубы", "Pipe service", "Rohrmedium", "Medium rury", "Fluide du tube", "Fluido del tubo")
    val fromStart get() = t("От начала трубы", "From pipe start", "Ab Rohranfang", "Od początku rury", "Depuis le début", "Dall’inizio del tubo")
    val fromEnd get() = t("От конца трубы", "From pipe end", "Ab Rohrende", "Od końca rury", "Depuis la fin", "Dalla fine del tubo")
    val branchHere get() = t("Тройник в выбранной точке", "Branch at selected point", "Abzweig an gewählter Stelle", "Odgałęzienie w wybranym punkcie", "Branche au point choisi", "Diramazione nel punto scelto")
    val newRun get() = t("Новая трасса", "New run", "Neue Leitung", "Nowa trasa", "Nouveau tracé", "Nuovo percorso")
    val selected get() = t("Выбранный участок", "Selected run", "Gewählter Abschnitt", "Wybrany odcinek", "Tronçon sélectionné", "Tratto selezionato")
    val fixedEnd get() = t("Оставить на месте", "Keep fixed", "Festhalten", "Pozostaw na miejscu", "Garder fixe", "Tieni fisso")
    val crossing get() = t("Без стыка", "No joint", "Ohne Verbindung", "Bez złącza", "Sans raccord", "Senza raccordo")
    fun grid(style: IsoGridStyle) = when (style) {
        IsoGridStyle.ISOMETRIC -> t("Изосетка", "Isometric", "Isometrisch", "Izometryczna", "Isométrique", "Isometrica")
        IsoGridStyle.SQUARE -> t("Клетка", "Squares", "Kariert", "Kratka", "Carreaux", "Quadretti")
        IsoGridStyle.NONE -> t("Без сетки", "No grid", "Ohne Raster", "Bez siatki", "Sans grille", "Senza griglia")
    }
    fun direction(axis: IsoAxis) = when (axis) {
        IsoAxis.EAST -> t("Вправо ↗", "Right ↗", "Rechts ↗", "W prawo ↗", "Droite ↗", "Destra ↗")
        IsoAxis.WEST -> t("Влево ↙", "Left ↙", "Links ↙", "W lewo ↙", "Gauche ↙", "Sinistra ↙")
        IsoAxis.NORTH -> t("Вдаль ↖", "Away ↖", "Hinten ↖", "W głąb ↖", "Au fond ↖", "Lontano ↖")
        IsoAxis.SOUTH -> t("К себе ↘", "Towards ↘", "Vorne ↘", "Do siebie ↘", "Vers soi ↘", "Verso sé ↘")
        IsoAxis.UP -> t("Вверх ↑", "Up ↑", "Oben ↑", "W górę ↑", "Haut ↑", "Su ↑")
        IsoAxis.DOWN -> t("Вниз ↓", "Down ↓", "Unten ↓", "W dół ↓", "Bas ↓", "Giù ↓")
    }
}
