package org.example.kalkulationsprogramm.service.zeiterfassung;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.example.kalkulationsprogramm.service.ZeitkontoKorrekturService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Teil „gesamt“ des Saldos für Handy-App und Büro ({@link ZeiterfassungSaldoService}): Ist, Soll und Plus/Minus
 * vom Eintritt (sonst erste Buchung, sonst Jahresanfang) bis heute bzw. Jahresende. Volle Monate kommen aus dem
 * MonatsSaldo-Cache, angebrochene Rand-Monate werden aus den Quelldaten gerechnet. {@code geprueftBis} ist das Ende
 * der lückenlos festgeschriebenen Monate. Läuft in der Lese-Transaktion des Aufrufers.
 */
@Component
@RequiredArgsConstructor
class HandyGesamtsaldo {

    private final ZeitbuchungRepository zeitbuchungRepository;
    private final AbwesenheitRepository abwesenheitRepository;
    private final TagesSollService tagesSollService;
    private final ZeitkontoKorrekturService zeitkontoKorrekturService;
    private final MonatsSaldoService monatsSaldoService;

    /**
     * @param jahr           ausgewähltes Jahr
     * @param gesamtBisHeute {@code true} (Handy-App): immer bis heute; sonst bis heute im laufenden Jahr, in
     *                       vergangenen Jahren bis zum 31.12.
     */
    Map<String, Object> berechne(Mitarbeiter mitarbeiter, int jahr, Boolean gesamtBisHeute) {
        LocalDate heute = LocalDate.now();
        LocalDate startDatum = startDatum(mitarbeiter, jahr);
        LocalDate endDatum = Boolean.TRUE.equals(gesamtBisHeute) || jahr == heute.getYear()
                ? heute : LocalDate.of(jahr, 12, 31);

        BigDecimal gesamtIst = BigDecimal.ZERO;
        BigDecimal gesamtSoll = BigDecimal.ZERO;
        YearMonth startYM = YearMonth.from(startDatum);
        YearMonth endYM = YearMonth.from(endDatum);
        LocalDate geprueftBis = null;
        boolean lueckenlos = true;
        for (YearMonth ym = startYM; !ym.isAfter(endYM); ym = ym.plusMonths(1)) {
            MonatsSaldo ms = monatsSaldoService.getOrBerechne(mitarbeiter.getId(), ym.getYear(), ym.getMonthValue());
            // Nur der erste und der letzte Monat können angebrochen sein.
            boolean istErsterMonat = ym.equals(startYM) && startDatum.getDayOfMonth() > 1;
            boolean istLetzterMonat = ym.equals(endYM) && endDatum.getDayOfMonth() < ym.lengthOfMonth();

            boolean festgeschrieben = Boolean.TRUE.equals(ms.getFestgeschrieben());
            if (lueckenlos && festgeschrieben) {
                geprueftBis = ym.atEndOfMonth();
            } else {
                lueckenlos = false;
            }

            if (!festgeschrieben && (istErsterMonat || istLetzterMonat)) {
                LocalDate monatVon = istErsterMonat ? startDatum : ym.atDay(1);
                LocalDate monatBis = istLetzterMonat ? endDatum : ym.atEndOfMonth();
                gesamtIst = gesamtIst.add(anteiligerMonatIst(mitarbeiter.getId(), monatVon, monatBis));
                gesamtSoll = gesamtSoll.add(tagesSollService.periodenSollSumme(mitarbeiter.getId(), monatVon, monatBis));
            } else {
                gesamtIst = gesamtIst.add(ms.getGesamtIst());
                gesamtSoll = gesamtSoll.add(ms.getSollStunden());
            }
        }

        Map<String, Object> gesamt = new LinkedHashMap<>();
        gesamt.put("istStunden", gesamtIst);
        gesamt.put("sollStunden", gesamtSoll);
        gesamt.put("saldo", gesamtIst.subtract(gesamtSoll));
        gesamt.put("startDatum", startDatum.toString());
        gesamt.put("endDatum", endDatum.toString());
        gesamt.put("geprueftBis", geprueftBis != null ? geprueftBis.toString() : null);
        gesamt.put("vorlaeufig", geprueftBis == null || geprueftBis.isBefore(endDatum));
        return gesamt;
    }

    /** Eintrittsdatum, sonst Tag der ersten Buchung, sonst 1. Januar des Jahres. */
    private LocalDate startDatum(Mitarbeiter mitarbeiter, int jahr) {
        if (mitarbeiter.getEintrittsdatum() != null) {
            return mitarbeiter.getEintrittsdatum();
        }
        Optional<Zeitbuchung> ersteBuchung = zeitbuchungRepository
                .findFirstByMitarbeiterIdOrderByStartZeitAsc(mitarbeiter.getId());
        return ersteBuchung.map(b -> b.getStartZeit().toLocalDate()).orElse(LocalDate.of(jahr, 1, 1));
    }

    /**
     * Ist-Stunden eines angebrochenen Monats aus den Quelldaten: Arbeit ohne Pausen, Ist-Gutschrift aus
     * Abwesenheiten (ohne Zeitausgleich, wie {@code MonatsSaldoService}), Feiertagsgutschrift und Korrekturen.
     *
     * @param von Startdatum (inklusiv)
     * @param bis Enddatum (inklusiv)
     */
    BigDecimal anteiligerMonatIst(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        LocalDateTime vonDT = von.atStartOfDay();
        LocalDateTime bisDT = bis.atTime(23, 59, 59);

        BigDecimal istStunden = zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(mitarbeiterId, vonDT, bisDT)
                .stream()
                .filter(b -> b.getTyp() != BuchungsTyp.PAUSE)
                .filter(b -> b.getAnzahlInStunden() != null)
                .map(Zeitbuchung::getAnzahlInStunden)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal abwesenheitsStunden = abwesenheitRepository.sumIstGutschriftStunden(mitarbeiterId, von, bis);
        if (abwesenheitsStunden == null) {
            abwesenheitsStunden = BigDecimal.ZERO;
        }
        BigDecimal feiertagsStunden = tagesSollService.feiertagsGutschriftSumme(mitarbeiterId, von, bis);
        BigDecimal korrekturStunden = zeitkontoKorrekturService.summiereAktiveKorrekturenImZeitraum(mitarbeiterId, von, bis);

        return istStunden.add(abwesenheitsStunden).add(feiertagsStunden).add(korrekturStunden);
    }
}
