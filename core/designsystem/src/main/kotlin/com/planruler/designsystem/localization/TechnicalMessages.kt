package com.planruler.designsystem.localization

import com.planruler.model.AppLanguage

/**
 * The calculation, project and backup modules report problems in English. This turns a known one into the
 * interface language. An unknown one is null outside English, so a screen shows its own localised heading
 * instead of a foreign sentence.
 */
fun technicalMessage(language: AppLanguage, english: String?): String? {
    if (english.isNullOrBlank()) return null
    if (language == AppLanguage.ENGLISH) return english
    rangeMessage(language, english)?.let { return it }
    return technicalMessages.firstNotNullOfOrNull { (pattern, copy) ->
        pattern.matchEntire(english)?.let { copy.text(language).format(*it.groupValues.drop(1).toTypedArray()) }
    }
}

/** "Angle must be between 15.0 and 90.0" becomes "Угол: 15–90"; the sign needs no translation. */
private fun rangeMessage(language: AppLanguage, english: String): String? {
    val match = rangePattern.matchEntire(english) ?: return null
    val label = technicalLabels[match.groupValues[1]]?.text(language) ?: return null
    val rule = when (match.groupValues[2]) {
        "must be greater than zero" -> "> 0"
        "must not be negative" -> "≥ 0"
        else -> "${match.groupValues[3].removeSuffix(".0")}–${match.groupValues[4].removeSuffix(".0")}"
    }
    return "$label: $rule"
}

private val rangePattern =
    Regex("(.+?) (must be greater than zero|must not be negative|must be between (\\S+) and (\\S+))")

private class TechnicalCopy(
    private val russian: String,
    private val german: String,
    private val polish: String,
    private val french: String,
    private val italian: String,
) {
    fun text(language: AppLanguage): String = when (language) {
        AppLanguage.GERMAN -> german
        AppLanguage.POLISH -> polish
        AppLanguage.FRENCH -> french
        AppLanguage.ITALIAN -> italian
        else -> russian
    }
}

