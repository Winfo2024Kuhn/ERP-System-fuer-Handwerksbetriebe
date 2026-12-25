package org.example.kalkulationsprogramm.dto.Projekt;

import lombok.Getter;
import lombok.Setter;

/**
 * Ein Kunde in der Top-Liste der Erfolgsanalyse. Umsatz = gestellte Rechnungen netto; Rechnungen
 * laufender Projekte bleiben außen vor, Rechnungen ohne Projekt zählen mit.
 */
@Getter
@Setter
public class TopKundeDto {
    private String kundenName;
    private Long kundenId;
    /** Summe der gestellten Rechnungen netto (Gutschriften und Stornos mindern). */
    private double umsatzNetto;
    private long projektAnzahl;
    /**
     * Summe der Projektergebnisse laut Nachkalkulation, dieselbe Zahl wie auf der Projektseite:
     * Auftragspreis netto minus Stunden × Stundensatz minus Material (Handeinträge, Lagerware,
     * zugeordnete Lieferantenrechnungen). Kalkulatorisch, kein abgeflossenes Geld.
     */
    private double ergebnisNachkalkulation;
}
