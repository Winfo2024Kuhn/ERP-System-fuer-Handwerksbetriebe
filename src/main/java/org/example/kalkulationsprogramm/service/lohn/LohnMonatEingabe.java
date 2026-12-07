package org.example.kalkulationsprogramm.service.lohn;

import java.time.Clock;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Locale;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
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
        pruefeMonat(jahr, monat);
    }

    /** Monat 1–12 und Jahr 2000–9999, beide Pflicht. */
    static void pruefeMonat(Integer jahr, Integer monat) {
        if (monat == null) {
            throw new UngueltigeEingabeException(MONAT_UNGUELTIG);
        }
        if (jahr == null) {
            throw new UngueltigeEingabeException(JAHR_UNGUELTIG);
        }
        pruefeFallsAngegeben(jahr, monat);
    }

    /** Wie {@link #pruefeMonat}, aber beide dürfen fehlen (erwarteter Monat beim KI-Vorschlag). */
    static void pruefeFallsAngegeben(Integer jahr, Integer monat) {
        if (monat != null && (monat < 1 || monat > 12)) {
            throw new UngueltigeEingabeException(MONAT_UNGUELTIG);
        }
        if (jahr != null && (jahr < 2000 || jahr > 9999)) {
            throw new UngueltigeEingabeException(JAHR_UNGUELTIG);
        }
    }

    /**
     * Weicht der aus der PDF gelesene Monat vom erwarteten ab? Fehlt ein gelesener Wert, nie; fehlt ein
     * erwarteter Wert, zählt nur der andere.
     */
    static boolean weichtAb(Integer gelesenJahr, Integer gelesenMonat, Integer jahr, Integer monat) {
        if (gelesenJahr == null || gelesenMonat == null) {
            return false;
        }
        return (monat != null && !monat.equals(gelesenMonat)) || (jahr != null && !jahr.equals(gelesenJahr));
    }

    /** Der laufende Monat ist erlaubt, alles danach nicht. */
    static void nichtInDerZukunft(int jahr, int monat, Clock clock) {
        if (YearMonth.of(jahr, monat).isAfter(YearMonth.now(clock))) {
            throw new UngueltigeEingabeException(IN_DER_ZUKUNFT);
        }
    }

    /** „Max Mustermann“ für Meldungen; fehlende Teile werden weggelassen. */
    static String personName(Mitarbeiter m) {
        String vorname = m.getVorname() == null ? "" : m.getVorname().trim();
        String nachname = m.getNachname() == null ? "" : m.getNachname().trim();
        return (vorname + " " + nachname).trim();
    }

    /** „März 2026“ */
    static String monatJahr(int jahr, int monat) {
        return Month.of(monat).getDisplayName(TextStyle.FULL, Locale.GERMAN) + " " + jahr;
    }
}
