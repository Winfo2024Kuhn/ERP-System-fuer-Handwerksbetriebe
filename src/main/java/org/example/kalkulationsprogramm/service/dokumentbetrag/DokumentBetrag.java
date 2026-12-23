package org.example.kalkulationsprogramm.service.dokumentbetrag;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.service.steuer.DokumentSteuer;
import org.example.kalkulationsprogramm.service.steuer.SteuerRechnung;

/**
 * Netto- und Bruttobetrag eines Angebots, Nachtragsangebots oder einer Auftragsbestätigung – auch
 * dann, wenn die Beträge nie gespeichert wurden (rein, ohne Spring).
 *
 * <p>Reihenfolge: gespeicherter Betrag, sonst aus den eigenen Positionen ({@link PositionenNetto}).
 * Steuersatz: der des Dokuments, sonst der des Vorgängers, sonst der seiner Steuerart. Hintergrund: Auftragsbestätigungen
 * aus der digitalen Annahme wurden vor #365 ohne Betrag angelegt; der Auftragspreis zählte sie als 0.</p>
 *
 * <p>Nur für Dokumente, deren Betrag sich aus den Positionen ergibt. Abschlags-, Schlussrechnung,
 * Gutschrift und Storno tragen Beträge, die sich nicht (oder nur mit Vorzeichen) aus den Positionen
 * ergeben – dafür nie verwenden.</p>
 */
public final class DokumentBetrag {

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
        return netto != null ? SteuerRechnung.brutto(netto, mwstSatz(dokument)) : null;
    }

    /**
     * Steuersatz des Dokuments, sonst des Vorgängers, sonst der Steuerart. Ein Dokument ohne
     * Umsatzsteuer (Kleinunternehmer, § 13b UStG) bekommt nie den Satz des Vorgängers.
     */
    public static BigDecimal mwstSatz(AusgangsGeschaeftsDokument dokument) {
        return DokumentSteuer.aus(dokument).satz();
    }
}
