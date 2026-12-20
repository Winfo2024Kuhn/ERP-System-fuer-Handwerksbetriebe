package org.example.kalkulationsprogramm.dto.offeneposten;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Vorschau der Sammelüberweisung: alle ausgewählten, sichtbaren Rechnungen mit Betrag zum
 * Ausführungsdatum und Sperrgrund. {@code anzahl}/{@code summe} zählen nur Posten ohne Sperrgrund.
 */
public record SammelueberweisungVorschauDto(List<Posten> posten, int anzahl, BigDecimal summe,
        String auftraggeberName, String auftraggeberIban, String auftraggeberFehler) {

    /**
     * @param betrag Betrag zum Ausführungsdatum (mit Skonto, wenn es bis zur Skontofrist ausgeführt wird)
     * @param skontoBetrag Betrag mit Skonto unabhängig von der Frist, {@code null} ohne Skonto
     * @param iban/kontoinhaber Empfängerkonto, nur ohne Sperrgrund gesetzt
     */
    public record Posten(Long id, String lieferantName, String dokumentNummer, BigDecimal betrag,
            boolean mitSkonto, String iban, String kontoinhaber, String verwendungszweck, String sperrgrund,
            BigDecimal betragBrutto, BigDecimal skontoBetrag, BigDecimal skontoProzent, LocalDate skontoFrist) {
    }
}
