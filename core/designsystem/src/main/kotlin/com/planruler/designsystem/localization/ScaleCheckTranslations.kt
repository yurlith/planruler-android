package com.planruler.designsystem.localization

// Sheet size and known-dimension check in the calibration sheet (feature/workspace).

internal val scaleCheckGermanUi: Map<String, String> = mapOf(
    "The drawing's ratio holds only when the PDF keeps the original sheet size. A 1:50 A1 drawing saved on A3 is really about 1:100 — check with a known dimension." to
        "Der Maßstab der Zeichnung gilt nur, wenn das PDF das ursprüngliche Blattformat behält. Eine 1:50-Zeichnung auf A1, als A3 gespeichert, hat in Wirklichkeit etwa 1:100 — mit einem bekannten Maß prüfen.",
    "Correct the scale from this dimension" to "Maßstab nach diesem Maß korrigieren",
)

internal val scaleCheckPolishUi: Map<String, String> = mapOf(
    "The drawing's ratio holds only when the PDF keeps the original sheet size. A 1:50 A1 drawing saved on A3 is really about 1:100 — check with a known dimension." to
        "Skala z rysunku jest prawdziwa tylko wtedy, gdy PDF zachowuje pierwotny format arkusza. Rysunek 1:50 na A1 zapisany na A3 ma w rzeczywistości około 1:100 — sprawdź znanym wymiarem.",
    "Correct the scale from this dimension" to "Popraw skalę według tego wymiaru",
)

internal val scaleCheckFrenchUi: Map<String, String> = mapOf(
    "The drawing's ratio holds only when the PDF keeps the original sheet size. A 1:50 A1 drawing saved on A3 is really about 1:100 — check with a known dimension." to
        "L'échelle du dessin n'est juste que si le PDF garde le format de feuille d'origine. Un dessin 1:50 en A1 enregistré en A3 est en réalité à environ 1:100 — vérifiez avec une cote connue.",
    "Correct the scale from this dimension" to "Corriger l'échelle d'après cette cote",
)

internal val scaleCheckItalianUi: Map<String, String> = mapOf(
    "The drawing's ratio holds only when the PDF keeps the original sheet size. A 1:50 A1 drawing saved on A3 is really about 1:100 — check with a known dimension." to
        "La scala del disegno vale solo se il PDF mantiene il formato originale del foglio. Un disegno 1:50 in A1 salvato in A3 è in realtà circa 1:100 — verifica con una quota nota.",
    "Correct the scale from this dimension" to "Correggi la scala con questa quota",
)
