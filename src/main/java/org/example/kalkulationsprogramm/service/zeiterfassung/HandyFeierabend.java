package org.example.kalkulationsprogramm.service.zeiterfassung;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Feierabend am Handy ({@code POST /api/zeiterfassung/stop}): beendet die laufende Buchung oder trägt einen verspätet
 * angekommenen Feierabend auf einer vom Auto-Stop geschlossenen Buchung nach. Läuft in der Transaktion von
 * {@link StempelService}, nachdem der Mitarbeiter gesperrt und der Idempotenz-Schlüssel geprüft ist.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class HandyFeierabend {

    /**
     * So weit darf ein Feierabend vor dem Start der laufenden Buchung liegen, ohne dass er einer früheren Buchung
     * zugerechnet wird – Handy-Uhren gehen oft ein wenig falsch.
     */
    static final Duration UHR_ABWEICHUNG_TOLERANZ = Duration.ofMinutes(5);

    private final ZeitbuchungRepository zeitbuchungRepository;
    private final HandyBuchungBeenden beenden;

    /**
     * @param originalEndeZeit gestempelte Zeit vom Handy (ohne Netz gepuffert) oder {@code null} = jetzt
     * @throws RuntimeException ohne laufende und ohne nachtragbare Buchung, oder wenn der Feierabend zu einer früheren
     *                          Buchung gehört (Controller: 400 mit Meldung)
     */
    Map<String, Object> stempeln(Mitarbeiter mitarbeiter, LocalDateTime originalEndeZeit, String idempotencyKey) {
        Optional<Zeitbuchung> aktive = zeitbuchungRepository
                .findFirstByMitarbeiterIdAndEndeZeitIsNullOrderByStartZeitDesc(mitarbeiter.getId());
        if (aktive.isEmpty()) {
            // Kein offener Eintrag mehr – vielleicht hat der Auto-Stop die Buchung mit einer geschätzten Endezeit
            // geschlossen und dies ist der echte, nur verspätet angekommene Feierabend.
            return nachtragen(mitarbeiter, originalEndeZeit, idempotencyKey)
                    .orElseThrow(() -> new RuntimeException("Keine aktive Buchung gefunden"));
        }

        Zeitbuchung buchung = aktive.get();
        LocalDateTime endeZeit = originalEndeZeit != null ? originalEndeZeit : LocalDateTime.now();

        // Ein Feierabend VOR dem Start der laufenden Buchung gehört nicht zu ihr: Das Handy hat ihn ohne Netz
        // gestempelt, er kam aber erst an, als schon eine neue Buchung lief (z. B. am nächsten Morgen).
        if (originalEndeZeit != null && !endeZeit.isAfter(buchung.getStartZeit())) {
            Optional<Map<String, Object>> nachtrag = nachtragen(mitarbeiter, originalEndeZeit, idempotencyKey);
            if (nachtrag.isPresent()) {
                return nachtrag.get();
            }
            if (endeZeit.isBefore(buchung.getStartZeit().minus(UHR_ABWEICHUNG_TOLERANZ))) {
                log.warn("Verspäteter Stop liegt {} Min. vor Start der laufenden Buchung {} - abgelehnt",
                        Duration.between(endeZeit, buchung.getStartZeit()).toMinutes(), buchung.getId());
                throw new RuntimeException("Dieser Feierabend gehört zu einer früheren Buchung und wurde nicht "
                        + "übernommen. Die laufende Buchung bleibt bestehen. Bitte im Büro nachtragen lassen.");
            }
        }

        BigDecimal stunden = beenden.beende(buchung, endeZeit, mitarbeiter, idempotencyKey,
                "Zeiterfassung beendet (Stop-Button am Handy)", false);
        return StempelAntworten.beendet(buchung, stunden, "gestoppt");
    }

    /**
     * Trägt einen verspätet eintreffenden Feierabend auf einer schon vom Auto-Stop geschlossenen Buchung nach.
     * Ohne Netz puffert die App den Stop; bevor er ankommt, schließt {@code ZeitbuchungAutoStopService} die Buchung
     * mit der geschätzten Endezeit (Standard 20:00). Ohne Nachtrag bliebe die erfundene Zeit im Zeitkonto.
     *
     * <p>Grenzen (GoBD: die Korrektur erfindet nie Zeit hinzu):
     * <ul>
     * <li>Nur Buchungen mit {@code automatischBeendet = true} – eine vom Menschen erfasste Endezeit bleibt.</li>
     * <li>Die echte Endezeit liegt vor der geschätzten: die Buchung wird nur kürzer, nie länger.</li>
     * <li>Nur am selben Kalendertag – ein uralter Stop aus der Warteschlange fasst keine Buchung von vorgestern an.</li>
     * </ul>
     *
     * @return die Antwort („nachgetragen“) oder leer, wenn keine passende Buchung existiert
     */
    private Optional<Map<String, Object>> nachtragen(Mitarbeiter mitarbeiter, LocalDateTime originalEndeZeit,
            String idempotencyKey) {
        // Ohne Zeitstempel vom Handy wissen wir es nicht besser als der Auto-Stop.
        if (originalEndeZeit == null) {
            return Optional.empty();
        }
        LocalDate tag = originalEndeZeit.toLocalDate();
        Optional<Zeitbuchung> kandidat = zeitbuchungRepository
                .findFirstByMitarbeiterIdAndAutomatischBeendetTrueAndStartZeitBetweenOrderByStartZeitDesc(
                        mitarbeiter.getId(), tag.atStartOfDay(), tag.atTime(LocalTime.MAX));
        if (kandidat.isEmpty()) {
            return Optional.empty();
        }

        Zeitbuchung buchung = kandidat.get();
        // Der Auto-Stop setzt Markierung und Endezeit immer zusammen; fehlt die Endezeit (Altbestand), nicht raten.
        if (buchung.getEndeZeit() == null) {
            return Optional.empty();
        }
        if (!originalEndeZeit.isAfter(buchung.getStartZeit()) || !originalEndeZeit.isBefore(buchung.getEndeZeit())) {
            log.warn("Verspäteter Stop ({}) passt nicht in Buchung {} ({} - {}) von Mitarbeiter {} - kein Nachtrag",
                    originalEndeZeit, buchung.getId(), buchung.getStartZeit(), buchung.getEndeZeit(),
                    mitarbeiter.getId());
            return Optional.empty();
        }

        LocalDateTime geschaetzt = buchung.getEndeZeit();
        buchung.setAutomatischBeendet(false);
        // Erst jetzt steht die echte Endezeit fest – Büro-Einträge darin weichen. Nach dem Auto-Stop allein nicht:
        // dessen Endezeit ist nur geschätzt und darf nichts verdrängen.
        BigDecimal stunden = beenden.beende(buchung, originalEndeZeit, mitarbeiter, idempotencyKey,
                "Nachgetragener Feierabend vom Handy - ersetzt automatische Endezeit " + geschaetzt, false);
        log.info("Verspäteter Stop nachgetragen: Buchung {} von Mitarbeiter {} von {} auf {} korrigiert",
                buchung.getId(), mitarbeiter.getId(), geschaetzt, originalEndeZeit);
        return Optional.of(StempelAntworten.beendet(buchung, stunden, "nachgetragen"));
    }
}
