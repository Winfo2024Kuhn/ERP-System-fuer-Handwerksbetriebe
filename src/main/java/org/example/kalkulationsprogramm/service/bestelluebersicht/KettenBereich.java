package org.example.kalkulationsprogramm.service.bestelluebersicht;

import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;

/**
 * Wo eine Kette in der Bestellübersicht steht.
 *
 * <p><b>Die Regel für {@link #VERGANGEN} steht ein zweites Mal als SQL</b> in {@code VergangeneKettenSql}, damit der
 * Reiter „Vergangene“ in der Datenbank blättert. Wer sie ändert, ändert beide; {@code VergangeneKettenTestfaelle}
 * schickt dieselben Ketten durch beide Wege und schlägt an, wenn sie auseinanderlaufen.</p>
 */
public enum KettenBereich {
    /** Nur Angebote. */
    ANFRAGE,
    /** Bestellt oder geliefert, die Rechnung fehlt noch. */
    LAUFEND,
    /** Mindestens eine Rechnung oder Gutschrift wartet auf ein Projekt oder eine Kostenstelle. */
    RECHNUNG_ZUORDNEN,
    /** Nichts mehr zu tun: Rechnungen und Gutschriften sind zugeordnet, fürs Lager oder abgelegt. */
    VERGANGEN,
    /** Gehört nicht in die Übersicht, z. B. nur sonstige Dokumente. */
    KEINE;

    /**
     * Die Regel, in dieser Reihenfolge ({@code zugeordnet} und {@code lagerbestellung} müssen gesetzt sein):
     * <ol>
     *   <li>Eine {@linkplain #istOffen offene} Rechnung oder Gutschrift → „Rechnung zuordnen“.</li>
     *   <li>Sonst irgendeine Rechnung, oder alles abgelegt → vergangen.</li>
     *   <li>Auftragsbestätigung oder Lieferschein → laufend, denn die Rechnung fehlt noch.</li>
     *   <li>Sonst irgendeine Gutschrift → vergangen; nur Angebote → Anfrage.</li>
     * </ol>
     */
    public static KettenBereich von(List<DokumentRef> dokumente) {
        if (dokumente.stream().anyMatch(KettenBereich::istOffen)) {
            return RECHNUNG_ZUORDNEN;
        }
        if (enthaelt(dokumente, LieferantDokumentTyp.RECHNUNG) || dokumente.stream().allMatch(d -> d.ausgeblendet)) {
            return VERGANGEN;
        }
        if (enthaelt(dokumente, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG)
                || enthaelt(dokumente, LieferantDokumentTyp.LIEFERSCHEIN)) {
            return LAUFEND;
        }
        if (enthaelt(dokumente, LieferantDokumentTyp.GUTSCHRIFT)) {
            return VERGANGEN;
        }
        return dokumente.stream().allMatch(d -> d.typ == LieferantDokumentTyp.ANGEBOT) ? ANFRAGE : KEINE;
    }

    /** Rechnung oder Gutschrift, nicht abgelegt und weder zugeordnet noch fürs Lager. */
    public static boolean istOffen(DokumentRef d) {
        return (d.typ == LieferantDokumentTyp.RECHNUNG || d.typ == LieferantDokumentTyp.GUTSCHRIFT)
                && !d.ausgeblendet && !d.zugeordnet && !d.lagerbestellung;
    }

    private static boolean enthaelt(List<DokumentRef> dokumente, LieferantDokumentTyp typ) {
        return dokumente.stream().anyMatch(d -> d.typ == typ);
    }
}
