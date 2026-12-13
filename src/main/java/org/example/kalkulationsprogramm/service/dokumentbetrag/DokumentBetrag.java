package org.example.kalkulationsprogramm.service.dokumentbetrag;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;

/**
 * Netto- und Bruttobetrag eines Angebots, Nachtragsangebots oder einer Auftragsbestätigung – auch
 * dann, wenn die Beträge nie gespeichert wurden (rein, ohne Spring).
 *
 * <p>Reihenfolge: gespeicherter Betrag, sonst aus den eigenen Positionen ({@link PositionenNetto}).
 * MwSt-Satz: der des Dokuments, sonst der des Vorgängers, sonst 19 %. Hintergrund: Auftragsbestätigungen
 * aus der digitalen Annahme wurden vor #365 ohne Betrag angelegt; der Auftragspreis zählte sie als 0.</p>
 *
 * <p>Nur für Dokumente, deren Betrag sich aus den Positionen ergibt. Abschlags-, Schlussrechnung,
 * Gutschrift und Storno tragen Beträge, die sich nicht (oder nur mit Vorzeichen) aus den Positionen
 * ergeben – dafür nie verwenden.</p>
 */
public final class DokumentBetrag {

    /** Rückfall, wenn weder das Dokument noch sein Vorgänger einen MwSt-Satz trägt. */
    static final BigDecimal STANDARD_MWST = new BigDecimal("0.19");

    private DokumentBetrag() {
    }

    /** Gespeicherter Nettobetrag, sonst aus den Positionen; {@code null}, wenn beides fehlt. */
    public static BigDecimal netto(AusgangsGeschaeftsDokument dokument) {
        if (dokument == null) {
            return null;
        }
        if (dokument.getBetragNetto() != null) {
            return dokument.getBetragNetto();
        }
        return PositionenNetto.ausJson(dokument.getPositionenJson());
    }

    /** Gespeicherter Bruttobetrag, sonst {@link #netto} plus MwSt; {@code null}, wenn kein Betrag ermittelbar. */
    public static BigDecimal brutto(AusgangsGeschaeftsDokument dokument) {
        if (dokument == null) {
            return null;
        }
        if (dokument.getBetragBrutto() != null) {
            return dokument.getBetragBrutto();
        }
        BigDecimal netto = netto(dokument);
        return netto != null ? bruttoAusNetto(netto, mwstSatz(dokument)) : null;
    }

    /** MwSt-Satz des Dokuments, sonst des Vorgängers, sonst 19 %. */
    public static BigDecimal mwstSatz(AusgangsGeschaeftsDokument dokument) {
        if (dokument.getMwstSatz() != null) {
            return dokument.getMwstSatz();
        }
        AusgangsGeschaeftsDokument vorgaenger = dokument.getVorgaenger();
        if (vorgaenger != null && vorgaenger.getMwstSatz() != null) {
            return vorgaenger.getMwstSatz();
        }
        return STANDARD_MWST;
    }

    /** Brutto = Netto + Netto × Satz, auf Cent gerundet; ohne Satz 19 %. */
    public static BigDecimal bruttoAusNetto(BigDecimal netto, BigDecimal mwstSatz) {
        BigDecimal satz = mwstSatz != null ? mwstSatz : STANDARD_MWST;
        return netto.add(netto.multiply(satz)).setScale(2, RoundingMode.HALF_UP);
    }
}
