package org.example.kalkulationsprogramm.service.terminkalender.geburtstag;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.example.kalkulationsprogramm.domain.SichtBereich;
import org.example.kalkulationsprogramm.dto.kalender.GeburtstagDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.GeburtstagAbfrage;
import org.example.kalkulationsprogramm.repository.GeburtstagAbfrage.Treffer;
import org.example.kalkulationsprogramm.service.sichtregel.SichtBetrachter;
import org.example.kalkulationsprogramm.service.sichtregel.SichtRegeln;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Geburtstage für Kalender (PC) und Handy: höchstens 100 Tage je Abfrage, ohne Geburtsjahr und Alter.
 * Wer welche Geburtstage sieht, regeln {@link SichtBereich#KALENDER_GEBURTSTAG_MITARBEITER} (den eigenen sieht
 * jeder) und {@link SichtBereich#KALENDER_GEBURTSTAG_KONTAKTE} (Kunden und Lieferanten-Ansprechpartner).
 * Geburtstage werden nie protokolliert.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GeburtstagsKalender {

    static final int MAX_TAGE = 100;
    static final String MELDUNG_ZU_LANG = "Bitte höchstens 100 Tage auf einmal abfragen.";
    static final String MELDUNG_REIHENFOLGE = "‚Von‘ darf nicht nach ‚Bis‘ liegen.";

    private static final Comparator<GeburtstagDto> REIHENFOLGE = Comparator.comparing(GeburtstagDto::datum)
            .thenComparing(GeburtstagDto::name, String.CASE_INSENSITIVE_ORDER);

    private final GeburtstagAbfrage abfrage;
    private final SichtRegeln sichtRegeln;

    public List<GeburtstagDto> geburtstage(LocalDate von, LocalDate bis, SichtBetrachter betrachter) {
        pruefe(von, bis);
        SichtRegeln.Sichten sichten = sichtRegeln.fuer(betrachter);
        List<GeburtstagDto> ergebnis = new ArrayList<>();
        LocalDate abschnittVon = von;
        while (!abschnittVon.isAfter(bis)) {
            // Je Kalenderjahr ein Bereich: beim Jahreswechsel zwei Abfragen.
            LocalDate jahresEnde = abschnittVon.withDayOfYear(abschnittVon.lengthOfYear());
            LocalDate abschnittBis = bis.isBefore(jahresEnde) ? bis : jahresEnde;
            for (Treffer t : abfrage.zwischen(schluessel(abschnittVon), bisSchluessel(abschnittBis))) {
                LocalDate tag = MonthDay.from(t.geburtstag()).atYear(abschnittVon.getYear());
                if (!tag.isBefore(abschnittVon) && !tag.isAfter(abschnittBis) && darfSehen(sichten, t)) {
                    ergebnis.add(new GeburtstagDto(tag, t.art().name(), t.name(), t.firma(),
                            t.mitarbeiterId(), t.kundeId(), t.lieferantId()));
                }
            }
            abschnittVon = abschnittBis.plusDays(1);
        }
        ergebnis.sort(REIHENFOLGE);
        return ergebnis;
    }

    private static void pruefe(LocalDate von, LocalDate bis) {
        if (von == null || bis == null) {
            throw new UngueltigeEingabeException("Bitte ‚Von‘ und ‚Bis‘ angeben.");
        }
        if (von.isAfter(bis)) {
            throw new UngueltigeEingabeException(MELDUNG_REIHENFOLGE);
        }
        if (ChronoUnit.DAYS.between(von, bis) + 1 > MAX_TAGE) {
            throw new UngueltigeEingabeException(MELDUNG_ZU_LANG);
        }
    }

    private static boolean darfSehen(SichtRegeln.Sichten sichten, Treffer t) {
        return t.art() == GeburtstagArt.MITARBEITER
                ? sichten.darfSehen(SichtBereich.KALENDER_GEBURTSTAG_MITARBEITER, t.mitarbeiterId())
                : sichten.darfSehen(SichtBereich.KALENDER_GEBURTSTAG_KONTAKTE, null);
    }

    private static int schluessel(LocalDate tag) {
        return tag.getMonthValue() * 100 + tag.getDayOfMonth();
    }

    /** Endet der Bereich im Nicht-Schaltjahr am 28.02., gehören die 29.02.-Geburtstage dazu. */
    private static int bisSchluessel(LocalDate tag) {
        boolean letzterFebruarTag = tag.getMonthValue() == 2 && tag.getDayOfMonth() == 28 && !tag.isLeapYear();
        return letzterFebruarTag ? 229 : schluessel(tag);
    }
}
