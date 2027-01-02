package org.example.kalkulationsprogramm.service;

import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;

/**
 * Was nach erneutem Auslesen an der Aufteilung zu tun ist, als Satz für den Dialog. Ob etwas zu tun ist, steht in
 * {@code aufteilungPruefenSeit}; was, ergibt sich aus dem aktuellen Stand. Rein.
 */
final class NeuAufteilenHinweis {

    private NeuAufteilenHinweis() {
    }

    /** @return {@code null}, wenn nichts zu tun ist */
    static String text(LieferantGeschaeftsdokument gd, List<LieferantDokumentPosition> positionen) {
        if (gd.getAufteilungPruefenSeit() == null) {
            return null;
        }
        boolean gutschrift = gd.getDokument() != null && gd.getDokument().getTyp() == LieferantDokumentTyp.GUTSCHRIFT;
        String anfang = "Die " + (gutschrift ? "Gutschrift" : "Rechnung") + " wurde neu ausgelesen";
        if (positionen.isEmpty()) {
            return anfang + ", dabei kamen keine Positionen heraus. Lies die Positionen neu aus oder teile nach Prozent "
                    + "oder Betrag auf.";
        }
        long ohneZiel = positionen.stream().filter(p -> p.istWare() && !p.istZugeordnet()).count();
        if (ohneZiel == 0) {
            return anfang + ", und die Beträge je Projekt passen nicht mehr dazu. Prüf die Aufteilung und speichere.";
        }
        return anfang + ". " + (ohneZiel == 1 ? "Eine Position ließ" : ohneZiel + " Positionen ließen")
                + " sich nicht sicher wiedererkennen. Ordne sie neu zu und speichere.";
    }
}
