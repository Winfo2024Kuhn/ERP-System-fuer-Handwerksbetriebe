package org.example.kalkulationsprogramm.service.lieferantbankverbindung;

import java.util.Locale;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBankverbindungRequestDto;
import org.example.kalkulationsprogramm.util.IbanPruefung;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Prüft und bereinigt die Eingabe einer Lieferanten-Bankverbindung (rein, ohne Spring): IBAN über
 * {@link IbanPruefung}, BIC 8 oder 11 Zeichen, Texte getrimmt (leer → {@code null}) und auf die
 * Spaltenlänge begrenzt. Fehler als HTTP 400 mit einem Satz in Handwerker-Sprache. Texte bleiben
 * reiner Text (die Oberfläche zeigt sie als Text; in die SEPA-Datei gehen sie umgeschrieben).
 */
public final class LieferantBankverbindungEingabe {

    static final String IBAN_UNGUELTIG = "Die IBAN ist ungültig. Bitte prüfe die Eingabe.";
    static final String BIC_UNGUELTIG = "Der BIC ist ungültig (8 oder 11 Zeichen).";
    static final int MAX_TEXT = 140;

    private static final Pattern BIC = Pattern.compile("^[A-Z]{6}[A-Z0-9]{2}(?:[A-Z0-9]{3})?$");
    private static final Pattern LEERRAUM = Pattern.compile("\\s++");

    private LieferantBankverbindungEingabe() {
    }

    /** Bereinigte Werte; {@code standard} ist {@code null}, wenn nicht angegeben. */
    public record Werte(String iban, String bic, String kontoinhaber, String bankName, Boolean standard) {
    }

    public static Werte pruefe(LieferantBankverbindungRequestDto r) {
        if (r == null) {
            throw fehler(IBAN_UNGUELTIG);
        }
        String iban = IbanPruefung.gueltigOderNull(r.iban());
        if (iban == null) {
            throw fehler(IBAN_UNGUELTIG);
        }
        return new Werte(iban, bic(r.bic()), text(r.kontoinhaber(), "Kontoinhaber"), text(r.bankName(), "Bankname"),
                r.standard());
    }

    /** BIC ohne Leerzeichen und groß; leer → {@code null}; falsches Format → 400. */
    public static String bic(String roh) {
        String bic = bicOderNull(roh);
        if (roh != null && !roh.isBlank() && bic == null) {
            throw fehler(BIC_UNGUELTIG);
        }
        return bic;
    }

    /** Gültiger BIC (normalisiert) oder {@code null} – ohne Ausnahme, für eingelesene Rechnungen. */
    public static String bicOderNull(String roh) {
        if (roh == null || roh.length() > 40) {
            return null;
        }
        String bic = LEERRAUM.matcher(roh).replaceAll("").toUpperCase(Locale.ROOT);
        return BIC.matcher(bic).matches() ? bic : null;
    }

    private static String text(String roh, String feld) {
        if (roh == null || roh.isBlank()) {
            return null;
        }
        String wert = roh.trim();
        if (wert.length() > MAX_TEXT) {
            throw fehler(feld + " ist zu lang (höchstens " + MAX_TEXT + " Zeichen).");
        }
        return wert;
    }

    private static ResponseStatusException fehler(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }
}
