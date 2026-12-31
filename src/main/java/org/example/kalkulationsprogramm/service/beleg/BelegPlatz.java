package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;

/**
 * Wohin ein Beleg nach dem Prüfen gehört bzw. wo er steht. Die eine Regel dafür: Bares gehört in die Kasse, ein
 * Papier vom Lieferanten in die Bestellkette, ein Kassenbon bleibt unter „Belege“.
 *
 * <p>Die Listen brauchen {@link #istBar}, {@link #istKassenbon} und {@link #istUngepruefteRechnung} als Abfrage:
 * {@code BAR}, {@code KASSENBON} und {@code UNGEPRUEFTE_RECHNUNG} im {@code BelegRepository}. Wer hier etwas ändert,
 * ändert es auch dort; {@code BelegPlatzAbfrageTest} prüft sie mit denselben Fällen.
 */
public enum BelegPlatz {
    KASSE,
    KASSE_UND_RECHNUNGEN,
    RECHNUNGEN,
    RECHNUNGEN_UND_OFFENE_POSTEN,
    KASSENBONS,
    BESTELLUNGEN;

    /** Seite im Programm, auf der der Beleg liegt. */
    public enum Seite {
        KASSE,
        BELEGE;

        public static Seite von(Beleg beleg) {
            return istBar(beleg) ? KASSE : BELEGE;
        }
    }

    /** Bewegt Bargeld und zählt deshalb zum Kassenbestand. */
    public static boolean istBar(Beleg beleg) {
        return beleg.getBelegKategorie() != null && beleg.getBelegKategorie().istKassenBewegung();
    }

    /**
     * Ein Kassenbon ist immer schon bezahlt und wird nie zum Lieferanten-Dokument. Ohne erkannte Art entscheidet der
     * Lieferant: Mit ihm gilt das Papier als Rechnung.
     */
    public static boolean istKassenbon(Beleg beleg) {
        LieferantDokumentTyp art = beleg.getDokumentTyp();
        return art == LieferantDokumentTyp.BELEG
                || (art == null || art == LieferantDokumentTyp.SONSTIG) && beleg.getLieferant() == null;
    }

    /**
     * Rechnung oder Gutschrift, die noch niemand geprüft hat: Beim Prüfen entsteht erst das Lieferanten-Dokument, an
     * dem ihre Kosten zählen. Als Abfrage: {@code BelegRepository.UNGEPRUEFTE_RECHNUNG}.
     */
    public static boolean istUngepruefteRechnung(Beleg beleg) {
        return beleg.getStatus() == BelegStatus.NEU && !istKassenbon(beleg)
                && KettenStand.istZahlbar(KettenStand.art(beleg.getDokumentTyp()));
    }

    /**
     * @param bezahlt ob die Rechnung bezahlt ist; bei anderen Arten ohne Bedeutung
     */
    static BelegPlatz von(Beleg beleg, boolean bezahlt) {
        KettenStand stand = KettenStand.von(beleg);
        boolean kommtInDieKette = stand.gehoertInKette() && !stand.kassenbon();
        boolean rechnung = kommtInDieKette && KettenStand.istZahlbar(stand.typ());
        if (istBar(beleg)) {
            return rechnung ? KASSE_UND_RECHNUNGEN : KASSE;
        }
        if (rechnung) {
            return bezahlt ? RECHNUNGEN : RECHNUNGEN_UND_OFFENE_POSTEN;
        }
        return kommtInDieKette ? BESTELLUNGEN : KASSENBONS;
    }
}
