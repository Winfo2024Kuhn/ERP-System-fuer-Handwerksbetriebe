package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.service.KassenbuchGesperrtException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Was an einem festgeschriebenen Beleg noch geändert werden darf: nur die Kontierung (Sachkonto, Lieferant,
 * Notiz). Sie ändert weder Betrag noch Kassenbestand, wird protokolliert und muss auch nach dem Abschluss
 * korrigierbar bleiben – sonst kostete jeder Kontierungsfehler zwei Zeilen im Kassenbuch. Alles, was im Kassenbuch
 * steht, ist gesperrt: Wer daran etwas ändern will, storniert und bucht neu.
 */
final class FestgeschriebenerBeleg {

    private FestgeschriebenerBeleg() {
    }

    /**
     * @throws KassenbuchGesperrtException mit allen gesperrten Feldern, die die Anfrage ändern würde (HTTP 409)
     */
    static void pruefeNurKontierungGeaendert(Beleg beleg, BelegDto.UpdateRequest req) {
        List<String> gesperrt = new ArrayList<>();
        if (req.getBelegDatum() != null && !req.getBelegDatum().equals(beleg.getBelegDatum())) {
            gesperrt.add("Datum");
        }
        if (betragWeichtAb(req.getBetragBrutto(), beleg.getBetragBrutto())) {
            gesperrt.add("Brutto-Betrag");
        }
        if (betragWeichtAb(req.getBetragNetto(), beleg.getBetragNetto())) {
            gesperrt.add("Netto-Betrag");
        }
        if (betragWeichtAb(req.getMwstSatz(), beleg.getMwstSatz())) {
            gesperrt.add("MwSt-Satz");
        }
        // Mit Zahlungsart zählt die gesendete Kategorie nicht (Zahlungsregeln), dann entscheidet deren Vergleich.
        if (!Zahlungsregeln.zahlungsartEntscheidet(req) && textWeichtAb(req.getBelegKategorie(),
                beleg.getBelegKategorie() != null ? beleg.getBelegKategorie().name() : null)) {
            gesperrt.add("Art der Buchung");
        }
        if (Zahlungsregeln.zahlungsartEntscheidet(req)
                && textWeichtAb(req.getZahlungsart(), beleg.getZahlungsart())) {
            gesperrt.add("Zahlungsart");
        }
        if (textWeichtAb(req.getBeschreibung(), beleg.getBeschreibung())) {
            gesperrt.add("Verwendungszweck");
        }
        if (textWeichtAb(req.getBelegNummer(), beleg.getBelegNummer())) {
            gesperrt.add("Belegnummer");
        }
        if (textWeichtAb(req.getAufteilungsModus(),
                beleg.getAufteilungsModus() != null ? beleg.getAufteilungsModus().name() : null)) {
            gesperrt.add("Aufteilung Firma/Privat");
        }
        if (textWeichtAb(req.getStatus(), beleg.getStatus() != null ? beleg.getStatus().name() : null)) {
            gesperrt.add("Status");
        }

        if (textWeichtAb(req.getDokumentTyp(),
                beleg.getDokumentTyp() != null ? beleg.getDokumentTyp().name() : null)) {
            gesperrt.add("Art des Belegs");
        }

        if (!gesperrt.isEmpty()) {
            throw new KassenbuchGesperrtException(
                    "Dieser Beleg ist festgeschrieben – "
                            + String.join(", ", gesperrt) + " kann nicht mehr geändert werden.",
                    "Storniere den Beleg und buche ihn richtig neu. "
                            + "Die alte Buchung bleibt dabei sichtbar stehen – so verlangt es das Finanzamt.");
        }
    }

    /** true, wenn ein Wert gesendet wurde und er sich vom gespeicherten unterscheidet. */
    private static boolean betragWeichtAb(BigDecimal neu, BigDecimal alt) {
        if (neu == null) return false;
        return alt == null || neu.compareTo(alt) != 0;
    }

    /** true, wenn ein Text gesendet wurde und er sich vom gespeicherten unterscheidet; leer ist wie nicht vorhanden. */
    private static boolean textWeichtAb(String neu, String alt) {
        return neu != null && !neu.equals(alt) && !(neu.isBlank() && (alt == null || alt.isBlank()));
    }
}
