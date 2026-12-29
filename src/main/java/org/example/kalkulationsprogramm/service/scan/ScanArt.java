package org.example.kalkulationsprogramm.service.scan;

import java.util.Arrays;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;

/**
 * Dokumentarten mit den Namen, die am Handy stehen. Welche davon jemand scannen darf, steht hier bewusst nicht: Das
 * kommt aus den Rechten seiner Abteilung ({@link ScanRechte}). Reihenfolge = Reihenfolge in der Auswahl.
 */
public enum ScanArt {

    LIEFERSCHEIN(LieferantDokumentTyp.LIEFERSCHEIN, "Lieferschein", "ein Lieferschein", "Lieferscheine", "ihn"),
    RECHNUNG(LieferantDokumentTyp.RECHNUNG, "Rechnung", "eine Rechnung", "Rechnungen", "sie"),
    KASSENBON(LieferantDokumentTyp.BELEG, "Kassenbon oder Beleg", "ein Kassenbon", "Kassenbons", "ihn"),
    GUTSCHRIFT(LieferantDokumentTyp.GUTSCHRIFT, "Gutschrift", "eine Gutschrift", "Gutschriften", "sie"),
    ANGEBOT(LieferantDokumentTyp.ANGEBOT, "Angebot", "ein Angebot", "Angebote", "es"),
    AUFTRAGSBESTAETIGUNG(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "Auftragsbestätigung",
            "eine Auftragsbestätigung", "Auftragsbestätigungen", "sie"),
    WERKSTOFFZEUGNIS(LieferantDokumentTyp.WERKSTOFFZEUGNIS, "Werkstoffzeugnis",
            "ein Werkstoffzeugnis", "Werkstoffzeugnisse", "es"),
    SONSTIGES(LieferantDokumentTyp.SONSTIG, "Sonstiges Dokument", "ein sonstiges Dokument", "Sonstige Dokumente", "es");

    private final LieferantDokumentTyp typ;
    private final String anzeigename;
    private final String mitArtikel;
    private final String mehrzahl;
    private final String fuerwort;

    ScanArt(LieferantDokumentTyp typ, String anzeigename, String mitArtikel, String mehrzahl, String fuerwort) {
        this.typ = typ;
        this.anzeigename = anzeigename;
        this.mitArtikel = mitArtikel;
        this.mehrzahl = mehrzahl;
        this.fuerwort = fuerwort;
    }

    /** {@code null}, wenn die Art unbekannt ist. */
    public static ScanArt von(LieferantDokumentTyp typ) {
        return typ == null ? null : Arrays.stream(values()).filter(a -> a.typ == typ).findFirst().orElseThrow();
    }

    public LieferantDokumentTyp typ() {
        return typ;
    }

    public String anzeigename() {
        return anzeigename;
    }

    public String mehrzahl() {
        return mehrzahl;
    }

    /** Fertiger Satz für den Mitarbeiter, dessen Scan nicht angenommen wurde. */
    public String nichtErlaubt() {
        return "Das ist " + mitArtikel + ". " + mehrzahl
                + " darfst du nicht scannen. Wende dich an deinen Administrator.";
    }

    /** Der Administrator hat die Art erst nach dem Scan freigeschaltet. */
    public String jetztErlaubt() {
        return "Das ist " + mitArtikel + ". Du darfst " + fuerwort + " jetzt scannen.";
    }
}
