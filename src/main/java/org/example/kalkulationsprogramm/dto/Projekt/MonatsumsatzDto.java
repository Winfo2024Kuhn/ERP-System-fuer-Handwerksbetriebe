package org.example.kalkulationsprogramm.dto.Projekt;

import lombok.Getter;
import lombok.Setter;

/**
 * Ein Monat der Erfolgsanalyse: nur echtes Geld. „Bleibt übrig“ = Umsatz netto − {@link #kundenabzuege}
 * − {@link #lieferantenkosten} − {@link #belegausgaben} − {@link #lohnkosten} − {@link #festeKosten} (rechnet das
 * Frontend). Arbeitsstunden × Stundensatz zählen hier nicht – die stehen in der Nachkalkulation je Projekt.
 */
@Getter
@Setter
public class MonatsumsatzDto {
    private int monat;
    /** Umsatz netto (alle gestellten Rechnungen nach Rechnungsdatum, Gutschrift/Storno mindern) im Vorjahr. */
    private double letztesJahr;
    /** Umsatz netto (alle gestellten Rechnungen nach Rechnungsdatum, Gutschrift/Storno mindern). */
    private double diesesJahr;
    /** Bezahlte Eingangsrechnungen und Gutschriften netto, mit Skonto der gezahlte Betrag. */
    private double lieferantenkosten;
    private double lieferantenkostenVorjahr;
    /**
     * „Kassenbons & Barausgaben“: geprüfte Ausgaben, die nicht als Lieferantenrechnung im Programm stehen
     * ({@code repository.BelegausgabenRepository}), netto, 2 Stellen. Beim Kleinunternehmer mit Umsatzsteuer.
     */
    private double belegausgaben;
    /** Wie {@link #belegausgaben}, für denselben Monat im Vorjahr. */
    private double belegausgabenVorjahr;
    /**
     * Skonto und Nachlässe, die Kunden abgezogen haben, netto nach Monat des Geldeingangs; im Umsatz nicht verrechnet.
     * Ohne stornierte Rechnungen.
     */
    private double kundenabzuege;
    /** Wie {@link #kundenabzuege}, für denselben Monat im Vorjahr. */
    private double kundenabzuegeVorjahr;
    /**
     * Tatsächlich gezahlte Löhne: Brutto aller Lohnabrechnungen des Monats plus Arbeitgeberanteil
     * Sozialversicherung plus BG-Beitrag. Ohne Abrechnung 0. {@code null} für alle, die kein Admin sind.
     */
    private Double lohnkosten;
    /** Wie {@link #lohnkosten}, für denselben Monat im Vorjahr. */
    private Double lohnkostenVorjahr;
    /**
     * Feste Kosten ohne Rechnung (Miete, Versicherungen …), gleichmäßig auf den Monat verteilt
     * ({@code service.festekosten.FesteKostenJeMonat}), 2 Stellen. {@code null} ohne Finanzen-Recht.
     */
    private Double festeKosten;
    /** Wie {@link #festeKosten}, für denselben Monat im Vorjahr. */
    private Double festeKostenVorjahr;
}
