package org.example.kalkulationsprogramm.service.offeneposten;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Prüft einen eingegebenen Bruttobetrag (gezahlt bzw. zu überweisen): über 0, höchstens
 * 99.999.999,99 €, höchstens 2 Nachkommastellen. Rein; Fehler als 400 mit der übergebenen Meldung.
 */
public final class GezahltBetrag {

    public static final String MELDUNG = "Bitte gib einen Betrag über 0 € ein.";
    public static final String MELDUNG_JE_RECHNUNG = "Bitte gib für jede Rechnung einen Betrag über 0 € ein.";

    public static final String HOEHER_ALS_RECHNUNG = "Der Betrag darf nicht höher sein als der Rechnungsbetrag.";

    static final BigDecimal HOECHSTENS = new BigDecimal("99999999.99");

    private GezahltBetrag() {
    }

    /** Der Betrag auf 2 Stellen, wenn er gültig ist; sonst 400 mit {@code meldung}. */
    public static BigDecimal pruefe(BigDecimal betrag, String meldung) {
        if (!istGueltig(betrag)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
        }
        return betrag.setScale(2);
    }

    /**
     * Höchstbetrag beim Überweisen: Wer nicht genehmigen darf (Buchhaltung), überweist höchstens den
     * freigegebenen Bruttobetrag, sonst 400. Nur für Rechnungen aufrufen, die der Aufrufer sehen darf –
     * die Meldung verriete sonst ihren Betrag.
     */
    public static void pruefeHoechstensRechnung(BigDecimal betrag, LieferantGeschaeftsdokument gd,
            RechnungsGenehmigungRecht.Sicht sicht) {
        if (!sicht.darfGenehmigen() && betrag != null && gd.getBetragBrutto() != null
                && betrag.compareTo(gd.getBetragBrutto()) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, HOEHER_ALS_RECHNUNG);
        }
    }

    public static boolean istGueltig(BigDecimal betrag) {
        return betrag != null && betrag.signum() > 0 && betrag.compareTo(HOECHSTENS) <= 0
                && betrag.stripTrailingZeros().scale() <= 2;
    }
}
