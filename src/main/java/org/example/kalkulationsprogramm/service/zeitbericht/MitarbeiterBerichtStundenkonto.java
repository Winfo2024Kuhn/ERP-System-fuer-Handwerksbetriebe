package org.example.kalkulationsprogramm.service.zeitbericht;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.ZeitkontoKorrektur;
import org.example.kalkulationsprogramm.repository.ZeitkontoKorrekturRepository;
import org.example.kalkulationsprogramm.service.GesamtsaldoRechner;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Korrektur;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import static org.example.kalkulationsprogramm.service.zeitbericht.BerichtStunden.hundertstel;

/**
 * Lädt, was der Mitarbeiter-Bericht neben den Tagen für Stundenkonto und Urlaub braucht: den Stand des
 * Stundenkontos am Vortag des Zeitraums (gleiche Rechnung wie in der Zeiterfassung, {@link GesamtsaldoRechner})
 * und die nicht stornierten Zeitkonto-Korrekturen.
 */
@Component
@RequiredArgsConstructor
public class MitarbeiterBerichtStundenkonto {

    private final GesamtsaldoRechner gesamtsaldoRechner;
    private final ZeitkontoKorrekturRepository korrekturRepository;

    /** Plus-/Minusstunden seit Eintritt bis zum Vortag von {@code von}, auf Hundertstel. */
    public BigDecimal standVorher(Long mitarbeiterId, LocalDate von) {
        return hundertstel(gesamtsaldoRechner.berechneGesamtsaldo(mitarbeiterId, von.minusDays(1)));
    }

    /** Nicht stornierte Korrekturen (Stunden und Urlaub) im Zeitraum, nach Datum sortiert. */
    public List<Korrektur> korrekturen(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        if (von.isAfter(bis)) {
            return List.of();
        }
        return korrekturRepository.findByMitarbeiterIdAndDatumBetween(mitarbeiterId, von, bis).stream()
                .filter(k -> !Boolean.TRUE.equals(k.getStorniert()) && k.getDatum() != null)
                .sorted(Comparator.comparing(ZeitkontoKorrektur::getDatum)
                        .thenComparing(ZeitkontoKorrektur::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(MitarbeiterBerichtStundenkonto::korrektur)
                .toList();
    }

    private static Korrektur korrektur(ZeitkontoKorrektur k) {
        // typ ist in der Datenbank NOT NULL.
        return new Korrektur(k.getDatum(), k.getTyp(), hundertstel(k.getStunden()), k.getGrund());
    }
}