private val technicalLabels = mapOf(
    "Quantity" to TechnicalCopy(
        "Количество",
        "Anzahl",
        "Liczba",
        "Quantité",
        "Quantità",
    ),
    "Angle" to TechnicalCopy(
        "Угол",
        "Winkel",
        "Kąt",
        "Angle",
        "Angolo",
    ),
    "Elbow angle" to TechnicalCopy(
        "Угол отвода",
        "Bogenwinkel",
        "Kąt kolana",
        "Angle du coude",
        "Angolo della curva",
    ),
    "Offset" to TechnicalCopy(
        "Отступ",
        "Versatz",
        "Przesunięcie",
        "Décalage",
        "Sfalsamento",
    ),
    "Second offset" to TechnicalCopy(
        "Второй отступ",
        "Zweiter Versatz",
        "Drugie przesunięcie",
        "Second décalage",
        "Secondo sfalsamento",
    ),
    "Target offset" to TechnicalCopy(
        "Смещение осей H",
        "Achsversatz H",
        "Przesunięcie osi H",
        "Décalage des axes H",
        "Sfalsamento degli assi H",
    ),
    "Target height" to TechnicalCopy(
        "Высота H",
        "Höhe H",
        "Wysokość H",
        "Hauteur H",
        "Altezza H",
    ),
    "Advance" to TechnicalCopy(
        "Продвижение",
        "Längenversatz",
        "Przesunięcie wzdłuż osi",
        "Avance",
        "Avanzamento",
    ),
    "Overall length" to TechnicalCopy(
        "Общая длина",
        "Gesamtlänge",
        "Długość całkowita",
        "Longueur totale",
        "Lunghezza totale",
    ),
    "Overall face-to-face length" to TechnicalCopy(
        "Между фланцами X",
        "Abstand der Flansche X",
        "Odległość między kołnierzami X",
        "Entre faces de brides X",
        "Distanza tra le flange X",
    ),
    "Length" to TechnicalCopy(
        "Длина",
        "Länge",
        "Długość",
        "Longueur",
        "Lunghezza",
    ),
    "True length" to TechnicalCopy(
        "Истинная длина",
        "Wahre Länge",
        "Długość rzeczywista",
        "Longueur réelle",
        "Lunghezza effettiva",
    ),
    "Take-out" to TechnicalCopy(
        "Монтажный размер",
        "Baumass",
        "Wymiar montażowy",
        "Encombrement",
        "Ingombro",
    ),
    "Elbow take-out" to TechnicalCopy(
        "Монтажный размер отвода",
        "Baumass Bogen",
        "Wymiar montażowy kolana",
        "Encombrement du coude",
        "Ingombro della curva",
    ),
    "Weld gap" to TechnicalCopy(
        "Сварочный зазор",
        "Schweissspalt",
        "Szczelina spawalnicza",
        "Jeu de soudage",
        "Gioco di saldatura",
    ),
    "Joint gap" to TechnicalCopy(
        "Зазор",
        "Spalt",
        "Szczelina",
        "Jeu",
        "Gioco",
    ),
    "Saw kerf" to TechnicalCopy(
        "Ширина реза",
        "Schnittfuge",
        "Rzaz",
        "Trait de scie",
        "Spessore lama",
    ),
    "Stock length" to TechnicalCopy(
        "Длина хлыста",
        "Stangenlänge",
        "Długość sztangi",
        "Longueur de barre",
        "Lunghezza della barra",
    ),
    "Minimum pipe cut" to TechnicalCopy(
        "Минимальный отрезок трубы",
        "Kleinster Rohrzuschnitt",
        "Najkrótszy odcinek rury",
        "Coupe de tube minimale",
        "Taglio minimo del tubo",
    ),
    "Outside diameter" to TechnicalCopy(
        "Наружный диаметр",
        "Aussendurchmesser",
        "Średnica zewnętrzna",
        "Diamètre extérieur",
        "Diametro esterno",
    ),
    "Inner diameter" to TechnicalCopy(
        "Внутренний диаметр",
        "Innendurchmesser",
        "Średnica wewnętrzna",
        "Diamètre intérieur",
        "Diametro interno",
    ),
    "Diameter" to TechnicalCopy(
        "Диаметр",
        "Durchmesser",
        "Średnica",
        "Diamètre",
        "Diametro",
    ),
    "Nominal diameter" to TechnicalCopy(
        "Диаметр DN",
        "Nennweite DN",
        "Średnica nominalna DN",
        "Diamètre nominal DN",
        "Diametro nominale DN",
    ),
    "Wall thickness" to TechnicalCopy(
        "Толщина стенки",
        "Wandstärke",
        "Grubość ścianki",
        "Épaisseur de paroi",
        "Spessore della parete",
    ),
    "Centreline radius" to TechnicalCopy(
        "Радиус по оси",
        "Biegeradius in der Achse",
        "Promień w osi",
        "Rayon à l’axe",
        "Raggio in asse",
    ),
    "Material density" to TechnicalCopy(
        "Плотность материала",
        "Materialdichte",
        "Gęstość materiału",
        "Masse volumique du matériau",
        "Densità del materiale",
    ),
    "Density" to TechnicalCopy(
        "Плотность",
        "Dichte",
        "Gęstość",
        "Masse volumique",
        "Densità",
    ),
    "Fluid density" to TechnicalCopy(
        "Плотность жидкости",
        "Dichte der Flüssigkeit",
        "Gęstość cieczy",
        "Masse volumique du fluide",
        "Densità del fluido",
    ),
    "Density at minimum temperature" to TechnicalCopy(
        "Плотность при Tmin",
        "Dichte bei Tmin",
        "Gęstość przy Tmin",
        "Masse volumique à Tmin",
        "Densità a Tmin",
    ),
    "Density at maximum temperature" to TechnicalCopy(
        "Плотность при Tmax",
        "Dichte bei Tmax",
        "Gęstość przy Tmax",
        "Masse volumique à Tmax",
        "Densità a Tmax",
    ),
    "System volume" to TechnicalCopy(
        "Объём системы",
        "Anlagenvolumen",
        "Pojemność instalacji",
        "Volume de l’installation",
        "Volume dell’impianto",
    ),
    "Reserve volume" to TechnicalCopy(
        "Резерв",
        "Wasservorlage",
        "Rezerwa wodna",
        "Réserve d’eau",
        "Riserva d’acqua",
    ),
    "Pre-charge pressure" to TechnicalCopy(
        "Предварительное давление",
        "Vordruck",
        "Ciśnienie wstępne",
        "Pression de gonflage",
        "Pressione di precarica",
    ),
    "Final pressure" to TechnicalCopy(
        "Конечное давление",
        "Enddruck",
        "Ciśnienie końcowe",
        "Pression finale",
        "Pressione finale",
    ),
    "Safety valve pressure" to TechnicalCopy(
        "Давление предохранительного клапана",
        "Ansprechdruck Sicherheitsventil",
        "Ciśnienie zaworu bezpieczeństwa",
        "Pression de la soupape de sécurité",
        "Pressione della valvola di sicurezza",
    ),
    "Power" to TechnicalCopy(
        "Тепловая мощность",
        "Wärmeleistung",
        "Moc cieplna",
        "Puissance thermique",
        "Potenza termica",
    ),
    "Temperature difference" to TechnicalCopy(
        "Перепад температуры",
        "Temperaturdifferenz",
        "Różnica temperatur",
        "Différence de température",
        "Differenza di temperatura",
    ),
    "Specific heat" to TechnicalCopy(
        "Теплоёмкость",
        "Spezifische Wärmekapazität",
        "Ciepło właściwe",
        "Chaleur massique",
        "Calore specifico",
    ),
    "Dynamic viscosity" to TechnicalCopy(
        "Динамическая вязкость",
        "Dynamische Viskosität",
        "Lepkość dynamiczna",
        "Viscosité dynamique",
        "Viscosità dinamica",
    ),
    "Roughness" to TechnicalCopy(
        "Шероховатость",
        "Rauheit",
        "Chropowatość",
        "Rugosité",
        "Rugosità",
    ),
    "Local resistance coefficient" to TechnicalCopy(
        "Сумма ζ",
        "Summe ζ",
        "Suma ζ",
        "Somme ζ",
        "Somma ζ",
    ),
)

