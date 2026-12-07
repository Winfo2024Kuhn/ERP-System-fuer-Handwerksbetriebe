package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Vorschlag der KI für „Sammel-PDF zuordnen“: alle Lohnabrechnungen einer Sammel-PDF mit Seiten und
 * Bruttolohn. Gespeichert wird dabei nichts.
 *
 * @param kiVerfuegbar {@code false}, wenn für „Lohnabrechnungen auslesen“ keine KI eingerichtet ist
 * @param seitenGesamt Seitenzahl der PDF
 * @param monat        Abrechnungsmonat aus der PDF, sonst aus der Anfrage, sonst {@code null}
 * @param jahr         wie {@code monat}
 * @param hinweis      Satz für den Nutzer oder {@code null}
 * @param zuordnungen  sortiert nach erster Seite; leer ohne KI oder bei KI-Fehlern
 */
public record LohnSammelVorschlagDto(
        boolean kiVerfuegbar,
        int seitenGesamt,
        Integer monat,
        Integer jahr,
        String hinweis,
        List<Zuordnung> zuordnungen) {

    /**
     * Eine Abrechnung der Sammel-PDF.
     *
     * @param mitarbeiterId  zugeordneter aktiver Mitarbeiter oder {@code null}, wenn der Name nicht eindeutig passt
     * @param gefundenerName Name, wie er in der PDF steht
     * @param seiten         Seiten wie {@code "2-3"} oder {@code null}, wenn die KI keine brauchbaren lieferte
     * @param bruttolohn     gelesener Bruttolohn oder {@code null}
     * @param schonVorhanden gibt es im Monat bei diesem Mitarbeiter schon eine Abrechnung mit Bruttolohn?
     */
    public record Zuordnung(
            Long mitarbeiterId,
            String gefundenerName,
            String seiten,
            BigDecimal bruttolohn,
            boolean schonVorhanden) {
    }
}
