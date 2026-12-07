package org.example.kalkulationsprogramm.service.erechnung;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Der Inhalt einer E-Rechnung, so wie die Lesefassung ihn zeigt – unabhängig davon, ob die XML
 * als CII oder als UBL kam. Nur zum Anzeigen: Geschäftsdaten für die Buchhaltung liest weiterhin
 * {@code DokumentAnalyseService}. Fehlende Angaben sind {@code null} bzw. leere Listen.
 */
record ERechnungInhalt(
        String art,
        String nummer,
        LocalDate datum,
        LocalDate faellig,
        LocalDate lieferdatum,
        String leistungszeitraum,
        String waehrung,
        Partei verkaeufer,
        Partei kaeufer,
        Partei lieferort,
        List<Angabe> bezuege,
        List<String> hinweise,
        List<Position> positionen,
        List<ZuAbschlag> zuAbschlaege,
        Summen summen,
        List<Steuer> steuern,
        Zahlung zahlung) {

    /** Eine beschriftete Angabe, z. B. „Bestellnummer“ → „B-4711“. */
    record Angabe(String name, String wert) {
    }

    /** Verkäufer, Käufer oder Lieferort. */
    record Partei(String name, String zusatz, List<String> anschrift, String ustId, String steuernummer,
            String kennung, String ansprechpartner, String telefon, String email) {
    }

    /**
     * @param details kleine Zusatzzeilen unter der Bezeichnung (Artikelnummer, Eigenschaften, Rabatt …)
     */
    record Position(String nr, String bezeichnung, String beschreibung, List<String> details, BigDecimal menge,
            String einheit, BigDecimal einzelpreis, BigDecimal preisBasisMenge, BigDecimal gesamt,
            BigDecimal ustSatz) {
    }

    /** Zu- oder Abschlag auf die ganze Rechnung. */
    record ZuAbschlag(boolean zuschlag, String grund, BigDecimal betrag) {
    }

    record Summen(BigDecimal positionen, BigDecimal abschlaege, BigDecimal zuschlaege, BigDecimal netto,
            BigDecimal steuer, BigDecimal brutto, BigDecimal vorauszahlung, BigDecimal rundung,
            BigDecimal zahlbetrag) {
    }

    record Steuer(String kategorie, BigDecimal satz, BigDecimal basis, BigDecimal betrag, String befreiungsgrund) {
    }

    record Zahlung(String art, List<String> bedingungen, String kontoinhaber, String iban, String bic,
            String verwendungszweck, String mandat, String glaeubigerId, String abbuchungskonto) {
    }
}
