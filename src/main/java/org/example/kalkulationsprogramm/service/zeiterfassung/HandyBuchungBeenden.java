package org.example.kalkulationsprogramm.service.zeiterfassung;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.ErfassungsQuelle;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.ZeitbuchungAuditService;
import org.example.kalkulationsprogramm.service.ZeitbuchungUeberschneidungService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Beendet eine Handy-Buchung zu einer Endezeit – beim Feierabend, beim nachgetragenen Feierabend und wenn eine neue
 * Buchung die laufende ablöst. Reihenfolge (GoBD): Endezeit und Stunden setzen, Version erhöhen, Audit mit der neuen
 * Version, speichern, MonatsSaldo des Monats verwerfen, dann weichen Büro-Einträge im jetzt feststehenden Zeitraum
 * („Handy gewinnt“). Läuft in der Transaktion des Aufrufers, der den Mitarbeiter gesperrt hält.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class HandyBuchungBeenden {

    private final ZeitbuchungRepository zeitbuchungRepository;
    private final ZeitbuchungAuditService auditService;
    private final MonatsSaldoService monatsSaldoService;
    private final ZeitbuchungUeberschneidungService ueberschneidungService;

    /**
     * @param ende            gewünschte Endezeit; liegt sie nicht nach dem Start (Handy-Uhr geht etwas nach), endet die
     *                        Buchung eine Minute nach dem Start
     * @param stopSchluessel  Idempotenz-Schlüssel des Feierabends, sonst {@code null}
     * @param grund           Text fürs Protokoll
     * @param sofortSchreiben {@code true}: {@code saveAndFlush} – nötig, wenn gleich danach eine neue offene Buchung
     *                        gespeichert wird (eindeutiger Index „eine offene Buchung je Mitarbeiter“)
     * @return die gebuchten Stunden
     */
    BigDecimal beende(Zeitbuchung buchung, LocalDateTime ende, Mitarbeiter mitarbeiter, String stopSchluessel,
            String grund, boolean sofortSchreiben) {
        LocalDateTime endeZeit = ende;
        if (!endeZeit.isAfter(buchung.getStartZeit())) {
            log.warn("endeZeit ({}) <= startZeit ({}) für Buchung {} (Mitarbeiter {}) - korrigiere auf startZeit + 1 Min",
                    endeZeit, buchung.getStartZeit(), buchung.getId(), mitarbeiter.getId());
            endeZeit = buchung.getStartZeit().plusMinutes(1);
        }
        buchung.setEndeZeit(endeZeit);
        if (stopSchluessel != null && !stopSchluessel.isBlank()) {
            buchung.setStopIdempotencyKey(stopSchluessel);
        }
        BigDecimal stunden = BigDecimal.valueOf(Duration.between(buchung.getStartZeit(), endeZeit).toMinutes())
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        buchung.setAnzahlInStunden(stunden);

        // Erst Version erhöhen, dann protokollieren – sonst verletzt der Audit-Eintrag den eindeutigen Index,
        // weil Version 1 schon vom Start existiert.
        buchung.markiereAlsGeaendert(mitarbeiter);
        auditService.protokolliereAenderung(buchung, mitarbeiter, ErfassungsQuelle.MOBILE_APP, grund);
        if (sofortSchreiben) {
            zeitbuchungRepository.saveAndFlush(buchung);
        } else {
            zeitbuchungRepository.save(buchung);
        }
        monatsSaldoService.invalidiereFuerDateTime(mitarbeiter.getId(), buchung.getStartZeit());
        if (!ZeitbuchungUeberschneidungService.istBueroEintrag(buchung)) {
            ueberschneidungService.nachHandyBuchung(buchung, mitarbeiter);
        }
        return stunden;
    }
}
