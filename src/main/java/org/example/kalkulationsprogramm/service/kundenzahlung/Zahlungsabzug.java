package org.example.kalkulationsprogramm.service.kundenzahlung;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.KundenabzugArt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Skonto;

/**
 * Was ein Kunde weniger gezahlt hat, als offen war (reine Rechenregel). Der Steueranteil mindert die Umsatzsteuer im
 * Monat der Zahlung (§ 17 UStG); Netto und Steuer ergeben zusammen genau den Abzug.
 */
public record Zahlungsabzug(BigDecimal brutto, BigDecimal netto, BigDecimal steuer, KundenabzugArt art) {

    public static final Zahlungsabzug KEINER = new Zahlungsabzug(null, null, null, null);

    /** Cent-Toleranz: Kunden runden ihr Skonto manchmal anders. */
    private static final BigDecimal RUNDUNG = new BigDecimal("0.01");

    public static Zahlungsabzug berechne(ProjektGeschaeftsdokument posten, LocalDate bezahltAm, BigDecimal gezahlt,
            Nettoanteil anteil) {
        BigDecimal offen = posten.getOffenerBetrag();
        BigDecimal abzug = offen == null ? BigDecimal.ZERO : offen.subtract(gezahlt);
        if (abzug.signum() <= 0) {
            return KEINER;
        }
        BigDecimal netto = anteil.von(abzug);
        return new Zahlungsabzug(abzug, netto, abzug.subtract(netto), art(posten, offen, bezahltAm, abzug));
    }

    /** Der Abzug, der an der Rechnung schon steht. */
    static Zahlungsabzug von(ProjektGeschaeftsdokument posten) {
        return new Zahlungsabzug(posten.getAbzugBrutto(), posten.getAbzugNetto(), posten.getAbzugSteuer(),
                posten.getAbzugArt());
    }

    /** Erlassener Rest in Euro; 0 ohne Abzug und bei Skonto. */
    BigDecimal nachlass() {
        return art == KundenabzugArt.NACHLASS ? brutto : BigDecimal.ZERO;
    }

    void setzeAn(ProjektGeschaeftsdokument posten) {
        posten.setAbzugBrutto(brutto);
        posten.setAbzugNetto(netto);
        posten.setAbzugSteuer(steuer);
        posten.setAbzugArt(art);
    }

    private static KundenabzugArt art(ProjektGeschaeftsdokument posten, BigDecimal offen, LocalDate bezahltAm,
            BigDecimal abzug) {
        Skonto skonto = posten.skonto();
        LocalDate frist = skonto.frist(posten.getRechnungsdatum());
        boolean gedeckt = skonto.istVorhanden() && frist != null && !bezahltAm.isAfter(frist)
                && abzug.compareTo(skonto.betrag(offen).add(RUNDUNG)) <= 0;
        return gedeckt ? KundenabzugArt.SKONTO : KundenabzugArt.NACHLASS;
    }
}
