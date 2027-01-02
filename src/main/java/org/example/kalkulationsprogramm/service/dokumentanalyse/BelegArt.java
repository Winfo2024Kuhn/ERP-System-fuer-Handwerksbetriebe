package org.example.kalkulationsprogramm.service.dokumentanalyse;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;

/** Legt nach dem Auslesen die Art eines Belegs fest, solange sie noch offen ist. */
public final class BelegArt {

    private BelegArt() {
    }

    /**
     * Die erkannte Art hat Vorrang vor der bloßen Nummernheuristik. Eine bereits festgelegte fachliche Art bleibt
     * beim erneuten Auslesen.
     */
    public static void legeFest(LieferantDokument dokument, LieferantGeschaeftsdokument gelesen) {
        if (!istOffen(dokument.getTyp())) {
            return;
        }
        LieferantDokumentTyp erkannt = gelesen.getDetectedTyp();
        if (erkannt == null) {
            erkannt = ausNummer(gelesen.getDokumentNummer());
        }
        if (erkannt != null) {
            dokument.setTyp(erkannt);
        }
    }

    static boolean istOffen(LieferantDokumentTyp typ) {
        return typ == null || typ == LieferantDokumentTyp.SONSTIG;
    }

    private static LieferantDokumentTyp ausNummer(String nummer) {
        if (nummer == null) {
            return null;
        }
        String upper = nummer.toUpperCase();
        if (upper.startsWith("RE") || upper.contains("RECHNUNG")) {
            return LieferantDokumentTyp.RECHNUNG;
        }
        if (upper.startsWith("AB") || upper.contains("AUFTRAGS")) {
            return LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG;
        }
        if (upper.startsWith("LS") || upper.contains("LIEFER")) {
            return LieferantDokumentTyp.LIEFERSCHEIN;
        }
        if (upper.startsWith("AN") || upper.contains("ANGEBOT")) {
            return LieferantDokumentTyp.ANGEBOT;
        }
        return null;
    }
}
