package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;

/**
 * Vorschlag der KI für „Lohnabrechnung nachtragen“ aus einer (Sammel-)PDF. Gespeichert wird dabei
 * nichts; der Nutzer übernimmt oder ändert die Werte und speichert danach selbst.
 *
 * @param kiVerfuegbar   {@code false}, wenn für „Lohnabrechnungen auslesen“ keine KI eingerichtet ist
 * @param seitenGesamt   Seitenzahl der PDF
 * @param seiten         Seiten der gesuchten Person wie {@code "3-4"}; {@code null}, wenn nicht gefunden
 * @param bruttolohn     gelesener Bruttolohn (zwei Nachkommastellen) oder {@code null}
 * @param monat          gelesener Monat 1–12 oder {@code null}
 * @param jahr           gelesenes Jahr oder {@code null}
 * @param gefundenerName Name, wie er in der PDF steht, oder {@code null}
 * @param hinweis        Satz für den Nutzer oder {@code null}
 */
public record LohnabrechnungVorschlagDto(
        boolean kiVerfuegbar,
        int seitenGesamt,
        String seiten,
        BigDecimal bruttolohn,
        Integer monat,
        Integer jahr,
        String gefundenerName,
        String hinweis) {
}
