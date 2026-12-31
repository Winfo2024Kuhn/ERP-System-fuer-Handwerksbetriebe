package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.service.ZahlungsartMapper;

/**
 * Was der Beleg selbst über die Zahlung sagt. Bares und Kassenbons sind immer bezahlt, sonst zählt die Wahl aus dem
 * Prüf-Fenster ({@code Beleg.bezahlt}), ohne Wahl eine Zahlungsart, die sofort zahlt. Hat der Beleg ein eigenes
 * Lieferanten-Dokument, zählt allein dessen Zahlstand, und am Beleg bleibt keine Wahl liegen.
 *
 * @param bezahlt     {@code null} = der Beleg sagt nichts dazu
 * @param teilsPrivat nur ein Teil des Betrags geht auf die Firma
 */
record BelegZahlstand(Boolean bezahlt, boolean teilsPrivat) {

    static BelegZahlstand von(Beleg beleg) {
        boolean teilsPrivat = beleg.istTeilweiseFirma()
                && !DokumentMerkmale.gleicherBetrag(beleg.getBetragFirmaBrutto(), beleg.getBetragBrutto());
        return new BelegZahlstand(bezahlt(beleg), teilsPrivat);
    }

    private static Boolean bezahlt(Beleg beleg) {
        if (istImmerBezahlt(beleg)) {
            return true;
        }
        if (beleg.getBezahlt() != null) {
            return beleg.getBezahlt();
        }
        return ZahlungsartMapper.giltAlsBezahlt(beleg.getZahlungsart()) ? true : null;
    }

    static boolean istImmerBezahlt(Beleg beleg) {
        return BelegPlatz.istBar(beleg) || BelegPlatz.istKassenbon(beleg);
    }

    boolean istBezahlt() {
        return Boolean.TRUE.equals(bezahlt);
    }

    /** Hält die Wahl am Beleg fest; ohne Wahl bleibt die bisherige. Lieferschein, Angebot und Co. haben keine. */
    static void halteFest(Beleg beleg, Zahlungswahl wahl) {
        if (!KettenStand.istZahlbar(KettenStand.art(beleg.getDokumentTyp()))) {
            vergiss(beleg);
        } else if (wahl != null) {
            beleg.setBezahlt(wahl.bezahlt());
            beleg.setBezahltAm(wahl.bezahlt() ? wahl.zahldatum(beleg) : null);
        } else if (Boolean.FALSE.equals(beleg.getBezahlt()) && istImmerBezahlt(beleg)) {
            vergiss(beleg); // inzwischen bar oder Kassenbon
        }
    }

    static void vergiss(Beleg beleg) {
        beleg.setBezahlt(null);
        beleg.setBezahltAm(null);
        beleg.setBezahltDokumentId(null);
    }
}
