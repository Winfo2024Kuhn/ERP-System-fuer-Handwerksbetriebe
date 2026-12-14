package org.example.kalkulationsprogramm.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Feiertag;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Die eine Stelle für Werktage (Montag bis Freitag ohne Feiertage laut {@link FeiertagService}).
 *
 * <p>Zwei Sichten auf halbe Feiertage (z. B. Heiligabend), bewusst getrennt benannt:
 * <ul>
 *   <li><b>Fristen</b> ({@link #plusWerktage}): Ein halber Feiertag zählt als Werktag – am Vormittag wird
 *       gearbeitet, eine Rückmeldung ist möglich.</li>
 *   <li><b>Urlaub und Abwesenheits-Blöcke</b> ({@link #werktageOhneFeiertage}, {@link #werktagOhneFeiertag}):
 *       Jeder Feiertag, auch ein halber, fällt heraus – dort wird kein Urlaub abgezogen.</li>
 * </ul>
 * Feiertage werden je Zeitraum einmal geladen, nicht je Tag.
 */
@Service
@RequiredArgsConstructor
public class WerktageRechner {

    /** So viele Tage lädt {@link #plusWerktage} auf einmal; 30 Werktage passen fast immer in ein Fenster. */
    static final int LADEFENSTER_TAGE = 45;

    private final FeiertagService feiertagService;

    /**
     * Der {@code anzahl}-te Werktag nach {@code start} ({@code start} selbst zählt nicht; 0 = {@code start}).
     * Ganze Feiertage zählen nicht, halbe schon.
     */
    public LocalDate plusWerktage(LocalDate start, int anzahl) {
        if (anzahl < 0) {
            throw new IllegalArgumentException("Die Anzahl der Werktage darf nicht negativ sein.");
        }
        LocalDate tag = start;
        LocalDate geladenBis = start;
        Set<LocalDate> ganzeFeiertage = Set.of();
        int gezaehlt = 0;
        while (gezaehlt < anzahl) {
            tag = tag.plusDays(1);
            if (tag.isAfter(geladenBis)) {
                geladenBis = tag.plusDays(LADEFENSTER_TAGE - 1L);
                ganzeFeiertage = feiertage(tag, geladenBis, true);
            }
            if (istMontagBisFreitag(tag) && !ganzeFeiertage.contains(tag)) {
                gezaehlt++;
            }
        }
        return tag;
    }

    /** Montag bis Freitag ohne jeden Feiertag (auch halbe) im Zeitraum, beide Grenzen inklusive. */
    public List<LocalDate> werktageOhneFeiertage(LocalDate von, LocalDate bis) {
        Predicate<LocalDate> werktag = werktagOhneFeiertag(von, bis);
        return von.datesUntil(bis.plusDays(1)).filter(werktag).toList();
    }

    /**
     * Prüfung „Montag bis Freitag und kein (auch halber) Feiertag“ für Tage im Zeitraum – die Feiertage werden
     * einmal für den ganzen Zeitraum geladen.
     */
    public Predicate<LocalDate> werktagOhneFeiertag(LocalDate von, LocalDate bis) {
        Set<LocalDate> feiertage = feiertage(von, bis, false);
        return tag -> istMontagBisFreitag(tag) && !feiertage.contains(tag);
    }

    public static boolean istMontagBisFreitag(LocalDate tag) {
        DayOfWeek wochentag = tag.getDayOfWeek();
        return wochentag != DayOfWeek.SATURDAY && wochentag != DayOfWeek.SUNDAY;
    }

    private Set<LocalDate> feiertage(LocalDate von, LocalDate bis, boolean nurGanze) {
        return feiertagService.getFeiertageZwischen(von, bis).stream()
                .filter(f -> !nurGanze || !f.isHalbTag())
                .map(Feiertag::getDatum)
                .collect(Collectors.toSet());
    }
}
