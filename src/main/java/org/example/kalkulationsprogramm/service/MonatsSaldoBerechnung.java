package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.KorrekturTyp;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.repository.ZeitkontoKorrekturRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;

/**
 * Rechnet Stunden eines Mitarbeiters aus den Quelldaten (Zeitbuchungen ohne Pausen, Abwesenheiten mit
 * Ist-Gutschrift, Feiertagsgutschrift, aktive Stundenkorrekturen). Liest nur, speichert nichts und kennt
 * weder Cache noch Abschluss – das ist die eine Rechnung, die {@link MonatsSaldoService},
 * {@link GesamtsaldoRechner} und {@link MonatsabschlussService} gemeinsam nutzen.
 */
@Component
@RequiredArgsConstructor
public class MonatsSaldoBerechnung {

    private final ZeitbuchungRepository zeitbuchungRepository;
    private final AbwesenheitRepository abwesenheitRepository;
    private final ZeitkontoKorrekturRepository korrekturRepository;
    private final ZeitkontoService zeitkontoService;
    private final TagesSollService tagesSollService;

    /**
     * Berechnet den Monat aus den Quelldaten. Gibt ein transientes (nicht gespeichertes) Objekt zurück,
     * Soll-Stunden aus dem Zeitkonto des ganzen Monats.
     */
    public MonatsSaldo berechne(Long mitarbeiterId, int jahr, int monat) {
        YearMonth zeitraum = YearMonth.of(jahr, monat);
        LocalDate ersterTag = zeitraum.atDay(1);
        LocalDate letzterTag = zeitraum.atEndOfMonth();

        BigDecimal istStunden = arbeitsStunden(mitarbeiterId, ersterTag, letzterTag);
        BigDecimal sollStunden = zeitkontoService.berechneSollstundenFuerMonat(mitarbeiterId, jahr, monat);

        MonatsSaldo saldo = new MonatsSaldo();
        saldo.setJahr(jahr);
        saldo.setMonat(monat);
        saldo.setIstStunden(istStunden);
        saldo.setSollStunden(sollStunden);
        saldo.setAbwesenheitsStunden(abwesenheitsStunden(mitarbeiterId, ersterTag, letzterTag));
        saldo.setFeiertagsStunden(tagesSollService.feiertagsGutschriftSumme(mitarbeiterId, ersterTag, letzterTag));
        saldo.setKorrekturStunden(korrekturStunden(mitarbeiterId, ersterTag, letzterTag));
        saldo.setGueltig(true);
        saldo.setBerechnetAm(LocalDateTime.now());
        return saldo;
    }

    /**
     * Gesamt-Ist eines Teilzeitraums (z. B. angebrochener Monat): Arbeit + Abwesenheit + Feiertage + Korrekturen,
     * dieselben Regeln wie {@link #berechne}.
     */
    public BigDecimal istImZeitraum(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        return arbeitsStunden(mitarbeiterId, von, bis)
                .add(abwesenheitsStunden(mitarbeiterId, von, bis))
                .add(tagesSollService.feiertagsGutschriftSumme(mitarbeiterId, von, bis))
                .add(korrekturStunden(mitarbeiterId, von, bis));
    }

    /** Ist-Stunden aus Zeitbuchungen (ohne PAUSE, ohne offene Buchungen). */
    private BigDecimal arbeitsStunden(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        return zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(
                        mitarbeiterId, von.atStartOfDay(), bis.atTime(23, 59, 59)).stream()
                .filter(b -> b.getTyp() != BuchungsTyp.PAUSE)
                .filter(b -> b.getAnzahlInStunden() != null)
                .map(Zeitbuchung::getAnzahlInStunden)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Ist-Gutschrift aus Abwesenheiten (ohne Zeitausgleich – der baut Überstunden ab). */
    private BigDecimal abwesenheitsStunden(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        BigDecimal stunden = abwesenheitRepository.sumIstGutschriftStunden(mitarbeiterId, von, bis);
        return stunden == null ? BigDecimal.ZERO : stunden;
    }

    /** Nur Korrekturen vom Typ STUNDEN, nicht storniert, Datum im Zeitraum. */
    private BigDecimal korrekturStunden(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        return korrekturRepository.findByMitarbeiterIdAndDatumBetween(mitarbeiterId, von, bis).stream()
                .filter(k -> !Boolean.TRUE.equals(k.getStorniert()))
                .filter(k -> k.getTyp() == KorrekturTyp.STUNDEN)
                .map(k -> k.getStunden() != null ? k.getStunden() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
