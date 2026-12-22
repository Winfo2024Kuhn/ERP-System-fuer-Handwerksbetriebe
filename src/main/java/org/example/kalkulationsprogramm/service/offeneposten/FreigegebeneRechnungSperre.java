package org.example.kalkulationsprogramm.service.offeneposten;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Sperre nach der Freigabe: Die Rechnungsdaten einer genehmigten Eingangsrechnung ändert nur, wer
 * „Rechnungen genehmigen“ darf. Sonst könnte jemand nach der Prüfung den Betrag ändern, und die
 * Buchhaltung überwiese ihn.
 *
 * <p>Die eine Stelle für diese Regel – jeder neue Schreibweg auf Rechnungsdaten (Speichern von
 * Hand, neu auslesen, Doppel löschen) ruft sie auf:
 * <ul>
 * <li>Felder ändern: {@link #merke} vor dem Übernehmen, {@link #pruefeAenderung} danach und vor dem
 * Speichern, beides in einer Transaktion. Abgelehnt wird nur, wenn sich wirklich etwas ändert.</li>
 * <li>Ergebnis vorher unbekannt oder Rechnung verschwindet: {@link #pruefeAustausch} bzw. in
 * Sammelläufen {@link #istGesperrt}.</li>
 * </ul>
 * Frei bleiben „bezahlt“, Zahltag, gezahlter Betrag, Projekt- und Kostenstellen-Zuordnung sowie
 * Liefertermin, Bestell- und Referenznummer. Zwei Felder hängen vom Rest ab:
 * <ul>
 * <li>Zahlungsart: gesperrt, solange die Rechnung danach offen ist (sonst würde eine Lastschrift
 * überweisbar); frei, wenn sie als bezahlt gespeichert wird.</li>
 * <li>MwSt-Satz: Der Dialog leitet ihn aus Netto und Brutto ab und schickt ihn auch unberührt anders als
 * gespeichert. Er zählt deshalb nur, wenn vorher einer da war und Netto oder Brutto fehlt.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class FreigegebeneRechnungSperre {

    /** 403-Meldung. */
    public static final String GESPERRT = "Diese Rechnung ist schon freigegeben. Ändern dürfen sie nur Mitarbeiter,"
            + " die Rechnungen genehmigen dürfen.";

    private final RechnungsGenehmigungRecht recht;

    /** Stand der gesperrten Rechnungsdaten zu einem Zeitpunkt, siehe {@link #merke}. */
    public record Stand(boolean genehmigt, Kern kern, String zahlungsart, BigDecimal mwstSatz) {
    }

    /**
     * Beträge ohne Nullen am Ende (100 = 100,00) und leerer Text wie {@code null}, damit {@code equals} nur
     * echte Änderungen meldet: Der Bearbeiten-Dialog schickt immer alle Felder mit.
     */
    record Kern(LieferantDokumentTyp typ, Long lieferantId, String nummer, LocalDate datum, BigDecimal netto,
            BigDecimal brutto, LocalDate zahlungsziel, Integer nettoTage, Integer skontoTage,
            BigDecimal skontoProzent, Long bankverbindungId) {
    }

    /** Eine Rechnung oder Gutschrift mit Freigabe. */
    public static boolean istFreigegeben(LieferantDokument dokument) {
        return dokument != null && istRechnung(dokument.getTyp()) && dokument.getGeschaeftsdaten() != null
                && Boolean.TRUE.equals(dokument.getGeschaeftsdaten().getGenehmigt());
    }

    /** Stand vor der Änderung; {@code null} ohne Geschäftsdaten (dann gibt es keine Freigabe). */
    public Stand merke(LieferantDokument dokument) {
        LieferantGeschaeftsdokument gd = dokument == null ? null : dokument.getGeschaeftsdaten();
        if (gd == null) {
            return null;
        }
        var kern = new Kern(dokument.getTyp(), dokument.getLieferant() == null ? null : dokument.getLieferant().getId(),
                text(gd.getDokumentNummer()), gd.getDokumentDatum(), zahl(gd.getBetragNetto()),
                zahl(gd.getBetragBrutto()), gd.getZahlungsziel(), gd.getNettoTage(), gd.getSkontoTage(),
                zahl(gd.getSkontoProzent()), gd.getBankverbindung() == null ? null : gd.getBankverbindung().getId());
        return new Stand(Boolean.TRUE.equals(gd.getGenehmigt()), kern, text(gd.getZahlungsart()),
                zahl(gd.getMwstSatz()));
    }

    /** 403, wenn sich gesperrte Daten einer freigegebenen Rechnung geändert haben und das Recht fehlt. */
    public void pruefeAenderung(Stand vorher, LieferantDokument dokument, String token, Authentication auth) {
        if (vorher == null || !vorher.genehmigt()) {
            return;
        }
        Stand nachher = merke(dokument);
        boolean rechnung = istRechnung(vorher.kern().typ()) || istRechnung(nachher.kern().typ());
        boolean bezahlt = Boolean.TRUE.equals(dokument.getGeschaeftsdaten().getBezahlt());
        if (rechnung && istGeaendert(vorher, nachher, bezahlt) && !recht.darfGenehmigen(token, auth)) {
            throw gesperrt();
        }
    }

    /** 403, wenn die Rechnung freigegeben ist und das Recht fehlt. */
    public void pruefeAustausch(LieferantDokument dokument, String token, Authentication auth) {
        if (istGesperrt(dokument, token, auth)) {
            throw gesperrt();
        }
    }

    /** Freigegeben und der Aufrufer darf nicht genehmigen. */
    public boolean istGesperrt(LieferantDokument dokument, String token, Authentication auth) {
        return istFreigegeben(dokument) && !recht.darfGenehmigen(token, auth);
    }

    private static boolean istGeaendert(Stand vorher, Stand nachher, boolean bezahlt) {
        if (!vorher.kern().equals(nachher.kern())) {
            return true;
        }
        if (!bezahlt && !Objects.equals(vorher.zahlungsart(), nachher.zahlungsart())) {
            return true;
        }
        boolean ausBetraegen = nachher.kern().netto() != null && nachher.kern().brutto() != null;
        return !ausBetraegen && vorher.mwstSatz() != null && !vorher.mwstSatz().equals(nachher.mwstSatz());
    }

    private static boolean istRechnung(LieferantDokumentTyp typ) {
        return typ == LieferantDokumentTyp.RECHNUNG || typ == LieferantDokumentTyp.GUTSCHRIFT;
    }

    private static BigDecimal zahl(BigDecimal wert) {
        return wert == null ? null : wert.stripTrailingZeros();
    }

    private static String text(String wert) {
        return wert == null || wert.isBlank() ? null : wert.strip();
    }

    private static ResponseStatusException gesperrt() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, GESPERRT);
    }
}
