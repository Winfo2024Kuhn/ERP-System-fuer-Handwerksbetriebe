package org.example.kalkulationsprogramm.util.kunde;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Kunde;

/** Der Kunde eines Ausgangsdokuments an einer Stelle (rein, ohne Spring und Datenbank). */
public final class DokumentKunde {

    private DokumentKunde() {
    }

    /**
     * Kunde des Dokuments (Rechnungsadresse), ohne ihn der des Projekts, sonst der der Anfrage;
     * {@code null}, wenn keiner hinterlegt ist.
     */
    public static Kunde von(AusgangsGeschaeftsDokument dokument) {
        if (dokument.getKunde() != null) {
            return dokument.getKunde();
        }
        if (dokument.getProjekt() != null && dokument.getProjekt().getKundenId() != null) {
            return dokument.getProjekt().getKundenId();
        }
        return dokument.getAnfrage() != null ? dokument.getAnfrage().getKunde() : null;
    }
}
