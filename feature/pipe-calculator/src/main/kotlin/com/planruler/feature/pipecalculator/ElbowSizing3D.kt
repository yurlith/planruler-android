package com.planruler.feature.pipecalculator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.planruler.designsystem.localization.measured
import com.planruler.fabrication3d.AssemblyProfile3D
import com.planruler.fabrication3d.ChainPlan3D
import com.planruler.fabrication3d.ChainStep3D
import com.planruler.fabrication3d.ElbowProfile3D
import com.planruler.model.AppLanguage

/** How the fitter states the size of one elbow. */
internal enum class ElbowSizingMode { ROUTE, TAKE_OUT, RADIUS }

/** The typed size of one elbow. The chain only ever stores the radius it leads to. */
internal class ElbowSizing(
    val routeRadiusMm: Double,
    mode: ElbowSizingMode,
    takeOut: String,
    radius: String,
) {
    var mode by mutableStateOf(mode)
    var takeOut by mutableStateOf(takeOut)
    var radius by mutableStateOf(radius)

    /** Centreline radius at [angleDeg]; null while the entry gives none. */
    fun radiusMm(angleDeg: Double?): Double? = when (mode) {
        ElbowSizingMode.ROUTE -> routeRadiusMm
        ElbowSizingMode.RADIUS -> radius.toNumberOrNull()?.takeIf { it > 0.0 }
        ElbowSizingMode.TAKE_OUT -> {
            val z = takeOut.toNumberOrNull()
            if (z == null || angleDeg == null) null else elbowRadiusFromCenterToEnd(angleDeg, z)
        }
    }
}

internal fun elbowSizing(step: ChainStep3D.Elbow, routeRadiusMm: Double): ElbowSizing {
    val radius = step.centerlineRadiusMm ?: routeRadiusMm
    return ElbowSizing(
        routeRadiusMm = routeRadiusMm,
        mode = if (step.centerlineRadiusMm == null) ElbowSizingMode.ROUTE else ElbowSizingMode.TAKE_OUT,
        takeOut = elbowTakeOutMm(step.angleDeg, radius)?.let(::editableNumber).orEmpty(),
        radius = editableNumber(radius),
    )
}

private fun elbowSizingSaver(routeRadiusMm: Double): Saver<ElbowSizing, Any> = listSaver(
    save = { listOf(it.mode.name, it.takeOut, it.radius) },
    restore = { ElbowSizing(routeRadiusMm, ElbowSizingMode.valueOf(it[0]), it[1], it[2]) },
)

@Composable
internal fun rememberElbowSizing(partId: String, step: ChainStep3D.Elbow, routeRadiusMm: Double): ElbowSizing =
    rememberSaveable(partId, step, routeRadiusMm, saver = elbowSizingSaver(routeRadiusMm)) {
        elbowSizing(step, routeRadiusMm)
    }

/** Size of the selected elbow like the route, by take-out Z or by radius R, with the resulting values live. */
@Composable
internal fun ElbowSizingFields(
    sizing: ElbowSizing,
    angleDeg: Double?,
    elbow: ElbowProfile3D,
    language: AppLanguage,
) {
    val text = ElbowSizingText(language)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            items(ElbowSizingMode.entries) { mode ->
                FilterChip(
                    selected = sizing.mode == mode,
                    onClick = { sizing.mode = mode },
                    label = { Text(text.mode(mode)) },
                    modifier = Modifier.testTag(PipeCalculatorTags.assembly3DElbowSizing(mode.name)),
                )
            }
        }
        val field = Modifier.fillMaxWidth().testTag(PipeCalculatorTags.Assembly3DElbowSizeField)
        when (sizing.mode) {
            ElbowSizingMode.ROUTE -> Unit
            ElbowSizingMode.TAKE_OUT ->
                NumberField(sizing.takeOut, { sizing.takeOut = it }, text.takeOut, measured("mm"), field)
            ElbowSizingMode.RADIUS ->
                NumberField(sizing.radius, { sizing.radius = it }, text.radius, measured("mm"), field)
        }
        val radius = sizing.radiusMm(angleDeg)
        val minimum = elbow.outsideDiameterMm / 2.0
        when {
            radius == null || angleDeg == null -> Text(text.incomplete, color = MaterialTheme.colorScheme.error)
            radius <= minimum -> Text(
                "${text.tooSmall} ${measured("${sceneNumber(minimum)} mm")}",
                color = MaterialTheme.colorScheme.error,
            )
            else -> Text(
                measured("Z ${elbowTakeOutMm(angleDeg, radius)?.let(::sceneNumber) ?: "—"} · R ${sceneNumber(radius)} mm"),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
            )
        }
    }
}

/**
 * The plan with own elbow radii dropped where [profile]'s pipe is too thick for them. Without this
 * a change of pipe size would make the whole route invalid and lose it.
 */
internal fun ChainPlan3D.withElbowRadiiFitting(profile: AssemblyProfile3D): ChainPlan3D {
    val minimum = profile.elbow.outsideDiameterMm / 2.0
    fun fit(steps: List<ChainStep3D>): List<ChainStep3D> = steps.map { step ->
        when (step) {
            is ChainStep3D.Elbow ->
                if ((step.centerlineRadiusMm ?: return@map step) <= minimum) step.copy(centerlineRadiusMm = null) else step
            is ChainStep3D.Tee -> step.copy(branch = fit(step.branch))
            else -> step
        }
    }
    return copy(steps = fit(steps))
}

private class ElbowSizingText(private val language: AppLanguage) {
    private fun t(pl: String, en: String, de: String, fr: String, it: String, ru: String) = when (language) {
        AppLanguage.POLISH -> pl
        AppLanguage.ENGLISH -> en
        AppLanguage.GERMAN -> de
        AppLanguage.FRENCH -> fr
        AppLanguage.ITALIAN -> it
        AppLanguage.RUSSIAN -> ru
    }

    val title get() = t("Wymiar tego kolana", "Size of this elbow", "Grösse dieses Bogens", "Taille de ce coude", "Misura di questa curva", "Размер этого отвода")
    val takeOut get() = t("Wymiar montażowy Z", "Take-out Z", "Baumass Z", "Encombrement Z", "Ingombro Z", "Монтажный размер Z")
    val radius get() = t("Promień osi R", "Centreline radius R", "Achsradius R", "Rayon à l'axe R", "Raggio all'asse R", "Радиус по оси R")
    val incomplete get() = t("Wpisz kąt i wymiar", "Enter the angle and the size", "Winkel und Mass eingeben", "Saisissez l'angle et la cote", "Inserisci angolo e misura", "Введите угол и размер")
    val tooSmall get() = t("Za mały wymiar. Promień R musi być większy niż", "Too small. Radius R must exceed", "Zu klein. Radius R muss grösser sein als", "Trop petit. Le rayon R doit dépasser", "Troppo piccolo. Il raggio R deve superare", "Слишком мало. Радиус R должен быть больше")

    fun mode(mode: ElbowSizingMode) = when (mode) {
        ElbowSizingMode.ROUTE -> t("Jak cała trasa", "Same as route", "Wie die Leitung", "Comme le tracé", "Come il percorso", "Как у всей трассы")
        ElbowSizingMode.TAKE_OUT -> t("Według Z", "By Z", "Nach Z", "Par Z", "Per Z", "По Z")
        ElbowSizingMode.RADIUS -> t("Według promienia R", "By radius R", "Nach Radius R", "Par rayon R", "Per raggio R", "По радиусу R")
    }
}
