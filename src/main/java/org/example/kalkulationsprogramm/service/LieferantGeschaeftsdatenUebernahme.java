package org.example.kalkulationsprogramm.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.LieferantGeschaeftsdatenAenderung;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.util.MwstSatz;

/**
 * Übernimmt eine Änderung aus „Dokument bearbeiten“
 * ({@code PUT /api/lieferant-dokumente/{id}}) in die Geschäftsdaten einer
 * Lieferanten-Rechnung. Reine Klasse ohne Spring und Datenbank.
 *
 * <p>Erst wird alles geprüft, dann geschrieben: Ein ungültiges Datum oder ein zu
 * langer Text wirft {@link UngueltigeEingabeException} (HTTP 400 mit einer
 * verständlichen Meldung), und die
 * Geschäftsdaten bleiben unverändert.
 *
 * <p>Grunddaten, Beträge und Nummern: {@code null} = unverändert. Zahlungsangaben
 * (MwSt-Satz, Zahlungsart, Zahlungsziel, Netto-/Skonto-Tage, Skonto-Prozent,
 * Bezahlt am, tatsächlich gezahlt, mit Skonto): mit
 * {@code zahlungsangabenVollstaendig = true} 1:1, {@code null} bzw. leerer Text
 * löscht; sonst {@code null} = unverändert. Haken „bezahlt“ über
 * {@link LieferantGeschaeftsdokument#setzeBezahltVonHand(boolean)}; bezahlt
 * ohne Datum → Bezahlt am = {@code heute}. Nach dem Übernehmen gilt der Beleg als von Hand
 * geprüft ({@code manuellePruefungErforderlich = false}).
 */
public final class LieferantGeschaeftsdatenUebernahme {

    /** Spaltenbreite von Nummern und Zahlungsart in {@code lieferant_geschaeftsdokument}. */
    static final int MAX_TEXT = 50;

    private LieferantGeschaeftsdatenUebernahme() {
    }

    public static void uebernimm(LieferantGeschaeftsdatenAenderung req, LieferantGeschaeftsdokument gd,
            LocalDate heute) {
        // 1. Prüfen und umwandeln – noch nichts schreiben
        LocalDate dokumentDatum = datum(req.dokumentDatum, "Das Rechnungsdatum");
        LocalDate liefertermin = datum(req.liefertermin, "Der Liefertermin");
        LocalDate zahlungsziel = datum(req.zahlungsziel, "Das Zahlungsziel");
        LocalDate bezahltAm = datum(req.bezahltAm, "Das Datum „Bezahlt am“");
        String dokumentNummer = begrenzt(req.dokumentNummer, "Die Rechnungsnummer");
        String referenzNummer = begrenzt(req.referenzNummer, "Die Referenznummer");
        String bestellnummer = begrenzt(req.bestellnummer, "Die Bestellnummer");
        String zahlungsart = begrenzt(req.zahlungsart, "Die Zahlungsart");

        // 2. Grunddaten, Beträge, Nummern: null = unverändert
        setze(false, dokumentNummer, gd::setDokumentNummer);
        setze(false, dokumentDatum, gd::setDokumentDatum);
        setze(false, liefertermin, gd::setLiefertermin);
        setze(false, dezimal(req.betragNetto), gd::setBetragNetto);
        setze(false, dezimal(req.betragBrutto), gd::setBetragBrutto);
        setze(false, referenzNummer, gd::setReferenzNummer);
        setze(false, bestellnummer, gd::setBestellnummer);

        // 3. Zahlungsangaben
        boolean vollstaendig = Boolean.TRUE.equals(req.zahlungsangabenVollstaendig);
        setze(vollstaendig, MwstSatz.alsAnteil(dezimal(req.mwstSatz)), gd::setMwstSatz);
        setze(vollstaendig, vollstaendig ? leerAlsNull(zahlungsart) : zahlungsart, gd::setZahlungsart);
        setze(vollstaendig, zahlungsziel, gd::setZahlungsziel);
        setze(vollstaendig, req.skontoTage, gd::setSkontoTage);
        setze(vollstaendig, dezimal(req.skontoProzent), gd::setSkontoProzent);
        setze(vollstaendig, req.nettoTage, gd::setNettoTage);
        setze(vollstaendig, bezahltAm, gd::setBezahltAm);
        setze(vollstaendig, dezimal(req.tatsaechlichGezahlt), gd::setTatsaechlichGezahlt);
        Boolean mitSkonto = vollstaendig ? Boolean.valueOf(Boolean.TRUE.equals(req.mitSkonto)) : req.mitSkonto;
        setze(vollstaendig, mitSkonto, gd::setMitSkonto);
        if (vollstaendig) {
            // Von Hand geprüfte Zahlungsangaben: „Betrag bestätigen“ (automatisch bezahlt mit Skonto) entfällt.
            gd.setGezahltBestaetigen(false);
        }

        // 4. Haken "bezahlt" – nach "Bezahlt am", damit ein geleertes Datum zu heute wird
        if (req.bezahlt != null) {
            gd.setzeBezahltVonHand(req.bezahlt);
            if (req.bezahlt && gd.getBezahltAm() == null) {
                gd.setBezahltAm(heute);
            }
        }

        // 5. Von Hand gespeichert = geprüft: „Automatisch gelesene Werte unsicher“ entfällt
        gd.alsVonHandGeprueftMarkieren();
    }

    private static <T> void setze(boolean auchLeer, T wert, Consumer<T> setter) {
        if (auchLeer || wert != null) {
            setter.accept(wert);
        }
    }

    private static BigDecimal dezimal(Double wert) {
        return wert != null ? BigDecimal.valueOf(wert) : null;
    }

    /** Leerer Text = kein Datum; ungültiger Text = 400 (die Eingabe selbst kommt nicht in die Meldung). */
    private static LocalDate datum(String wert, String bezeichnung) {
        if (wert == null || wert.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(wert.strip());
        } catch (DateTimeParseException e) {
            throw new UngueltigeEingabeException(
                    bezeichnung + " ist kein gültiges Datum. Bitte ein Datum im Kalender auswählen.");
        }
    }

    /** Auch für {@link ImportAngabenPruefung}: dieselben Spalten, dieselbe Meldung. */
    static String begrenzt(String wert, String bezeichnung) {
        if (wert != null && wert.length() > MAX_TEXT) {
            throw new UngueltigeEingabeException(
                    bezeichnung + " darf höchstens " + MAX_TEXT + " Zeichen lang sein.");
        }
        return wert;
    }

    private static String leerAlsNull(String wert) {
        return wert != null && !wert.isBlank() ? wert : null;
    }
}
