package org.example.kalkulationsprogramm.controller;

import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.kalender.KalenderTage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Monatskalender der Zeitverwaltung am PC. Die Tageszeilen rechnet {@link KalenderTage}, die
 * Monatssummen kommen aus dem MonatsSaldo. Aus dem früheren {@code ZeitverwaltungController}
 * ausgelagert (Issue #451); Pfad und Antwort unverändert.
 */
@RestController
@RequestMapping("/api/zeitverwaltung")
@RequiredArgsConstructor
public class ZeitKalenderController {

    private final KalenderTage kalenderTage;
    private final MonatsSaldoService monatsSaldoService;

    /**
     * Kalenderdaten eines Monats: Tage mit Buchungen, Abwesenheiten, Feiertagen, Soll und Ist.
     *
     * <p>Monatssummen: einzige Quelle ist der MonatsSaldo – derselbe Rechenweg wie beim
     * Monatsabschluss, inklusive Zeitkonto-Korrekturen (eine eigene Summe über die Tageszeilen
     * ließ sie früher aus, offen und festgeschrieben zeigten dann verschiedene Differenzen).
     * {@code berechneOhneSpeichern} liefert bei festgeschriebenen Monaten den festgehaltenen
     * Stand und rechnet sonst frisch – ohne Schreibzugriff aus einem GET heraus.</p>
     */
    @GetMapping("/kalender")
    public ResponseEntity<Map<String, Object>> getKalender(
            @RequestParam Long mitarbeiterId,
            @RequestParam int jahr,
            @RequestParam int monat) {
        KalenderTage.Monat tage = kalenderTage.fuer(mitarbeiterId, YearMonth.of(jahr, monat));
        MonatsSaldo monatsSaldo = monatsSaldoService.berechneOhneSpeichern(mitarbeiterId, jahr, monat);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jahr", jahr);
        result.put("monat", monat);
        result.put("mitarbeiterId", mitarbeiterId);
        result.put("tage", tage.tage());
        result.put("sollStundenMonat", monatsSaldo.getSollStunden());
        result.put("istStundenMonat", monatsSaldo.getGesamtIst());
        result.put("korrekturStundenMonat", monatsSaldo.getKorrekturStunden());
        result.put("festgeschrieben", Boolean.TRUE.equals(monatsSaldo.getFestgeschrieben()));
        result.put("differenz", monatsSaldo.getDifferenz());
        result.put("feiertage", tage.feiertage().stream()
                .map(f -> Map.of("datum", f.getDatum().toString(), "bezeichnung", f.getBezeichnung()))
                .toList());
        return ResponseEntity.ok(result);
    }
}
