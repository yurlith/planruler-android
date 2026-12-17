package com.planruler.feature.workspace

import com.planruler.model.AppLanguage

internal class PlaneWords(private val language: AppLanguage) {
    private fun tr(ru: String, de: String, pl: String, en: String, fr: String, it: String) = when (language) {
        AppLanguage.RUSSIAN -> ru
        AppLanguage.GERMAN -> de
        AppLanguage.POLISH -> pl
        AppLanguage.ENGLISH -> en
        AppLanguage.FRENCH -> fr
        AppLanguage.ITALIAN -> it
    }

    val title = tr("Выровнять фото", "Foto entzerren", "Wyprostuj zdjęcie", "Straighten photo", "Redresser la photo", "Raddrizza foto")
    val hint = tr(
        "Для снимка под углом. Укажите четыре угла листа или плоского прямоугольника и его размеры.",
        "Bei schräger Aufnahme vier Ecken und Masse eines Blatts oder ebenen Rechtecks angeben.",
        "Dla zdjęcia pod kątem wskaż cztery rogi i wymiary kartki lub płaskiego prostokąta.",
        "For angled photos, mark the four corners and dimensions of a sheet or flat rectangle.",
        "Pour une vue oblique, indiquez les quatre coins et les dimensions d’un rectangle plat.",
        "Per foto inclinate, indica i quattro angoli e le misure di un rettangolo piano.",
    )
    val drag = tr(
        "Совместите метки с углами. В копию попадёт только область внутри рамки.",
        "Marken auf die Ecken ziehen. Nur der Rahmeninhalt wird kopiert.",
        "Przeciągnij punkty do rogów. Kopia obejmie tylko obszar wewnątrz ramki.",
        "Drag the points to the corners. Only the framed area will be copied.",
        "Placez les points sur les coins. Seule la zone encadrée sera copiée.",
        "Trascina i punti sugli angoli. Verrà copiata solo l’area nel riquadro.",
    )
    val mm = if (language == AppLanguage.RUSSIAN) "мм" else "mm"
    val width = tr("Ширина", "Breite", "Szerokość", "Width", "Largeur", "Larghezza")
    val height = tr("Высота", "Höhe", "Wysokość", "Height", "Hauteur", "Altezza")
    val scale = tr("Масштаб", "Massstab", "Skala", "Scale", "Échelle", "Scala")
    val swap = tr("Поменять стороны", "Masse tauschen", "Zamień boki", "Swap dimensions", "Inverser", "Scambia")
    val full = tr("Всё фото", "Ganzes Bild", "Całe zdjęcie", "Full photo", "Photo entière", "Foto intera")
    val sheet = tr("По листу", "Blatt", "Arkusz", "Fit sheet", "Feuille", "Foglio")
    val check = tr("Проверить", "Prüfen", "Sprawdź", "Check scale", "Vérifier", "Verifica")
    val invalid = tr("Проверьте углы рамки", "Ecken prüfen", "Sprawdź narożniki", "Check the corners", "Vérifiez les coins", "Controlla gli angoli")
    val failed = tr("Не удалось создать копию", "Kopie fehlgeschlagen", "Nie udało się utworzyć kopii", "Could not create copy", "Échec de la copie", "Copia non riuscita")
    val format = tr(
        "Предмет — 1:1. Для плана введите масштаб фактической распечатки.",
        "Objekt 1:1. Bei Plänen tatsächlichen Druckmassstab eingeben.",
        "Przedmiot 1:1. Dla planu wpisz rzeczywistą skalę wydruku.",
        "Object 1:1. For a plan, enter its actual printed scale.",
        "Objet 1:1. Pour un plan, entrez l’échelle réelle de l’impression.",
        "Oggetto 1:1. Per le planimetrie inserisci la scala di stampa effettiva.",
    )
    val estimate = tr("Высота по EXIF", "Höhe aus EXIF", "Wysokość z EXIF", "Height from EXIF", "Hauteur EXIF", "Altezza EXIF")
    val manual = tr("Ввести высоту", "Höhe eingeben", "Wpisz wysokość", "Enter height", "Saisir la hauteur", "Inserisci altezza")
    val needBoth = tr(
        "Камера не даёт надёжной пропорции. Укажите обе стороны.",
        "Seitenverhältnis unsicher. Beide Masse eingeben.",
        "Brak wiarygodnych proporcji. Podaj oba wymiary.",
        "No reliable aspect from camera data. Enter both dimensions.",
        "Proportions incertaines. Indiquez les deux dimensions.",
        "Proporzioni incerte. Inserisci entrambe le misure.",
    )
    val approximate = tr(
        "Высота оценочная. Для точности введите обе стороны и проверьте другой размер.",
        "Höhe geschätzt. Für Präzision beide Masse angeben und Kontrollmass prüfen.",
        "Wysokość szacowana. Podaj oba wymiary i sprawdź inny odcinek.",
        "Estimated height. For accuracy enter both sides and check another distance.",
        "Hauteur estimée. Saisir les deux dimensions et vérifier une autre cote.",
        "Altezza stimata. Inserisci entrambe le misure e verifica un’altra quota.",
    )
    val create = tr("Создать копию", "Kopie erstellen", "Utwórz kopię", "Create copy", "Créer une copie", "Crea copia")
    val copy = tr("Выровнено", "Entzerrt", "Wyprostowane", "Straightened", "Redressé", "Raddrizzato")
    val verify = tr("Проверить по другому размеру", "Kontrollmass prüfen", "Sprawdź inny wymiar", "Check another distance", "Vérifier une autre cote", "Verifica un’altra quota")
}
