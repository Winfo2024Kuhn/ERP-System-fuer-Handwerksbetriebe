package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.MonatsSaldoRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Stand des Stundenkontos (Überstunden/Minusstunden) eines Mitarbeiters an einem Stichtag.
 * <p>
 * Startpunkt ist das Eintrittsdatum, ohne Eintritt die erste Zeitbuchung, ohne beides der 1. Januar
 * des Stichtag-Jahres. Volle Monate kommen aus dem gespeicherten Monats-Saldo (festgeschrieben oder
 * gültiger Cache), sonst frisch gerechnet ohne Speichern. Angebrochene Monate (Eintritt mitten im
 * Monat, Stichtag vor Monatsende) werden tagesgenau gerechnet – außer der Monat ist festgeschrieben,
 * dann gilt der eingefrorene Stand. Geschäftsführer führen kein Stundenkonto (immer 0).
 * Liest nur, schreibt nie in den Cache.
 */
@Service
@RequiredArgsConstructor
public class GesamtsaldoRechner {

    private final MitarbeiterRepository mitarbeiterRepository;
    private final ZeitbuchungRepository zeitbuchungRepository;
    private final MonatsSaldoRepository monatsSaldoRepository;
    private final MonatsSaldoBerechnung berechnung;
    private final TagesSollService tagesSollService;

    /**
     * Berechnet den tatsächlichen Gesamtsaldo von Beginn bis einschließlich {@code bisDatum} unter
     * Einbeziehung aller Zeitbuchungen, Abwesenheiten, Feiertagsgutschriften und aktiver Korrekturbuchungen.
     */
    @Transactional(readOnly = true)
    public BigDecimal berechneGesamtsaldo(Long mitarbeiterId, LocalDate bisDatum) {
        if (mitarbeiterId == null || bisDatum == null) {
            return BigDecimal.ZERO;
        }
        Mitarbeiter mitarbeiter = mitarbeiterRepository.findById(mitarbeiterId).orElse(null);
        if (mitarbeiter == null || Boolean.TRUE.equals(mitarbeiter.getIstGeschaeftsfuehrer())) {
            return BigDecimal.ZERO;
        }
        LocalDate startDatum = startDatum(mitarbeiterId, mitarbeiter, bisDatum);
        if (bisDatum.isBefore(startDatum)) {
            return BigDecimal.ZERO;
        }

        YearMonth startYM = YearMonth.from(startDatum);
        YearMonth endYM = YearMonth.from(bisDatum);
        BigDecimal gesamtIst = BigDecimal.ZERO;
        BigDecimal gesamtSoll = BigDecimal.ZERO;

        for (YearMonth ym = startYM; !ym.isAfter(endYM); ym = ym.plusMonths(1)) {
            boolean istErsterMonat = ym.equals(startYM) && startDatum.getDayOfMonth() > 1;
            boolean istLetzterMonat = ym.equals(endYM) && bisDatum.getDayOfMonth() < ym.lengthOfMonth();

            Optional<MonatsSaldo> cached = monatsSaldoRepository.findByMitarbeiterIdAndJahrAndMonat(
                    mitarbeiterId, ym.getYear(), ym.getMonthValue());
            boolean festgeschrieben = cached.map(ms -> Boolean.TRUE.equals(ms.getFestgeschrieben())).orElse(false);

            if (!festgeschrieben && (istErsterMonat || istLetzterMonat)) {
                LocalDate monatVon = istErsterMonat ? startDatum : ym.atDay(1);
                LocalDate monatBis = istLetzterMonat ? bisDatum : ym.atEndOfMonth();
                gesamtIst = gesamtIst.add(berechnung.istImZeitraum(mitarbeiterId, monatVon, monatBis));
                gesamtSoll = gesamtSoll.add(tagesSollService.periodenSollSumme(mitarbeiterId, monatVon, monatBis));
            } else {
                final YearMonth monat = ym;
                MonatsSaldo ms = cached.filter(s -> Boolean.TRUE.equals(s.getGueltig()))
                        .orElseGet(() -> berechnung.berechne(mitarbeiterId, monat.getYear(), monat.getMonthValue()));
                gesamtIst = gesamtIst.add(ms.getGesamtIst());
                gesamtSoll = gesamtSoll.add(ms.getSollStunden());
            }
        }
        return gesamtIst.subtract(gesamtSoll);
    }

    private LocalDate startDatum(Long mitarbeiterId, Mitarbeiter mitarbeiter, LocalDate bisDatum) {
        if (mitarbeiter.getEintrittsdatum() != null) {
            return mitarbeiter.getEintrittsdatum();
        }
        return zeitbuchungRepository.findFirstByMitarbeiterIdOrderByStartZeitAsc(mitarbeiterId)
                .map(b -> b.getStartZeit().toLocalDate())
                .orElse(LocalDate.of(bisDatum.getYear(), 1, 1));
    }
}
