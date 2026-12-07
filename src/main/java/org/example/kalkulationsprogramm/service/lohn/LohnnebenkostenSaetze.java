package org.example.kalkulationsprogramm.service.lohn;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Krankenkasse;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzHerkunft;
import org.example.kalkulationsprogramm.service.bgbescheid.BgSatzRegel;

/**
 * Was der Arbeitgeber zusätzlich zum Brutto zahlt: Arbeitgeberanteil Sozialversicherung und
 * BG-Beitrag. Eine Quelle für Stundensatz-Rechner ({@code VerrechnungslohnLohnBlock}) und
 * Erfolgsanalyse ({@code ErfolgsanalyseLohnkosten}). Reine Klasse; geladen wird über
 * {@link LohnnebenkostenSaetzeLader}.
 *
 * <ul>
 *   <li>Regulär (auch ohne Angabe) und sozialversicherungspflichtiger Geschäftsführer: halbe
 *       Gesamtsätze KV, PV, RV, AV, halber Zusatzbeitrag der Krankenkasse, dazu U1, U2 und
 *       Insolvenzgeldumlage.</li>
 *   <li>Minijob: Pauschalen KV, RV und Pauschalsteuer, dazu U1, U2 und Insolvenzgeldumlage.</li>
 *   <li>Sozialversicherungsfreier Geschäftsführer: kein Arbeitgeberanteil.</li>
 *   <li>BG: Satz des Jahres nach {@link BgSatzRegel} (Bescheid des Jahres, sonst nächstliegender Bescheid,
 *       sonst eigener Satz der Firma, sonst Satz des Gewerks, sonst 0 %). Die Erfolgsanalyse setzt bei
 *       einem Bescheid des Jahres stattdessen genau dessen Beitrag an ({@code LohnkostenJahr}).</li>
 * </ul>
 * Beitragsbemessungsgrenzen werden nicht berücksichtigt.
 *
 * @param sv Sozialversicherungs-Sätze zum Stichtag
 * @param bg                    BG-Satz des Jahres samt Herkunft ({@code null} = keiner)
 * @param bgBeitragLautBescheid Beitrag laut Bescheid genau dieses Jahres, sonst {@code null} – kommt mit den
 *                              Sätzen, damit die Erfolgsanalyse die Bescheide nur einmal liest
 */
public record LohnnebenkostenSaetze(SvSaetze sv, BgSatzHerkunft bg, BigDecimal bgBeitragLautBescheid) {

    /** Ohne Bescheid des Jahres (Stundensatz-Rechner braucht nur den Satz). */
    public LohnnebenkostenSaetze(SvSaetze sv, BgSatzHerkunft bg) {
        this(sv, bg, null);
    }

    private static final BigDecimal ZWEI = BigDecimal.valueOf(2);
    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);

    /** Arbeitgeberanteil Sozialversicherung für einen Mitarbeiter. */
    public BigDecimal agAnteilSv(BigDecimal brutto, Mitarbeiter mitarbeiter) {
        Krankenkasse kk = mitarbeiter.getKrankenkasse();
        return agAnteilSv(brutto, mitarbeiter.getBeschaeftigungsart(),
                kk != null ? kk.getZusatzbeitragProzent() : null);
    }

    /**
     * Arbeitgeberanteil Sozialversicherung.
     *
     * @param art                Beschäftigungsart ({@code null} = regulär)
     * @param kkZusatzbeitrag    Zusatzbeitrag der Krankenkasse in Prozent ({@code null} = keiner)
     */
    public BigDecimal agAnteilSv(BigDecimal brutto, Beschaeftigungsart art, BigDecimal kkZusatzbeitrag) {
        if (brutto == null || brutto.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        Beschaeftigungsart beschaeftigung = art != null ? art : Beschaeftigungsart.REGULAER;
        if (beschaeftigung == Beschaeftigungsart.GF_SV_FREI) {
            return BigDecimal.ZERO;
        }
        BigDecimal umlagen = sv.u1().add(sv.u2()).add(sv.insolvenzgeldUmlage());
        if (beschaeftigung == Beschaeftigungsart.MINIJOB) {
            return prozentVon(brutto, sv.minijobAgKv().add(sv.minijobAgRv()).add(sv.minijobAgPauschal()).add(umlagen));
        }
        BigDecimal zusatz = kkZusatzbeitrag != null ? haelfte(kkZusatzbeitrag) : BigDecimal.ZERO;
        BigDecimal gesamtProzent = haelfte(sv.kvGesamt()).add(haelfte(sv.pvGesamt())).add(haelfte(sv.rvGesamt()))
                .add(haelfte(sv.avGesamt())).add(zusatz).add(umlagen);
        return prozentVon(brutto, gesamtProzent);
    }

    /** BG-Satz in Prozent; {@code null} ohne Satz. */
    public BigDecimal bgProzent() {
        return bg != null ? bg.prozent() : null;
    }

    /** BG-Beitrag auf das Brutto. */
    public BigDecimal bgBeitrag(BigDecimal brutto) {
        BigDecimal prozent = bgProzent();
        if (brutto == null || brutto.signum() <= 0 || prozent == null) {
            return BigDecimal.ZERO;
        }
        return prozentVon(brutto, prozent);
    }

    private static BigDecimal haelfte(BigDecimal prozent) {
        return prozent.divide(ZWEI, 4, RoundingMode.HALF_UP);
    }

    private static BigDecimal prozentVon(BigDecimal basis, BigDecimal prozent) {
        return basis.multiply(prozent).divide(HUNDERT, 2, RoundingMode.HALF_UP);
    }
}
