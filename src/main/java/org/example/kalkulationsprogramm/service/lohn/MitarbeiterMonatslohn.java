package org.example.kalkulationsprogramm.service.lohn;

import org.example.kalkulationsprogramm.domain.Lohnart;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Die eine Stelle für den wirksamen Monatslohn einer Person. Stundensatz-Rechner, Kasse (Ehegattengehalt)
 * (Ehegattengehalt), Lohnquittung und Mitarbeiter-Antwort rechnen ihn nur hier – keine zweite Rechnung.
 *
 * <ul>
 *   <li>{@link Lohnart#MONATSLOHN}: der feste Monatslohn</li>
 *   <li>{@link Lohnart#MINIJOB_GRENZE}: die Minijob-Grenze am 1. des Monats (wächst also mit jeder
 *       neuen Grenze automatisch mit)</li>
 *   <li>{@link Lohnart#STUNDENLOHN}: kein Monatslohn (leer)</li>
 * </ul>
 */
@Component
public class MitarbeiterMonatslohn {

    private final MinijobGrenzeService grenzen;
    private final Clock clock;

    public MitarbeiterMonatslohn(MinijobGrenzeService grenzen, Clock clock) {
        this.grenzen = grenzen;
        this.clock = clock;
    }

    /** Wirksamer Monatslohn im Monat; leer bei Stundenlohn, fehlendem Betrag oder fehlender Grenze. */
    public Optional<BigDecimal> fuer(Mitarbeiter mitarbeiter, YearMonth monat) {
        if (mitarbeiter == null || mitarbeiter.getLohnart() == null) {
            return Optional.empty();
        }
        return switch (mitarbeiter.getLohnart()) {
            case MONATSLOHN -> Optional.ofNullable(mitarbeiter.getFesterMonatslohn()).filter(b -> b.signum() > 0);
            case MINIJOB_GRENZE -> grenzen.betragAm(monat.atDay(1));
            case STUNDENLOHN -> Optional.empty();
        };
    }

    /** Wirksamer Monatslohn im laufenden Monat. */
    public Optional<BigDecimal> aktuell(Mitarbeiter mitarbeiter) {
        return fuer(mitarbeiter, laufenderMonat());
    }

    /** Der laufende Monat (über die austauschbare Uhr, damit Tests ihn festlegen können). */
    public YearMonth laufenderMonat() {
        return YearMonth.now(clock);
    }

    /**
     * Summe der zwölf Monatslöhne eines Jahres. Monat für Monat gerechnet, damit eine neue
     * Minijob-Grenze genau ab ihrem Monat zählt. Monate ohne Wert zählen mit 0.
     */
    public BigDecimal jahresSumme(Mitarbeiter mitarbeiter, int jahr) {
        if (!hatFestenMonatslohn(mitarbeiter)) {
            return BigDecimal.ZERO;
        }
        BigDecimal summe = BigDecimal.ZERO;
        for (int monat = 1; monat <= 12; monat++) {
            summe = summe.add(fuer(mitarbeiter, YearMonth.of(jahr, monat)).orElse(BigDecimal.ZERO));
        }
        return summe;
    }

    /** {@code true} bei Monatslohn oder Minijob-Grenze (kein Stundenlohn). */
    public static boolean hatFestenMonatslohn(Mitarbeiter mitarbeiter) {
        return mitarbeiter != null && mitarbeiter.getLohnart() != null
                && mitarbeiter.getLohnart() != Lohnart.STUNDENLOHN;
    }
}
