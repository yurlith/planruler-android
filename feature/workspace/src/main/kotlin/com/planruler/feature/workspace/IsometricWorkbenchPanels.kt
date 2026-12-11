package com.planruler.feature.workspace

import com.planruler.designsystem.component.drawPipeContour
import com.planruler.designsystem.component.drawPipeMouth
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.planruler.isometric.IsoAxis
import com.planruler.isometric.IsoProjection
import com.planruler.isometric.P2
import com.planruler.isometric.Vec3
import com.planruler.model.AppLanguage
import com.planruler.model.IsoGridStyle
import com.planruler.model.IsoProjectionStyle
import com.planruler.pipecalculator.ELBOW_45_3D_CATALOG
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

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
            OutlinedTextField(length, onLength, label = { Text(words.length) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); keyboard?.hide() }),
                modifier = Modifier.weight(1f).onFocusChanged { onLengthFocus(it.isFocused) }.testTag("iso-run-length"))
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IsoOffsetSheet(language: AppLanguage, dn: Int?, initialAxis: IsoAxis, onAdd: (IsometricOffsetPlan) -> Boolean, onDismiss: () -> Unit) {
    val text = IsoWorkbenchText(language)
    val catalogRadius = ELBOW_45_3D_CATALOG.firstOrNull { it.dn == dn }?.centerlineRadiusMm
    var height by rememberSaveable { mutableStateOf("500") }
    var lead by rememberSaveable { mutableStateOf("300") }
    var tail by rememberSaveable { mutableStateOf("300") }
    var radius by rememberSaveable(dn) { mutableStateOf(catalogRadius?.let(::isoWorkbenchNumber).orEmpty()) }
    var gap by rememberSaveable { mutableStateOf("2") }
    var angle by rememberSaveable { mutableStateOf(45.0) }
    var forward by rememberSaveable { mutableStateOf(initialAxis) }
    var towards by rememberSaveable { mutableStateOf(if (abs(initialAxis.unit.z) > .5) IsoAxis.EAST else IsoAxis.UP) }
    val draft = IsometricOffsetDraft(height, angle, radius, gap, lead, tail, forward, towards)
    val plan = remember(draft) { draft.plan() }
    var help by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.94f).padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text.offset, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton({ help = true }) { Text("?", style = MaterialTheme.typography.titleLarge) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                IsoOffsetSketch(plan)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IsoAxisChoice(text.forward, forward, IsoAxis.entries, text, Modifier.weight(1f)) { candidate ->
                        forward = candidate
                        if (abs(candidate.unit.dot(towards.unit)) > .5) towards = if (abs(candidate.unit.z) > .5) IsoAxis.EAST else IsoAxis.UP
                    }
                    IsoAxisChoice(text.offsetDirection, towards, IsoAxis.entries.filter { abs(it.unit.dot(forward.unit)) < .5 }, text, Modifier.weight(1f)) { towards = it }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IsoNumberField(height, { height = it }, text.offsetHeight, "iso-offset-height", Modifier.weight(1f))
                    IsoNumberField(radius, { radius = it }, text.radius, "iso-offset-radius", Modifier.weight(1f))
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15.0, 22.5, 30.0, 45.0, 60.0, 90.0).forEach { candidate ->
                        FilterChip(angle == candidate, { angle = candidate }, { Text("${isoWorkbenchNumber(candidate)}°") })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IsoNumberField(lead, { lead = it }, text.before, "iso-offset-lead", Modifier.weight(1f))
                    IsoNumberField(tail, { tail = it }, text.after, "iso-offset-tail", Modifier.weight(1f))
                }
                IsoNumberField(gap, { gap = it }, text.gap, "iso-offset-gap", Modifier.fillMaxWidth())
            }
            Surface(color = if (plan == null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium, modifier = Modifier.padding(vertical = 6.dp)) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (plan == null) Text(text.offsetInvalid) else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text.cut, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                            Text("${isoWorkbenchNumber(plan.cuts[1])} mm", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("iso-offset-cut"))
                        }
                        Text("${text.before}: ${isoWorkbenchNumber(plan.cuts[0])} · ${text.after}: ${isoWorkbenchNumber(plan.cuts[2])} mm", style = MaterialTheme.typography.bodySmall)
                        Text("L = ${isoWorkbenchNumber(plan.geometry.travelMm)} mm · X = ${isoWorkbenchNumber(plan.geometry.advanceMm)} mm", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Button({ plan?.let { if (onAdd(it)) onDismiss() } }, enabled = plan != null,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 48.dp).testTag("iso-offset-add"), shape = MaterialTheme.shapes.medium) {
                Text(text.addOffset)
            }
        }
    }
    if (help) AlertDialog({ help = false }, title = { Text(text.offset) }, text = { Text(text.offsetHint + "\n\n" + text.cutHint) },
        confirmButton = { TextButton({ help = false }) { Text("OK") } })
}

