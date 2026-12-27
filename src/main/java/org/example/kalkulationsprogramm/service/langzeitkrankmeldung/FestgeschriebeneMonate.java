package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;

import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Abgeschlossene Monate rund um Krankheitstage: überspringen (Programm) oder mit Klartext ablehnen (Mensch). */
@Component
@RequiredArgsConstructor
public class FestgeschriebeneMonate {

    private final MonatsSaldoService monatsSaldoService;

    public Set<YearMonth> zwischen(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        Set<YearMonth> zu = new TreeSet<>();
        for (YearMonth ym = YearMonth.from(von); !ym.isAfter(YearMonth.from(bis)); ym = ym.plusMonths(1)) {
            if (monatsSaldoService.isMonatFestgeschrieben(mitarbeiterId, ym.getYear(), ym.getMonthValue())) {
                zu.add(ym);
            }
        }
        return zu;
    }

    /** @throws ResponseStatusException 409, wenn einer der Tage in einem abgeschlossenen Monat liegt */
    public void pruefeOffen(Long mitarbeiterId, Collection<LocalDate> tage) {
        for (YearMonth ym : new TreeSet<>(tage.stream().map(YearMonth::from).toList())) {
            if (monatsSaldoService.isMonatFestgeschrieben(mitarbeiterId, ym.getYear(), ym.getMonthValue())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, String.format(
                        "Der Monat %02d/%d ist bereits festgeschrieben. Bitte zuerst den Monatsabschluss zurücksetzen.",
                        ym.getMonthValue(), ym.getYear()));
            }
        }
    }

    /** Stundenkonten der Monate dieser Tage neu rechnen lassen. */
    public void rechneNeu(Long mitarbeiterId, Collection<LocalDate> tage) {
        for (YearMonth ym : new TreeSet<>(tage.stream().map(YearMonth::from).toList())) {
            monatsSaldoService.invalidiereMonat(mitarbeiterId, ym.getYear(), ym.getMonthValue());
        }
    }
}
