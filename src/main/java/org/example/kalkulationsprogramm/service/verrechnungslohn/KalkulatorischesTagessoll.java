package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Kalkulatorisches Soll eines Mitarbeiters je Kalendertag und daraus Jahressoll, Feiertagsstunden
 * und Stunden je Arbeitstag für den Stundensatz-Rechner. Zwei Quellen:
 * <ul>
 *   <li>{@link #ausZeitkonto}: Vertragsversionen, an Tagen ohne Version 8 h je Werktag (sichtbare
 *       Kalkulationsannahme);</li>
 *   <li>{@link #ausWochenstunden}: produktive Stunden pro Woche des Geschäftsführers, Mo–Fr je
 *       Wochenstunden / 5, Sa/So 0 (Fachregel 11).</li>
 * </ul>
 * Rein, ohne Spring und Datenbank.
 */
final class KalkulatorischesTagessoll {

    static final BigDecimal STUNDEN_PRO_TAG_DEFAULT = new BigDecimal("8.00");
    private static final BigDecimal WERKTAGE_PRO_WOCHE = BigDecimal.valueOf(5);

    private final Function<LocalDate, BigDecimal> proTag;
    /** Stunden je Arbeitstag, wenn im Zeitraum kein Tag mit Soll über 0 liegt. */
    private final BigDecimal ersatzProArbeitstag;

    private KalkulatorischesTagessoll(Function<LocalDate, BigDecimal> proTag, BigDecimal ersatzProArbeitstag) {
        this.proTag = proTag;
        this.ersatzProArbeitstag = ersatzProArbeitstag;
    }

    static KalkulatorischesTagessoll ausZeitkonto(Map<LocalDate, ZeitkontoVersion> versionen) {
        return new KalkulatorischesTagessoll(tag -> {
            ZeitkontoVersion v = versionen.get(tag);
            if (v != null) {
                return v.getSollstundenFuerTag(tag.getDayOfWeek().getValue());
            }
            return werktag(tag) ? STUNDEN_PRO_TAG_DEFAULT : BigDecimal.ZERO;
        }, STUNDEN_PRO_TAG_DEFAULT);
    }

    static KalkulatorischesTagessoll ausWochenstunden(BigDecimal stundenProWoche) {
        BigDecimal proWerktag = stundenProWoche.divide(WERKTAGE_PRO_WOCHE, 4, RoundingMode.HALF_UP);
        return new KalkulatorischesTagessoll(tag -> werktag(tag) ? proWerktag : BigDecimal.ZERO,
                proWerktag.setScale(2, RoundingMode.HALF_UP));
    }

    BigDecimal fuer(LocalDate tag) {
        return proTag.apply(tag);
    }

    /** [Soll, ausgeklammerte Stunden] über alle Nicht-Feiertage im Zeitraum. */
    BigDecimal[] jahresSoll(LocalDate von, LocalDate bis, Set<LocalDate> feiertage, Set<LocalDate> ausgeklammert) {
        BigDecimal soll = BigDecimal.ZERO;
        BigDecimal ausgeklammerteStunden = BigDecimal.ZERO;
        for (LocalDate d = von; !d.isAfter(bis); d = d.plusDays(1)) {
            if (feiertage.contains(d)) {
                continue;
            }
            BigDecimal stunden = fuer(d);
            if (ausgeklammert.contains(d)) {
                ausgeklammerteStunden = ausgeklammerteStunden.add(stunden);
                continue;
            }
            soll = soll.add(stunden);
        }
        return new BigDecimal[]{soll.setScale(2, RoundingMode.HALF_UP), ausgeklammerteStunden.setScale(2, RoundingMode.HALF_UP)};
    }

    BigDecimal feiertagsstunden(Set<LocalDate> feiertage) {
        BigDecimal summe = BigDecimal.ZERO;
        for (LocalDate d : feiertage) {
            summe = summe.add(fuer(d));
        }
        return summe.setScale(2, RoundingMode.HALF_UP);
    }

    /** Durchschnitt je Tag mit Soll über 0, gewichtet mit den im Zeitraum gültigen Arbeitstagen. */
    BigDecimal stundenProArbeitstag(LocalDate von, LocalDate bis) {
        BigDecimal summe = BigDecimal.ZERO;
        int arbeitstage = 0;
        for (LocalDate d = von; !d.isAfter(bis); d = d.plusDays(1)) {
            BigDecimal stunden = fuer(d);
            if (stunden.signum() > 0) {
                summe = summe.add(stunden);
                arbeitstage++;
            }
        }
        if (arbeitstage == 0) {
            return ersatzProArbeitstag;
        }
        return summe.divide(BigDecimal.valueOf(arbeitstage), 2, RoundingMode.HALF_UP);
    }

    private static boolean werktag(LocalDate tag) {
        return tag.getDayOfWeek().getValue() <= 5;
    }
}
