package com.planruler.feature.workspace

import com.planruler.designsystem.component.PipeSizeCopy
import com.planruler.isometric.IsoCutIssue
import com.planruler.isometric.IsoEndCut
import com.planruler.model.AppLanguage
import com.planruler.model.FittingKind

internal class IsoCutText(private val language: AppLanguage) {
    val size = PipeSizeCopy(language)
    private val labeler = IsometricLabeler(language)
    fun mm(value: Double) = labeler.editableLength(value) + " " + size.mm
    private fun t(ru: String, de: String, pl: String, en: String, fr: String, it: String) = when (language) {
        AppLanguage.RUSSIAN -> ru
        AppLanguage.GERMAN -> de
        AppLanguage.POLISH -> pl
        AppLanguage.ENGLISH -> en
        AppLanguage.FRENCH -> fr
        AppLanguage.ITALIAN -> it
    }
    val cut = t("Отрезать", "Zuschnitt", "Przytnij", "Cut", "Coupe", "Taglio")
    val part = t("Фитинг", "Fitting", "Złączka", "Fitting", "Raccord", "Raccordo")
    val open = t("Свободный конец", "Offenes Ende", "Wolny koniec", "Open end", "Extrémité libre", "Estremità libera")
    val branch = t("Ветка", "Abzweig", "Odgałęzienie", "Branch", "Dérivation", "Derivazione")
    val run = t("Проход", "Durchgang", "Przelot", "Run", "Passage", "Passaggio")
    val remove = t("Снять", "Entfernen", "Usuń", "Remove", "Retirer", "Rimuovi")
    val replace = t("Заменить", "Ersetzen", "Zmień", "Replace", "Remplacer", "Sostituisci")
    val choosePipe = t("Выбрать трубу", "Rohr wählen", "Wybierz rurę", "Select pipe", "Choisir le tube", "Scegli il tubo")
    val setPipe = t("Установить фитинг и размер трубы", "Fitting und Rohrmass übernehmen", "Zastosuj złączkę i rozmiar rury", "Apply fitting and pipe size", "Appliquer le raccord et la dimension", "Applica raccordo e misura del tubo")
    val port = t("Подключение трубы", "Rohranschluss", "Podłączenie rury", "Pipe connection", "Raccordement du tube", "Attacco del tubo")
    val thisPipe = t("Эта труба", "Dieses Rohr", "Ta rura", "This pipe", "Ce tube", "Questo tubo")
    val noParts = t("Для этого узла нет подходящего фитинга. Проверьте углы, диаметры и серию труб.",
        "Kein passendes Fitting. Winkel, Durchmesser und Rohrserie prüfen.",
        "Brak pasującej złączki. Sprawdź kąty, średnice i serię rur.",
        "No matching fitting. Check angles, diameters and pipe series.",
        "Aucun raccord compatible. Vérifier les angles, diamètres et séries.",
        "Nessun raccordo compatibile. Controlla angoli, diametri e serie.")
    val stop = t("Точка чертежа у упора трубы", "Planpunkt am Rohranschlag", "Punkt rysunku na ograniczniku rury", "Drawing point at pipe stop", "Point du dessin à la butée du tube", "Punto del disegno alla battuta del tubo")
    val spigot = t("Точка чертежа на торце вставного конца", "Planpunkt am Einsteckende", "Punkt rysunku na końcu bosym", "Drawing point at spigot tip", "Point du dessin au bout mâle", "Punto del disegno alla punta del codolo")
    val datum = t("Меряйте до плоскости уплотнения фланца, оси тройника или отвода, торца свободной трубы.",
        "Bis zur Flanschdichtfläche, zur Achse des T-Stücks oder Bogens oder zum freien Rohrende messen.",
        "Mierz do powierzchni uszczelnienia kołnierza, osi trójnika lub kolana albo wolnego końca rury.",
        "Measure to the flange sealing face, tee or elbow centreline, or open pipe end.",
        "Mesurer au plan de joint de la bride, à l’axe du té ou du coude, ou au bout libre du tube.",
        "Misura fino alla superficie di tenuta della flangia, all’asse del raccordo a T o della curva, o all’estremità libera.")
    val takeouts = t("Z-размеры фитингов", "Z-Masse der Fittings", "Wymiary Z złączek", "Fitting Z dimensions", "Cotes Z des raccords", "Quote Z dei raccordi")
    fun wholeLine(count: Int) = t("Эту трубу на всю линию", "Dieses Rohr für die ganze Leitung", "Ta rura na całą linię",
        "Use this pipe for the whole line", "Ce tube pour toute la ligne", "Questo tubo per tutta la linea") + " (+$count)"
    val check = t("Проверить", "Prüfen", "Sprawdź", "Check", "Vérifier", "Verifica")
    val minimum = t("Минимум", "Minimum", "Minimum", "Minimum", "Minimum", "Minimo")
    val weldGap = t("Зазор под сварку", "Schweissspalt", "Szczelina spawalnicza", "Weld gap", "Jeu de soudage", "Gioco di saldatura")
    val weld = t("Сварной стык", "Schweissnaht", "Spoina", "Butt weld", "Soudure", "Saldatura")
    fun automatic(end: IsoEndCut) = if (end.kind == FittingKind.COUPLING) weld else kind(end.kind)
    val auto = t("авто", "auto", "auto", "auto", "auto", "auto")
    fun kind(kind: FittingKind) = when (kind) {
        FittingKind.FLANGE -> t("Фланец", "Flansch", "Kołnierz", "Flange", "Bride", "Flangia")
        FittingKind.TEE -> t("Тройник", "T-Stück", "Trójnik", "Tee", "Té", "Raccordo a T")
        FittingKind.REDUCER -> t("Переход", "Reduktion", "Redukcja", "Reducer", "Réduction", "Riduzione")
        FittingKind.ELBOW -> t("Отвод", "Bogen", "Kolano", "Elbow", "Coude", "Curva")
        FittingKind.COUPLING -> t("Муфта", "Muffe", "Mufa", "Coupling", "Manchon", "Manicotto")
    }
    fun issue(issue: IsoCutIssue) = when (issue) {
        IsoCutIssue.NEED_FITTING -> t("Выберите фитинг", "Fitting wählen", "Wybierz złączkę", "Select a fitting", "Choisir un raccord", "Scegli un raccordo")
        IsoCutIssue.INCOMPATIBLE -> t("Проверьте фитинг и трубу", "Fitting und Rohr prüfen", "Sprawdź złączkę i rurę", "Check fitting and pipe", "Vérifier le tube et le raccord", "Verifica tubo e raccordo")
        IsoCutIssue.MISSING_Z -> t("В каталоге нет Z", "Kein Z-Mass im Katalog", "Brak Z w katalogu", "No Z in catalogue", "Cote Z indisponible", "Quota Z non disponibile")
        IsoCutIssue.COMPONENT -> t("Неизвестен вычет арматуры", "Armaturenabzug unbekannt", "Nieznany wymiar armatury", "Unknown valve allowance", "Déduction de vanne inconnue", "Detrazione della valvola ignota")
        IsoCutIssue.TOO_SHORT -> t("Нет места для трубы", "Kein Platz für Rohr", "Brak miejsca na rurę", "No room for pipe", "Pas de place pour le tube", "Spazio insufficiente")
        IsoCutIssue.BELOW_MINIMUM -> t("Слишком короткий отрезок", "Rohrstück zu kurz", "Za krótki odcinek", "Pipe too short", "Tube trop court", "Tubo troppo corto")
    }
}
