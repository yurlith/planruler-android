package com.planruler.feature.workspace

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
) {
    val words = IsoWorkbenchText(language)
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (hasHead) words.continueRun else words.firstRun, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            if (hasHead) TextButton(onFinish, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)) { Text(words.finish) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            IsoDirectionPad(projection, axis, onAxis, words, Modifier.width(154.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    length, onLength, label = { Text(words.length) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("iso-run-length"),
                )
                Button({ focus.clearFocus(); keyboard?.hide(); onAdd() }, enabled = isometricTypedLength(length) != null,
                    modifier = Modifier.fillMaxWidth().height(44.dp).testTag("iso-add-run"), shape = RoundedCornerShape(14.dp)) {
                    Text(words.addPipe)
                }
            }
        }
    }
}

@Composable
private fun IsoDirectionPad(
    projection: IsoProjection, selected: IsoAxis, onSelect: (IsoAxis) -> Unit,
    words: IsoWorkbenchText, modifier: Modifier = Modifier,
) {
    val upper = listOf(IsoAxis.NORTH, IsoAxis.UP, IsoAxis.EAST)
    val lower = listOf(IsoAxis.WEST, IsoAxis.DOWN, IsoAxis.SOUTH)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(upper, lower).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { axis ->
                    val color = if (selected == axis) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    Surface(
                        onClick = { onSelect(axis) }, shape = RoundedCornerShape(12.dp),
                        color = if (selected == axis) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("iso-direction-${axis.name}")
                            .semantics { contentDescription = words.direction(axis) },
                    ) {
                        Canvas(Modifier.fillMaxSize().padding(12.dp)) {
                            val projected = projection.project(axis.unit).normalized()
                            val vector = Offset(projected.x.toFloat(), -projected.y.toFloat())
                            val a = center - vector * (size.minDimension * .42f)
                            val b = center + vector * (size.minDimension * .42f)
                            val normal = Offset(-vector.y, vector.x)
                            drawLine(color, a, b, 2.5.dp.toPx(), cap = StrokeCap.Round)
                            drawLine(color, b, b - vector * 7.dp.toPx() + normal * 4.dp.toPx(), 2.5.dp.toPx(), cap = StrokeCap.Round)
                            drawLine(color, b, b - vector * 7.dp.toPx() - normal * 4.dp.toPx(), 2.5.dp.toPx(), cap = StrokeCap.Round)
                        }
                    }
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
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.94f)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text.offset, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(text.offsetHint, style = MaterialTheme.typography.bodySmall)
            IsoOffsetSketch(plan)
            Text(text.forward, style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IsoAxis.entries.forEach { candidate ->
                    FilterChip(forward == candidate, {
                        forward = candidate
                        if (abs(candidate.unit.dot(towards.unit)) > .5) towards = if (abs(candidate.unit.z) > .5) IsoAxis.EAST else IsoAxis.UP
                    }, { Text(text.direction(candidate)) })
                }
            }
            Text(text.offsetDirection, style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IsoAxis.entries.filter { abs(it.unit.dot(forward.unit)) < .5 }.forEach { candidate ->
                    FilterChip(towards == candidate, { towards = candidate }, { Text(text.direction(candidate)) }, Modifier.testTag("iso-offset-${candidate.name}"))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IsoNumberField(height, { height = it }, text.offsetHeight, "iso-offset-height", Modifier.weight(1f))
                IsoNumberField(radius, { radius = it }, text.radius, "iso-offset-radius", Modifier.weight(1f))
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15.0, 22.5, 30.0, 45.0, 60.0, 90.0).forEach { candidate ->
                    FilterChip(angle == candidate, { angle = candidate }, { Text("${isoWorkbenchNumber(candidate)}°") })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IsoNumberField(lead, { lead = it }, text.before, "iso-offset-lead", Modifier.weight(1f))
                IsoNumberField(tail, { tail = it }, text.after, "iso-offset-tail", Modifier.weight(1f))
            }
            IsoNumberField(gap, { gap = it }, text.gap, "iso-offset-gap", Modifier.fillMaxWidth())
            Text(text.cutHint, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(color = if (plan == null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (plan == null) Text(text.offsetInvalid) else {
                        Text(text.cut, style = MaterialTheme.typography.labelLarge)
                        Text("C = ${isoWorkbenchNumber(plan.cuts[1])} mm", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("iso-offset-cut"))
                        Text("${text.before}: ${isoWorkbenchNumber(plan.cuts[0])} mm · ${text.after}: ${isoWorkbenchNumber(plan.cuts[2])} mm", style = MaterialTheme.typography.bodySmall)
                        Text("L = ${isoWorkbenchNumber(plan.geometry.travelMm)} mm · X = ${isoWorkbenchNumber(plan.geometry.advanceMm)} mm", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Button({ plan?.let { if (onAdd(it)) onDismiss() } }, enabled = plan != null,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("iso-offset-add"), shape = RoundedCornerShape(16.dp)) { Text(text.addOffset) }
        }
        }
    }
}

@Composable
private fun IsoOffsetSketch(plan: IsometricOffsetPlan?) {
    val color = MaterialTheme.colorScheme.primary
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Canvas(Modifier.fillMaxWidth().height(104.dp).padding(16.dp)) {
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
            points.zipWithNext().forEach { (a, b) -> drawLine(color, a, b, 5.dp.toPx(), cap = StrokeCap.Round) }
            points.forEach { drawCircle(color, 4.dp.toPx(), it) }
        }
    }
}

@Composable
internal fun IsoNumberField(value: String, onValue: (String) -> Unit, label: String, tag: String, modifier: Modifier = Modifier) {
    OutlinedTextField(value, { onValue(it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(10)) },
        label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(14.dp), modifier = modifier.testTag(tag))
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
    val drawHint get() = t("Ведите пальцем по осям. Два пальца — масштаб и сдвиг.", "Draw along the axes. Use two fingers to pan and zoom.", "Entlang der Achsen zeichnen. Zwei Finger: Verschieben und Zoom.", "Rysuj wzdłuż osi. Dwa palce: przesuwanie i zoom.", "Dessinez sur les axes. Deux doigts : déplacer et zoomer.", "Disegna lungo gli assi. Due dita: sposta e ingrandisci.")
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
