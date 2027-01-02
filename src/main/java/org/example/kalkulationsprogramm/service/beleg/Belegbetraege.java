package org.example.kalkulationsprogramm.service.beleg;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegQuelle;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.service.steuer.SteuerRechnung;
import org.example.kalkulationsprogramm.util.MwstSatz;

/**
 * Brutto, Netto und MwSt-Satz beim Ändern eines Belegs. Ändert sich Brutto oder Satz, folgt das Netto. Der Prüf-Dialog
 * schickt das alte Netto unverändert mit; es zählt dann nur als Absicht, wenn es schon vorher nicht zum Satz passte
 * (gemischte Steuersätze auf einem Fremdbeleg).
 */
final class Belegbetraege {

    /** So weit darf ein Netto vom gerechneten abweichen, ohne als gemischte Steuer zu gelten. */
    private static final BigDecimal RUNDUNG = new BigDecimal("0.02");

    private Belegbetraege() {
    }

    static void uebernimm(Beleg beleg, BelegDto.UpdateRequest req, BelegAenderungen aenderungen) {
        BigDecimal brutto = req.getBetragBrutto() != null ? req.getBetragBrutto() : beleg.getBetragBrutto();
        BigDecimal satz = satz(beleg, req);
        BigDecimal netto = netto(beleg, req.getBetragNetto(), brutto, satz);
        if (netto != null) {
            aenderungen.merke("Netto", beleg.getBetragNetto(), netto);
        }
        if (brutto != null) {
            aenderungen.merke("Brutto", beleg.getBetragBrutto(), brutto);
        }
        if (satz != null) {
            aenderungen.merke("MwSt-Satz", beleg.getMwstSatz(), satz);
        }
        beleg.setBetragNetto(netto);
        beleg.setBetragBrutto(brutto);
        beleg.setMwstSatz(satz);
    }

    /** Ein alter Dialog schickt noch 0,19. Festgeschriebene Altbelege behalten ihren Satz genau so, wie er ist. */
    private static BigDecimal satz(Beleg beleg, BelegDto.UpdateRequest req) {
        if (req.getMwstSatz() == null) {
            return beleg.getMwstSatz();
        }
        return beleg.istFestgeschrieben() ? req.getMwstSatz() : MwstSatz.alsProzent(req.getMwstSatz());
    }

    private static BigDecimal netto(Beleg beleg, BigDecimal gesendet, BigDecimal brutto, BigDecimal satz) {
        boolean unveraendert = gleich(brutto, beleg.getBetragBrutto()) && gleich(satz, beleg.getMwstSatz());
        BigDecimal gerechnet = gerechnet(brutto, satz);
        if (unveraendert || gerechnet == null || gesendet != null && gilt(beleg, gesendet, brutto)) {
            return gesendet != null ? gesendet : beleg.getBetragNetto();
        }
        return gerechnet;
    }

    /** Das gesendete Netto ist gewollt und nicht nur der alte Wert aus dem Dialog. */
    private static boolean gilt(Beleg beleg, BigDecimal gesendet, BigDecimal brutto) {
        boolean moeglich = gesendet.signum() * brutto.signum() >= 0 && gesendet.abs().compareTo(brutto.abs()) <= 0;
        return moeglich && (!gleich(gesendet, beleg.getBetragNetto()) || istGemischt(beleg));
    }

    /** Belege vom Programm kennen nur einen Satz; ein abweichendes Netto ist dort ein alter Fehler. */
    private static boolean istGemischt(Beleg beleg) {
        BigDecimal gerechnet = gerechnet(beleg.getBetragBrutto(), beleg.getMwstSatz());
        return beleg.getQuelle() == BelegQuelle.SCAN
                && (gerechnet == null || gerechnet.subtract(beleg.getBetragNetto()).abs().compareTo(RUNDUNG) > 0);
    }

    /** {@code null}, solange Betrag oder Satz fehlt oder der Satz negativ ist. */
    private static BigDecimal gerechnet(BigDecimal brutto, BigDecimal satz) {
        return brutto == null || satz == null || satz.signum() < 0 ? null
                : SteuerRechnung.nettoAusBrutto(brutto, MwstSatz.alsProzent(satz).movePointLeft(2));
    }

    private static boolean gleich(BigDecimal a, BigDecimal b) {
        return a == null || b == null ? a == b : a.compareTo(b) == 0;
    }
}
