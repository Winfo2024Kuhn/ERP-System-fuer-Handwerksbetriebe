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
    /** Mindestens eine Rechnung wartet auf ein Projekt oder eine Kostenstelle. */
    RECHNUNG_ZUORDNEN,
    /** Nichts mehr zu tun: jede Rechnung ist zugeordnet, fürs Lager oder abgelegt – oder alles ist abgelegt. */
    VERGANGEN,
    /** Gehört nicht in die Übersicht, z. B. nur sonstige Dokumente. */
    KEINE;

    /**
     * Die Regel, in dieser Reihenfolge ({@code zugeordnet} und {@code lagerbestellung} müssen gesetzt sein):
     * <ol>
     *   <li>Eine nicht abgelegte Rechnung, die weder zugeordnet noch Lagerbestellung ist → „Rechnung zuordnen“.</li>
     *   <li>Sonst irgendeine Rechnung, oder alles abgelegt → vergangen.</li>
     *   <li>Auftragsbestätigung oder Lieferschein → laufend; nur Angebote → Anfrage.</li>
     * </ol>
     */
    public static KettenBereich von(List<DokumentRef> dokumente) {
        List<DokumentRef> rechnungen = dokumente.stream().filter(d -> d.typ == LieferantDokumentTyp.RECHNUNG).toList();
        if (rechnungen.stream().anyMatch(d -> !d.ausgeblendet && !d.zugeordnet && !d.lagerbestellung)) {
            return RECHNUNG_ZUORDNEN;
        }
        if (!rechnungen.isEmpty() || dokumente.stream().allMatch(d -> d.ausgeblendet)) {
            return VERGANGEN;
        }
        if (dokumente.stream().anyMatch(d -> d.typ == LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG
                || d.typ == LieferantDokumentTyp.LIEFERSCHEIN)) {
            return LAUFEND;
        }
        return dokumente.stream().allMatch(d -> d.typ == LieferantDokumentTyp.ANGEBOT) ? ANFRAGE : KEINE;
    }
}