@Composable
private fun IsoAxisChoice(label: String, axis: IsoAxis, values: List<IsoAxis>, words: IsoWorkbenchText, modifier: Modifier, onSelect: (IsoAxis) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton({ expanded = true }, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 8.dp), shape = MaterialTheme.shapes.medium) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                Text(words.direction(axis), style = MaterialTheme.typography.labelLarge)
            }
            Text("⌄")
        }
        DropdownMenu(expanded, { expanded = false }) { values.forEach { candidate ->
            DropdownMenuItem(text = { Text(words.direction(candidate)) }, onClick = { onSelect(candidate); expanded = false }, Modifier.testTag("iso-offset-${candidate.name}"))
        } }
    }
}

@Composable
private fun IsoOffsetSketch(plan: IsometricOffsetPlan?) {
    val color = MaterialTheme.colorScheme.primary
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Canvas(Modifier.fillMaxWidth().height(116.dp).padding(18.dp)) {
            val g = plan?.geometry
            val h = g?.offsetMm ?: 500.0
            val run = g?.advanceMm ?: 500.0
            val lead = plan?.deltas?.first()?.length ?: 300.0
            val tail = plan?.deltas?.last()?.length ?: 300.0
            val scale = min(size.width / (lead + run + tail), size.height / h).toFloat()
            val left = (size.width - (lead + run + tail).toFloat() * scale) / 2
            val bottom = (size.height + h.toFloat() * scale) / 2
            val points = listOf(Offset(left, bottom), Offset(left + lead.toFloat() * scale, bottom),
                Offset(left + (lead + run).toFloat() * scale, bottom - h.toFloat() * scale),
                Offset(left + (lead + run + tail).toFloat() * scale, bottom - h.toFloat() * scale))
            val pipe = androidx.compose.ui.graphics.Path().apply {
                moveTo(points[0].x, points[0].y)
                for (i in 1 until points.lastIndex) {
                    val before = points[i - 1] - points[i]
                    val after = points[i + 1] - points[i]
                    val trim = min(min(before.getDistance(), after.getDistance()) * .25f, 14.dp.toPx())
                    val a = points[i] + before / before.getDistance().coerceAtLeast(1f) * trim
                    val b = points[i] + after / after.getDistance().coerceAtLeast(1f) * trim
                    lineTo(a.x, a.y); quadraticBezierTo(points[i].x, points[i].y, b.x, b.y)
                }
                lineTo(points.last().x, points.last().y)
            }
            drawPipeContour(pipe, 13.dp.toPx(), androidx.compose.ui.graphics.Color(0xFF9CCEFF), points.first(), points.last())
            drawPipeMouth(points.first(), Offset(-1f, 0f), 13.dp.toPx(), androidx.compose.ui.graphics.Color(0xFF9CCEFF))
            drawPipeMouth(points.last(), Offset(1f, 0f), 13.dp.toPx(), androidx.compose.ui.graphics.Color(0xFF9CCEFF))
        }
    }
}

