package com.planruler.feature.pipecalculator

import com.planruler.designsystem.localization.localizedMeasure
import com.planruler.fabrication3d.CapGeometry3D
import com.planruler.fabrication3d.ElbowGeometry3D
import com.planruler.fabrication3d.EqualTeeGeometry3D
import com.planruler.fabrication3d.PartInstance3D
import com.planruler.fabrication3d.ReducerGeometry3D
import com.planruler.fabrication3d.StraightPipeGeometry3D
import com.planruler.fabrication3d.WeldNeckFlangeGeometry3D
import com.planruler.model.AppLanguage
import java.util.Locale
import kotlin.math.abs

/** Short words printed next to dimensions on the drawing, in the PDF, the image and the cut list. */
internal class DrawingTerms(val language: AppLanguage) {
    val cut get() = t("РЕЗ", "CUT", "ZUSCHNITT", "CIĘCIE", "COUPE", "TAGLIO")
    val radius get() = t("R", "CLR", "R", "R", "R", "R")
    val run get() = t("ПРОХОД", "RUN", "DURCHGANG", "PRZELOT", "PASSAGE", "PASSAGGIO")
    val branch get() = t("ОТВЕТВЛ.", "BR", "ABGANG", "ODEJŚCIE", "DÉRIV.", "DERIV.")
    val boltCircle get() = t("ОКР. БОЛТОВ", "PCD", "LOCHKREIS", "ROZSTAW ŚRUB", "PERÇAGE", "INTERASSE FORI")
    val tee get() = t("ТРОЙНИК", "TEE", "T-STÜCK", "TRÓJNIK", "TÉ", "RACCORDO A T")
    val cap get() = t("ЗАГЛУШКА", "CAP", "KAPPE", "ZAŚLEPKA", "FOND", "FONDELLO")
    val eccentric get() = t("ЭКСЦ.", "ECC", "EXZ.", "MIMOŚR.", "EXC.", "ECC.")

    private fun t(russian: String, english: String, german: String, polish: String, french: String, italian: String) =
        when (language) {
            AppLanguage.RUSSIAN -> russian
            AppLanguage.ENGLISH -> english
            AppLanguage.GERMAN -> german
            AppLanguage.POLISH -> polish
            AppLanguage.FRENCH -> french
            AppLanguage.ITALIAN -> italian
        }
}

/** One line of the parts table: the part name and the sizes needed to cut or order it. */
internal fun PartInstance3D.drawingDescription(language: AppLanguage): String {
    val terms = DrawingTerms(language)
    val name = definition.kind.fieldKindName(language).uppercase()
    val description = when (val geometry = definition.geometry) {
        is StraightPipeGeometry3D ->
            "$name · ${terms.cut} ${mm(geometry.lengthMm)} · Ø${mm(geometry.outsideDiameterMm)}×${mm(geometry.wallThicknessMm)}"
        is ElbowGeometry3D ->
            "$name ${mm(abs(geometry.angleDeg))}° · ${elbowTakeOutLabel(geometry)} · ${terms.radius} ${mm(geometry.centerlineRadiusMm)} · Ø${mm(geometry.outsideDiameterMm)}"
        is WeldNeckFlangeGeometry3D ->
            "$name · L ${mm(geometry.faceToWeldMm)} · Ø${mm(geometry.outsideDiameterMm)} · " +
                "${terms.boltCircle} ${mm(geometry.boltCircleDiameterMm)} · ${geometry.boltHoleCount}×Ø${mm(geometry.boltHoleDiameterMm)}"
        is EqualTeeGeometry3D ->
            "$name · ${terms.run} ${mm(geometry.overallRunMm)} · ${terms.branch} ${mm(geometry.branchCenterToEndMm)} · " +
                "Ø${mm(geometry.outsideDiameterMm)}"
        is ReducerGeometry3D ->
            "$name · Ø${mm(geometry.largeOutsideDiameterMm)}/${mm(geometry.smallOutsideDiameterMm)} · L ${mm(geometry.lengthMm)}" +
                if (geometry.eccentric) " · ${terms.eccentric}" else ""
        is CapGeometry3D -> "$name · H ${mm(geometry.heightMm)} · Ø${mm(geometry.outsideDiameterMm)}"
    }
    return localizedMeasure(language, description)
}

private fun mm(value: Double): String = if (abs(value - value.toLong()) < 1e-6) {
    value.toLong().toString()
} else {
    String.format(Locale.US, "%.1f", value)
}