private val technicalMessages = listOf(
    Regex("Pipe DN (\\S+) is not available in the installation series") to TechnicalCopy(
        "Трубы DN %s нет в каталоге",
        "Rohr DN %s ist nicht im Katalog",
        "Rury DN %s nie ma w katalogu",
        "Le tube DN %s n’est pas au catalogue",
        "Il tubo DN %s non è a catalogo",
    ),
    Regex("Elbow DN (\\S+) is not available") to TechnicalCopy(
        "Отвода DN %s нет в каталоге",
        "Bogen DN %s ist nicht im Katalog",
        "Kolana DN %s nie ma w katalogu",
        "Le coude DN %s n’est pas au catalogue",
        "La curva DN %s non è a catalogo",
    ),
    Regex("Type 11 flange DN (\\S+) PN (\\S+) is not available") to TechnicalCopy(
        "Фланца типа 11 DN %s PN %s нет в каталоге",
        "Flansch Typ 11 DN %s PN %s ist nicht im Katalog",
        "Kołnierza typu 11 DN %s PN %s nie ma w katalogu",
        "La bride type 11 DN %s PN %s n’est pas au catalogue",
        "La flangia tipo 11 DN %s PN %s non è a catalogo",
    ),
    Regex("Target offset is too small for the selected DN, angle and weld gaps") to TechnicalCopy(
        "Смещение H слишком мало для выбранных DN, угла и зазоров",
        "Versatz H ist für DN, Winkel und Schweissspalte zu klein",
        "Przesunięcie H jest za małe dla wybranego DN, kąta i szczelin",
        "Le décalage H est trop petit pour le DN, l’angle et les jeux choisis",
        "Lo sfalsamento H è troppo piccolo per DN, angolo e giochi scelti",
    ),
    Regex("Target offset is too small: the sloped pipe P2 would be shorter than the minimum cut of (\\S+) mm") to TechnicalCopy(
        "Смещение H слишком мало: труба P2 будет короче минимального отрезка %s мм",
        "Versatz H ist zu klein: Rohr P2 wäre kürzer als der Mindestzuschnitt von %s mm",
        "Przesunięcie H jest za małe: rura P2 byłaby krótsza niż najkrótszy odcinek %s mm",
        "Le décalage H est trop petit : le tube P2 serait plus court que la coupe minimale de %s mm",
        "Lo sfalsamento H è troppo piccolo: il tubo P2 sarebbe più corto del taglio minimo di %s mm",
    ),
    Regex("Overall face-to-face length is too small for the flanges and elbows") to TechnicalCopy(
        "Расстояние X между фланцами слишком мало для фланцев и отводов",
        "Abstand X zwischen den Flanschen ist für Flansche und Bögen zu klein",
        "Odległość X między kołnierzami jest za mała dla kołnierzy i kolan",
        "La distance X entre brides est trop petite pour les brides et les coudes",
        "La distanza X tra le flange è troppo piccola per flange e curve",
    ),
    Regex("Straight tail pipe cuts must be positive") to TechnicalCopy(
        "Для прямых труб P1 и P3 не осталось места",
        "Für die geraden Rohre P1 und P3 bleibt kein Platz",
        "Nie ma miejsca na proste rury P1 i P3",
        "Il ne reste pas de place pour les tubes droits P1 et P3",
        "Non resta spazio per i tubi diritti P1 e P3",
    ),
    Regex("Straight tail pipe cuts P1 and P3 must each be at least the minimum cut of (\\S+) mm") to TechnicalCopy(
        "Трубы P1 и P3 должны быть не короче %s мм",
        "Die Rohre P1 und P3 müssen je mindestens %s mm lang sein",
        "Rury P1 i P3 muszą mieć co najmniej %s mm",
        "Les tubes P1 et P3 doivent mesurer au moins %s mm chacun",
        "I tubi P1 e P3 devono misurare almeno %s mm ciascuno",
    ),
    Regex("Inlet pipe cut must be a finite length") to TechnicalCopy(
        "Проверьте длину трубы P1",
        "Länge von Rohr P1 prüfen",
        "Sprawdź długość rury P1",
        "Vérifier la longueur du tube P1",
        "Controlla la lunghezza del tubo P1",
    ),
    Regex("A pipe cut is longer than the selected stock bar") to TechnicalCopy(
        "Отрезок трубы длиннее выбранного хлыста",
        "Ein Rohrzuschnitt ist länger als die gewählte Stange",
        "Odcinek rury jest dłuższy niż wybrana sztanga",
        "Une coupe de tube est plus longue que la barre choisie",
        "Un taglio di tubo è più lungo della barra scelta",
    ),
    Regex("Selected stock length is shorter than one insert including saw kerf") to TechnicalCopy(
        "Хлыст короче одной вставки с учётом реза",
        "Die Stange ist kürzer als ein Passstück samt Schnittfuge",
        "Sztanga jest krótsza niż jedna wstawka z rzazem",
        "La barre est plus courte qu’une manchette, trait de scie compris",
        "La barra è più corta di un tronchetto, taglio compreso",
    ),
    Regex("Cut length is not positive after deductions") to TechnicalCopy(
        "После вычетов на трубу не остаётся длины",
        "Nach den Abzügen bleibt keine Rohrlänge übrig",
        "Po odliczeniach nie zostaje długość rury",
        "Après déductions, il ne reste plus de longueur de tube",
        "Dopo le detrazioni non resta lunghezza di tubo",
    ),
    Regex("Offset is too small for the selected elbows") to TechnicalCopy(
        "Отступ слишком мал для выбранных отводов",
        "Der Versatz ist für die gewählten Bögen zu klein",
        "Odsadzka jest za mała dla wybranych kolan",
        "Le décalage est trop petit pour les coudes choisis",
        "Lo sfalsamento è troppo piccolo per le curve scelte",
    ),
    Regex("Target height is too small for the selected elbows and weld gaps") to TechnicalCopy(
        "Высота H слишком мала для выбранных отводов и зазоров",
        "Höhe H ist für die gewählten Bögen und Schweissspalte zu klein",
        "Wysokość H jest za mała dla wybranych kolan i szczelin",
        "La hauteur H est trop petite pour les coudes et les jeux choisis",
        "L’altezza H è troppo piccola per le curve e i giochi scelti",
    ),
    Regex("Quantity must be positive") to TechnicalCopy(
        "Количество должно быть больше нуля",
        "Die Anzahl muss grösser als null sein",
        "Liczba musi być większa od zera",
        "La quantité doit être supérieure à zéro",
        "La quantità deve essere maggiore di zero",
    ),
    Regex("Quantity must be a positive whole number") to TechnicalCopy(
        "Количество должно быть целым числом больше нуля",
        "Die Anzahl muss eine ganze Zahl grösser als null sein",
        "Liczba musi być całkowita i większa od zera",
        "La quantité doit être un nombre entier supérieur à zéro",
        "La quantità deve essere un numero intero maggiore di zero",
    ),
    Regex("Invalid number") to TechnicalCopy(
        "Неверное число",
        "Ungültige Zahl",
        "Nieprawidłowa liczba",
        "Nombre non valide",
        "Numero non valido",
    ),
    Regex("Wall thickness is incompatible with outside diameter") to TechnicalCopy(
        "Толщина стенки не подходит к наружному диаметру",
        "Wandstärke passt nicht zum Aussendurchmesser",
        "Grubość ścianki nie pasuje do średnicy zewnętrznej",
        "L’épaisseur de paroi ne correspond pas au diamètre extérieur",
        "Lo spessore della parete non è compatibile con il diametro esterno",
    ),
    Regex("Density at maximum temperature must be lower than initial density") to TechnicalCopy(
        "Плотность при Tmax должна быть меньше, чем при Tmin",
        "Die Dichte bei Tmax muss kleiner sein als bei Tmin",
        "Gęstość przy Tmax musi być mniejsza niż przy Tmin",
        "La masse volumique à Tmax doit être inférieure à celle à Tmin",
        "La densità a Tmax deve essere inferiore a quella a Tmin",
    ),
    Regex("Final pressure must exceed pre-charge pressure") to TechnicalCopy(
        "Конечное давление должно быть выше предварительного",
        "Der Enddruck muss über dem Vordruck liegen",
        "Ciśnienie końcowe musi być wyższe niż wstępne",
        "La pression finale doit dépasser la pression de gonflage",
        "La pressione finale deve superare la precarica",
    ),
    Regex("Final pressure must be below safety-valve pressure") to TechnicalCopy(
        "Конечное давление должно быть ниже давления предохранительного клапана",
        "Der Enddruck muss unter dem Ansprechdruck des Sicherheitsventils liegen",
        "Ciśnienie końcowe musi być niższe niż ciśnienie zaworu bezpieczeństwa",
        "La pression finale doit rester inférieure à celle de la soupape de sécurité",
        "La pressione finale deve essere inferiore a quella della valvola di sicurezza",
    ),
    Regex("Project or installation job was not found") to TechnicalCopy(
        "Проект или монтажный узел не найден",
        "Projekt oder Baugruppe nicht gefunden",
        "Nie znaleziono projektu lub zespołu montażowego",
        "Projet ou ensemble de montage introuvable",
        "Progetto o assieme di montaggio non trovato",
    ),
    Regex("Project file is damaged") to TechnicalCopy(
        "Файл проекта повреждён",
        "Die Projektdatei ist beschädigt",
        "Plik projektu jest uszkodzony",
        "Le fichier du projet est endommagé",
        "Il file del progetto è danneggiato",
    ),
    Regex("The item already exists") to TechnicalCopy(
        "Такой объект уже существует",
        "Das Element ist bereits vorhanden",
        "Taki element już istnieje",
        "Cet élément existe déjà",
        "L’elemento esiste già",
    ),
    Regex("Backup password must contain at least eight characters") to TechnicalCopy(
        "Пароль должен содержать не меньше 8 символов",
        "Das Passwort muss mindestens 8 Zeichen haben",
        "Hasło musi mieć co najmniej 8 znaków",
        "Le mot de passe doit contenir au moins 8 caractères",
        "La password deve contenere almeno 8 caratteri",
    ),
    Regex("Wrong password or damaged backup") to TechnicalCopy(
        "Неверный пароль или повреждённая резервная копия",
        "Falsches Passwort oder beschädigte Sicherung",
        "Błędne hasło lub uszkodzona kopia zapasowa",
        "Mot de passe incorrect ou sauvegarde endommagée",
        "Password errata o backup danneggiato",
    ),
    Regex("This is not a PlanRuler backup") to TechnicalCopy(
        "Это не резервная копия PlanRuler",
        "Das ist keine PlanRuler-Sicherung",
        "To nie jest kopia zapasowa PlanRuler",
        "Ce fichier n’est pas une sauvegarde PlanRuler",
        "Questo non è un backup di PlanRuler",
    ),
    Regex("Unsupported or unsafe PlanRuler backup format") to TechnicalCopy(
        "Формат резервной копии не поддерживается",
        "Das Format der Sicherung wird nicht unterstützt",
        "Format kopii zapasowej nie jest obsługiwany",
        "Le format de la sauvegarde n’est pas pris en charge",
        "Il formato del backup non è supportato",
    ),
    Regex("Unsupported backup data version (\\S+)") to TechnicalCopy(
        "Резервная копия создана в другой версии приложения",
        "Die Sicherung stammt aus einer anderen App-Version",
        "Kopia zapasowa pochodzi z innej wersji aplikacji",
        "La sauvegarde provient d’une autre version de l’application",
        "Il backup proviene da un’altra versione dell’app",
    ),
    Regex("Backup integrity check failed") to TechnicalCopy(
        "Резервная копия повреждена",
        "Die Sicherung ist beschädigt",
        "Kopia zapasowa jest uszkodzona",
        "La sauvegarde est endommagée",
        "Il backup è danneggiato",
    ),
    Regex("Backup payload is damaged") to TechnicalCopy(
        "Резервная копия повреждена",
        "Die Sicherung ist beschädigt",
        "Kopia zapasowa jest uszkodzona",
        "La sauvegarde est endommagée",
        "Il backup è danneggiato",
    ),
    Regex("Backup contains invalid binary data") to TechnicalCopy(
        "Резервная копия повреждена",
        "Die Sicherung ist beschädigt",
        "Kopia zapasowa jest uszkodzona",
        "La sauvegarde est endommagée",
        "Il backup è danneggiato",
    ),
    Regex("Cannot open backup(?: destination)?") to TechnicalCopy(
        "Не удалось открыть файл резервной копии",
        "Die Sicherungsdatei konnte nicht geöffnet werden",
        "Nie udało się otworzyć pliku kopii zapasowej",
        "Impossible d’ouvrir le fichier de sauvegarde",
        "Impossibile aprire il file di backup",
    ),
)