@Composable
internal fun IsoNumberField(value: String, onValue: (String) -> Unit, label: String, tag: String, modifier: Modifier = Modifier) {
    OutlinedTextField(value, { onValue(it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(10)) },
        label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = MaterialTheme.shapes.medium, modifier = modifier.testTag(tag))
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
    val length get() = t("Длина, мм", "Length, mm", "Länge, mm", "Długość, mm", "Longueur, mm", "Lunghezza, mm")
    val addPipe get() = t("Добавить трубу", "Add pipe", "Rohr hinzufügen", "Dodaj rurę", "Ajouter un tube", "Aggiungi tubo")
    val offset get() = t("Этаж", "Offset", "Etage", "Odsadzka", "Baïonnette", "Sfalsamento")
    val offsetHint get() = t("Два отвода и три участка трубы. Размеры схемы — по осям.", "Two elbows and three pipe runs. Drawing dimensions follow the centreline.", "Zwei Bögen und drei Rohrstücke. Zeichnungsmaße auf der Achse.", "Dwa kolana i trzy odcinki rury. Wymiary rysunku w osi.", "Deux coudes et trois tubes. Cotes du dessin sur l’axe.", "Due curve e tre tubi. Quote del disegno sull’asse.")
    val forward get() = t("Направление трассы", "Run direction", "Leitungsrichtung", "Kierunek trasy", "Direction du tracé", "Direzione del percorso")
    val offsetDirection get() = t("Куда сместить", "Offset towards", "Versatz nach", "Przesunięcie w", "Décaler vers", "Sposta verso")
    val offsetHeight get() = t("Смещение H, мм", "Offset H, mm", "Versatz H, mm", "Przesunięcie H, mm", "Décalage H, mm", "Spostamento H, mm")
    val radius get() = t("Радиус по оси R, мм", "Centreline R, mm", "Achsradius R, mm", "Promień osi R, mm", "Rayon à l’axe R, mm", "Raggio in asse R, mm")
    val before get() = t("До отвода", "Before elbow", "Vor Bogen", "Przed kolanem", "Avant coude", "Prima della curva")
    val after get() = t("После отвода", "After elbow", "Nach Bogen", "Za kolanem", "Après coude", "Dopo la curva")
    val gap get() = t("Зазор у отвода, мм", "Elbow weld gap, mm", "Schweißspalt am Bogen, mm", "Szczelina przy kolanie, mm", "Jeu de soudure au coude, mm", "Gioco alla curva, mm")
    val cut get() = t("Отрезать вставку", "Cut the insert", "Zwischenstück schneiden", "Długość wstawki", "Couper la manchette", "Tagliare l’inserto")
    val cutHint get() = t("Резы для открытых концов: зазоры учтены у отводов. Сверьте R с реальными деталями. L — между центрами, C — заготовка.", "Cuts for open ends, allowing gaps at the elbows. Check R on your actual fittings. L is centre-to-centre; C is the cut length.", "Zuschnitte für offene Enden mit Spalt an den Bögen. R am Bauteil prüfen. L: Achsabstand; C: Zuschnitt.", "Cięcie dla otwartych końców ze szczeliną przy kolanach. Sprawdź R kształtek. L: między osiami; C: cięcie.", "Coupes pour extrémités ouvertes avec jeu aux coudes. Vérifiez R sur vos pièces. L : entraxe ; C : coupe.", "Tagli per estremità aperte con gioco alle curve. Verifica R sui pezzi. L: interasse; C: taglio.")
    val offsetInvalid get() = t("Проверьте размеры: каждый отрезок после вычета отводов и зазоров должен быть не короче 1 мм.", "Check the dimensions: every cut must remain at least 1 mm after elbows and gaps.", "Maße prüfen: jeder Zuschnitt muss nach Bögen und Spalten mindestens 1 mm bleiben.", "Sprawdź wymiary: po odjęciu kolan i szczelin każdy odcinek musi mieć co najmniej 1 mm.", "Vérifiez les cotes : chaque coupe doit rester d’au moins 1 mm après coudes et jeux.", "Verifica le quote: ogni taglio deve restare almeno 1 mm dopo curve e giochi.")
    val addOffset get() = t("Добавить этаж в схему", "Add offset to drawing", "Etage einfügen", "Dodaj odsadzkę do rysunku", "Ajouter la baïonnette", "Aggiungi sfalsamento")
    val pipeSettings get() = t("Труба и система", "Pipe and system", "Rohr und System", "Rura i instalacja", "Tube et réseau", "Tubo e impianto")
    val grid get() = t("Поле и привязка", "Paper and snap", "Raster und Fang", "Siatka i przyciąganie", "Grille et accrochage", "Griglia e aggancio")
    val snap get() = t("Шаг", "Snap", "Schritt", "Krok", "Pas", "Passo")
    val parts get() = t("Детали", "Parts", "Teile", "Części", "Pièces", "Pezzi")
    val pan get() = t("Переместить поле", "Pan paper", "Raster verschieben", "Przesuń siatkę", "Déplacer la grille", "Sposta la griglia")
    val drawHint get() = t("Ведите пальцем — рисовать. Нажмите трубу — изменить.", "Drag to draw. Tap a pipe to edit.", "Ziehen: zeichnen. Rohr antippen: bearbeiten.", "Przeciągnij, by rysować. Dotknij rury, by edytować.", "Glissez pour tracer. Touchez un tube pour modifier.", "Trascina per disegnare. Tocca un tubo per modificarlo.")
    val startHint get() = t("Нажмите на поле: начало новой трассы", "Tap the paper to place the new start", "Raster antippen: neue Leitung beginnen", "Dotknij siatki, by wybrać początek", "Touchez la grille pour placer le départ", "Tocca la griglia per scegliere l’inizio")
    val selectHint get() = t("Нажмите трубу: длина, продолжение, удаление", "Tap a pipe: length, continue, delete", "Rohr antippen: Länge, Fortsetzen, Löschen", "Dotknij rury: długość, kontynuuj, usuń", "Touchez un tube : longueur, continuer, supprimer", "Tocca un tubo: lunghezza, continua, elimina")
    val crossNoJoin get() = t("Пересечь без соединения", "Cross without joining", "Kreuzen ohne Verbinden", "Krzyżuj bez łączenia", "Croiser sans raccorder", "Incrocia senza collegare")
    val actions get() = t("Действия", "Actions", "Aktionen", "Działania", "Actions", "Azioni")
    val service get() = t("Назначение трубы", "Pipe service", "Rohrmedium", "Medium rury", "Fluide du tube", "Fluido del tubo")
    val fromStart get() = t("От начала трубы", "From pipe start", "Ab Rohranfang", "Od początku rury", "Depuis le début", "Dall’inizio del tubo")
    val fromEnd get() = t("От конца трубы", "From pipe end", "Ab Rohrende", "Od końca rury", "Depuis la fin", "Dalla fine del tubo")
    val branchHere get() = t("Тройник в выбранной точке", "Branch at selected point", "Abzweig an gewählter Stelle", "Odgałęzienie w wybranym punkcie", "Branche au point choisi", "Diramazione nel punto scelto")
    val newRun get() = t("Новая трасса", "New run", "Neue Leitung", "Nowa trasa", "Nouveau tracé", "Nuovo percorso")
    val selected get() = t("Выбранный участок", "Selected run", "Gewählter Abschnitt", "Wybrany odcinek", "Tronçon sélectionné", "Tratto selezionato")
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
