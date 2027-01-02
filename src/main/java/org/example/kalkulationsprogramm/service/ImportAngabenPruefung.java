package org.example.kalkulationsprogramm.service;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.ImportRequest;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

/**
 * Prüft die Angaben aus dem Hochladen-Fenster, bevor etwas gespeichert wird: Was nicht in die Spalten passt, ist eine
 * Meldung für den Nutzer und kein Serverfehler. Umgeformt wird nur, was niemand sieht (Leerzeichen am Rand,
 * Steuerzeichen, leerer Text = keine Angabe).
 */
public final class ImportAngabenPruefung {

    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);
    /** Die Betragsspalten fassen zehn Stellen vor dem Komma. */
    private static final BigDecimal MAX_BETRAG = new BigDecimal("9999999999.99");

    private ImportAngabenPruefung() {
    }

    /** @throws UngueltigeEingabeException mit einem Satz für den Nutzer, sobald eine Angabe nicht passt */
    public static void pruefe(ImportRequest angaben) {
        angaben.setDokumentNummer(text(angaben.getDokumentNummer(), "Die Dokumentnummer"));
        angaben.setBestellnummer(text(angaben.getBestellnummer(), "Die Bestellnummer"));
        angaben.setReferenzNummer(text(angaben.getReferenzNummer(), "Die Referenznummer"));
        angaben.setZahlungsart(text(angaben.getZahlungsart(), "Die Zahlungsart"));
        betrag(angaben.getBetragNetto(), "Der Nettobetrag");
        betrag(angaben.getBetragBrutto(), "Der Bruttobetrag");
        prozent(angaben.getMwstSatz(), "Der MwSt-Satz");
        prozent(angaben.getSkontoProzent(), "Das Skonto");
        tage(angaben.getSkontoTage(), "Die Skonto-Tage dürfen");
        tage(angaben.getNettoTage(), "Die Tage bis zur Zahlung dürfen");
    }

    private static String text(String wert, String bezeichnung) {
        if (wert == null) {
            return null;
        }
        String sauber = wert.replaceAll("\\p{Cntrl}", "").strip();
        return sauber.isEmpty() ? null : LieferantGeschaeftsdatenUebernahme.begrenzt(sauber, bezeichnung);
    }

    private static void betrag(BigDecimal wert, String bezeichnung) {
        if (wert != null && wert.abs().compareTo(MAX_BETRAG) > 0) {
            throw new UngueltigeEingabeException(bezeichnung + " ist zu groß. Bitte prüfe die Eingabe.");
        }
    }

    private static void prozent(BigDecimal wert, String bezeichnung) {
        if (wert != null && (wert.signum() < 0 || wert.compareTo(HUNDERT) > 0)) {
            throw new UngueltigeEingabeException(bezeichnung + " muss zwischen 0 und 100 Prozent liegen.");
        }
    }

    private static void tage(Integer wert, String satzanfang) {
        if (wert != null && wert < 0) {
            throw new UngueltigeEingabeException(satzanfang + " nicht negativ sein.");
        }
    }
}
