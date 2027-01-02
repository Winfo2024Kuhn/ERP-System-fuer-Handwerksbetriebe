package org.example.kalkulationsprogramm.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * Skonto: so viel Prozent Abzug bei Zahlung innerhalb von so vielen Tagen. Die eine Rechenregel für Kunden- und
 * Lieferantenrechnungen, PDF, E-Rechnung und offene Posten (rein, ohne Spring).
 *
 * @param prozent z. B. {@code 2} oder {@code 2.5}; ohne nachlaufende Nullen, damit 2 und 2,00 gleich sind
 * @param tage    Tage ab Rechnungsdatum, der letzte zählt mit; auf Lieferantenrechnungen manchmal unbekannt
 */
public record Skonto(BigDecimal prozent, Integer tage) {

    public static final Skonto KEINES = new Skonto(null, null);

    public static final BigDecimal MAX_PROZENT = BigDecimal.valueOf(20);
    public static final int MAX_TAGE = 365;
    private static final int MAX_STELLEN = 2;
    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);

    public Skonto {
        prozent = ohneNullen(prozent);
    }

    /** Nennt einen Prozentsatz über 0. */
    public boolean istVorhanden() {
        return prozent != null && prozent.signum() > 0;
    }

    /** Darf so auf einer eigenen Rechnung stehen: über 0 bis 20 %, höchstens 2 Nachkommastellen, 1 bis 365 Tage. */
    public boolean istGueltig() {
        return istProzentGueltig() && istTageGueltig();
    }

    public boolean istProzentGueltig() {
        return istVorhanden() && prozent.compareTo(MAX_PROZENT) <= 0 && prozent.scale() <= MAX_STELLEN;
    }

    public boolean istTageGueltig() {
        return tage != null && tage >= 1 && tage <= MAX_TAGE;
    }

    /** Letzter Tag mit Skonto; {@code null} ohne Datum oder Tage. */
    public LocalDate frist(LocalDate rechnungsdatum) {
        return rechnungsdatum == null || tage == null ? null : rechnungsdatum.plusDays(tage);
    }

    /** Skonto in Euro, kaufmännisch auf Cent gerundet; ohne Skonto 0. */
    public BigDecimal betrag(BigDecimal zahlbetrag) {
        return istVorhanden() ? zahlbetrag.multiply(prozent).divide(HUNDERT, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2);
    }

    /** Was mit Skonto noch zu zahlen ist. */
    public BigDecimal betragMitSkonto(BigDecimal zahlbetrag) {
        return zahlbetrag.subtract(betrag(zahlbetrag)).setScale(2, RoundingMode.HALF_UP);
    }

    /** Für den Kunden schlechter: kein Skonto, weniger Prozent oder weniger Tage. */
    public boolean istSchlechterAls(Skonto zusage) {
        return zusage.istVorhanden() && (!istVorhanden() || prozent.compareTo(zusage.prozent) < 0
                || zusage.tage != null && (tage == null || tage < zusage.tage));
    }

    /** „2“ oder „2,5“. */
    public String prozentZahl() {
        return prozent.toPlainString().replace('.', ',');
    }

    /** „2 %“ oder „2,5 %“. */
    public String prozentText() {
        return prozentZahl() + " %";
    }

    /** „2 % in 10 Tagen“, ohne Skonto „keines“. */
    public String text() {
        return istVorhanden() ? prozentText() + " in " + tageText() : "keines";
    }

    /** „10 Tagen“ oder „1 Tag“, passend nach „in“ und „innerhalb von“. */
    public String tageText() {
        return tage + (tage != null && tage == 1 ? " Tag" : " Tagen");
    }

    private static BigDecimal ohneNullen(BigDecimal wert) {
        if (wert == null) {
            return null;
        }
        BigDecimal kurz = wert.stripTrailingZeros();
        // 20 statt 2E+1; unsinnig große Eingaben bleiben, wie sie sind, und scheitern an der Prüfung
        return kurz.scale() < 0 && kurz.scale() > -10 ? kurz.setScale(0) : kurz;
    }
}
