package com.planruler.designsystem.component

import com.planruler.model.AppLanguage
import com.planruler.model.Fitting
import com.planruler.model.FittingKind

internal class FittingCopy(val language: AppLanguage) {
    val sizes = PipeSizeCopy(language)
    private fun t(ru: String, de: String, pl: String, en: String, fr: String, it: String) = when (language) {
        AppLanguage.RUSSIAN -> ru
        AppLanguage.GERMAN -> de
        AppLanguage.POLISH -> pl
        AppLanguage.ENGLISH -> en
        AppLanguage.FRENCH -> fr
        AppLanguage.ITALIAN -> it
    }

    val pipes = t("Трубы", "Rohre", "Rury", "Pipes", "Tubes", "Tubi")
    val fittings = t("Фитинги", "Fittings", "Kształtki", "Fittings", "Raccords", "Raccordi")
    val pickFitting = t("Выберите фитинг", "Fitting wählen", "Wybierz kształtkę", "Choose a fitting", "Choisir un raccord", "Scegli un raccordo")
    val isometry = t("Изометрия", "Isometrie", "Izometria", "Isometric", "Isométrie", "Isometria")
    val pick = t("Выбрать", "Wählen", "Wybierz", "Select", "Choisir", "Scegli")
    val saved = t("Избранное", "Favoriten", "Ulubione", "Favourites", "Favoris", "Preferiti")
    val save = t("В избранное", "Als Favorit speichern", "Dodaj do ulubionych", "Add to favourites", "Ajouter aux favoris", "Aggiungi ai preferiti")
    val unsave = t("Убрать из избранного", "Aus Favoriten entfernen", "Usuń z ulubionych", "Remove favourite", "Retirer des favoris", "Rimuovi dai preferiti")
    val emptySaved = t("Нажмите ☆ у нужной детали", "Mit ☆ Fittings merken", "Oznacz kształtkę ☆", "Tap ☆ to save a fitting", "Touchez ☆ pour enregistrer", "Tocca ☆ per salvare")
    val reset = t("Сбросить", "Zurücksetzen", "Wyczyść", "Reset", "Réinitialiser", "Azzera")
    val system = t("Система", "System", "System", "System", "Système", "Sistema")
    val angle = t("Угол", "Winkel", "Kąt", "Angle", "Angle", "Angolo")
    val dimensions = t("Размеры", "Masse", "Wymiary", "Dimensions", "Cotes", "Quote")
    val source = t("У производителя", "Beim Hersteller", "U producenta", "Manufacturer", "Fabricant", "Produttore")
    val copy = t("Копировать", "Kopieren", "Kopiuj", "Copy", "Copier", "Copia")
    val copied = t("Скопировано", "Kopiert", "Skopiowano", "Copied", "Copié", "Copiato")
    val noBrowser = t("Нет браузера для ссылки", "Kein Browser verfügbar", "Brak przeglądarki", "No browser available", "Aucun navigateur", "Browser non disponibile")
    val schematic = t("Схема без масштаба", "Skizze ohne Massstab", "Schemat bez skali", "Not to scale", "Schéma hors échelle", "Schema non in scala")
    val search = t("Артикул, система, Ø или Z", "Art.-Nr., System, Ø oder Z", "Nr art., system, Ø lub Z", "Article, system, Ø or Z", "Réf., système, Ø ou Z", "Codice, sistema, Ø o Z")
    val noResults = t("Нет подходящих деталей", "Keine passenden Fittings", "Brak pasujących kształtek", "No matching fittings", "Aucun raccord trouvé", "Nessun raccordo trovato")
    val back = t("Назад", "Zurück", "Wstecz", "Back", "Retour", "Indietro")
    val length = t("Длина", "Länge", "Długość", "Length", "Longueur", "Lunghezza")
    val height = t("Высота", "Höhe", "Wysokość", "Height", "Hauteur", "Altezza")
    val width = t("Ширина", "Breite", "Szerokość", "Width", "Largeur", "Larghezza")
    val branch = t("Ответвление", "Abgang", "Odgałęzienie", "Branch", "Branche", "Derivazione")
    val path = t("По проходу", "Durchgang", "Przelot", "Through run", "Passage", "Passaggio")
    val shoulder = t("Плечо до края", "Schenkellänge", "Długość ramienia", "Leg to end face", "Longueur de branche", "Lunghezza del braccio")
    val spigot = t("Вставной конец", "Einsteckende", "Króciec", "Spigot end", "Bout mâle", "Codolo")
    val side = t("Сбоку", "Seite", "Z boku", "Side", "Profil", "Lato")
    val front = t("Спереди", "Vorne", "Z przodu", "Front", "Face", "Fronte")
    val thickness = t("Толщина", "Dicke", "Grubość", "Thickness", "Épaisseur", "Spessore")
    val collar = t("Бурт", "Bund", "Tuleja", "Stub end", "Collet", "Collare")
    val dnSource = t("Источник DN", "Quelle DN", "Źródło DN", "DN source", "Source DN", "Fonte DN")
    val flangeWidth = t("Ширина по фланцу", "Flansch-Ø", "Średnica kołnierza", "Flange diameter", "Ø de bride", "Ø flangia")
    val boltCircle = t("Ø окружности отверстий", "Lochkreis-Ø", "Ø rozstawu otworów", "Bolt circle Ø", "Ø de perçage", "Ø interasse fori")
    val holes = t("Отверстия", "Bohrungen", "Otwory", "Holes", "Perçages", "Fori")
    val shortening = t("Макс. укорочение", "Max. Kürzung", "Maks. skrócenie", "Max. shortening", "Coupe max.", "Taglio max.")
    val notListed = t("Нет в таблице", "Keine Angabe", "Brak danych", "Not listed", "Non indiqué", "Non indicato")
    val outside = t("Наружный Ø", "Aussen-Ø", "Ø zewn.", "Outside Ø", "Ø extérieur", "Ø esterno")
    val elbowZ = t("Z от пересечения осей до торца вставленной трубы.", "Z vom Achsenschnittpunkt bis zum eingeschobenen Rohrende.",
        "Z od przecięcia osi do końca wsuniętej rury.", "Z from the intersection of axes to the inserted pipe end.",
        "Z de l’intersection des axes au bout du tube inséré.", "Z dall’incrocio degli assi all’estremità del tubo inserito.")
    fun kind(value: FittingKind?) = when (value) {
        null -> t("Все", "Alle", "Wszystkie", "All", "Tous", "Tutti")
        FittingKind.ELBOW -> t("Отвод", "Bogen", "Kolano", "Elbow", "Coude", "Curva")
        FittingKind.REDUCER -> t("Переход", "Reduktion", "Redukcja", "Reducer", "Réduction", "Riduzione")
        FittingKind.TEE -> t("Тройник", "T-Stück", "Trójnik", "Tee", "Té", "Raccordo a T")
        FittingKind.FLANGE -> t("Фланец", "Flansch", "Kołnierz", "Flange", "Bride", "Flangia")
        FittingKind.COUPLING -> t("Муфта", "Muffe", "Mufa", "Coupling", "Manchon", "Manicotto")
    }
    fun series(f: Fitting): String = when (f.family) {
        "mapress" -> "Mapress " + when (f.variant) {
            "Edelstahl 1.4401" -> "1.4401"
            "C-Stahl aussen verzinkt" -> "C-Stahl"
            else -> f.variant
        }
        "optipress" -> "Optipress " + f.variant.substringBefore(' ')
        "optiflex" -> "Optiflex " + sizes.variant(f.variant)
        "silent-db20" -> "Silent-db20"
        "geberit-pe" -> "PE-HD"
        else -> sizes.variant(f.variant)
    }
    fun diameter(row: Fitting) = if (row.diameters.isEmpty()) "DN " + row.nominalSizes.joinToString("/") else "Ø " + (if (row.kind == FittingKind.TEE || row.diameters.distinct().size > 1)
        row.diameters else row.diameters.take(1)).joinToString(" × ") { sizes.number(it) }
    fun name(row: Fitting) = if (row.endType == "STUB" || row.endType == "COLLAR") collar
        else kind(row.kind) + (row.angle?.let { " " + sizes.number(it) + "°" } ?: "")
    fun connection(row: Fitting) = listOfNotNull(
        when (row.endType) {
            "SPIGOT" -> spigot
            "BLIND" -> t("Глухой", "Blindflansch", "Zaślepiający", "Blind flange", "Bride pleine", "Cieca")
            "LOOSE" -> t("Свободный", "Losflansch", "Luźny", "Loose flange", "Bride libre", "Libera")
            "UNION" -> t("Разъёмная", "Verschraubung", "Śrubunek", "Union", "Union", "Bocchettone")
            else -> null
        }, row.thread, row.nominalSizes.takeIf { it.isNotEmpty() && row.diameters.isNotEmpty() }?.let { "DN " + it.joinToString("/") },
        row.pressure?.let { "PN $it" }
    ).joinToString(" · ")
    fun symbol(key: String, row: Fitting): String = when {
        key.startsWith("Z") && row.kind == FittingKind.TEE && "Z1" in row.dimensions -> {
            val port = key.removePrefix("Z").toIntOrNull() ?: 0
            val index = port - if ("Z3" in row.dimensions) 1 else 0
            val label = if (index == 1) branch else path
            label + " · Ø" + sizes.number(row.diameters[index])
        }
        key.startsWith("Z") -> t("Размер Z", "Z-Mass", "Wymiar Z", "Z dimension", "Cote Z", "Quota Z")
        key == "L" && row.kind == FittingKind.TEE -> path
        key == "L1" && row.kind == FittingKind.TEE && "L2" !in row.dimensions -> branch
        key == "L2" && row.kind == FittingKind.TEE && row.family == "optipress" -> branch
        key == "S" || key == "S1" -> t("Под ключ", "Schlüsselweite", "Rozmiar klucza", "Across flats", "Sur plats", "Chiave")
        key == "D" && row.endType == "STUB" -> outside
        key == "D1" && row.endType == "STUB" || key == "D" && row.endType == "COLLAR" -> "Ø " + collar
        key == "da" -> outside
        key == "H1" && row.kind == FittingKind.FLANGE -> thickness
        key.startsWith("h") -> t("Частичная высота", "Teilhöhe", "Wysokość częściowa", "Partial height", "Hauteur partielle", "Altezza parziale")
        key.startsWith("l") -> t("Частичная длина", "Teillänge", "Długość częściowa", "Partial length", "Longueur partielle", "Lunghezza parziale")
        key == "L" && row.kind == FittingKind.ELBOW -> shoulder
        key.startsWith("L") -> length
        key == "H" || key == "H1" -> height
        key == "B" -> width
        key == "D" && row.kind == FittingKind.FLANGE -> flangeWidth
        key == "k" || key == "K" && row.kind == FittingKind.FLANGE && row.endType != "COLLAR" -> boltCircle
        key.startsWith("K") -> shortening
        key == "di" -> "Øi"
        key == "m" -> holes + " Ø"
        else -> dimensions
    }
}
