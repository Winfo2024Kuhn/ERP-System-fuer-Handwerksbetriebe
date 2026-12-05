package org.example.kalkulationsprogramm.service.lohn;

import java.time.Clock;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Locale;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

/** Gemeinsame Prüfung von Mitarbeiter, Jahr und Monat für Lohn-Eingaben, mit Meldungen in Handwerker-Sprache. */
final class LohnMonatEingabe {

    static final String MONAT_UNGUELTIG = "Bitte einen Monat von 1 bis 12 wählen.";
    static final String JAHR_UNGUELTIG = "Bitte ein gültiges Jahr wählen.";
    static final String MITARBEITER_FEHLT = "Bitte einen Mitarbeiter wählen.";
    static final String IN_DER_ZUKUNFT = "Der Monat liegt in der Zukunft.";

    private LohnMonatEingabe() {
    }

    static void pruefe(Long mitarbeiterId, Integer jahr, Integer monat) {
        if (mitarbeiterId == null) {
            throw new UngueltigeEingabeException(MITARBEITER_FEHLT);
        }
        if (monat == null || monat < 1 || monat > 12) {
            throw new UngueltigeEingabeException(MONAT_UNGUELTIG);
        }
        if (jahr == null || jahr < 2000 || jahr > 9999) {
            throw new UngueltigeEingabeException(JAHR_UNGUELTIG);
        }
    }

    /** Der laufende Monat ist erlaubt, alles danach nicht. */
    static void nichtInDerZukunft(int jahr, int monat, Clock clock) {
        if (YearMonth.of(jahr, monat).isAfter(YearMonth.now(clock))) {
            throw new UngueltigeEingabeException(IN_DER_ZUKUNFT);
        }
    }

    /** „März 2026“ */
    static String monatJahr(int jahr, int monat) {
        return Month.of(monat).getDisplayName(TextStyle.FULL, Locale.GERMAN) + " " + jahr;
    }
}
