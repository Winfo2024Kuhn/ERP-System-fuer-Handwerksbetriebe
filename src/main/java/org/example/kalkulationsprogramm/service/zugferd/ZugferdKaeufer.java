package org.example.kalkulationsprogramm.service.zugferd;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.util.kunde.KundenSteuerAngaben;

/**
 * Steuerangaben des Käufers für die ausgehende E-Rechnung, immer aus dem gespeicherten Kunden
 * (nie aus Feldern, die der Browser schickt).
 *
 * @param ustIdNr   USt-IdNr. des Käufers (BT-48) oder {@code null}
 * @param leitwegId Leitweg-ID als Käuferreferenz (BT-10) oder {@code null}
 */
public record ZugferdKaeufer(String ustIdNr, String leitwegId) {

    /** Keine Angaben: die Elemente fehlen in der E-Rechnung ganz. */
    public static final ZugferdKaeufer KEINE = new ZugferdKaeufer(null, null);

    /**
     * Angaben nach Kundenart: Privatkunde → keine, Firma → nur USt-IdNr., öffentlicher Auftraggeber →
     * beides. Was die Prüfung nicht besteht, bleibt weg – eine E-Rechnung entsteht trotzdem.
     */
    public static ZugferdKaeufer aus(Kunde kunde) {
        if (kunde == null || kunde.getKundenart() == null || kunde.getKundenart() == KundenArt.PRIVAT) {
            return KEINE;
        }
        String ust = KundenSteuerAngaben.normalisiereUstIdNr(kunde.getUstIdNr());
        String leitweg = kunde.getKundenart() == KundenArt.OEFFENTLICH && kunde.getLeitwegId() != null
                ? kunde.getLeitwegId().trim()
                : null;
        ZugferdKaeufer kaeufer = new ZugferdKaeufer(
                KundenSteuerAngaben.istGueltigeUstIdNr(ust) ? ust : null,
                KundenSteuerAngaben.istGueltigeLeitwegId(leitweg) ? leitweg : null);
        return kaeufer.equals(KEINE) ? KEINE : kaeufer;
    }
}
