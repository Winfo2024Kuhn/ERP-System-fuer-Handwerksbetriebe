package org.example.kalkulationsprogramm.service.austritt;

import java.time.Clock;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Stellt Mitarbeiter am Tag nach ihrem Austrittsdatum auf nicht aktiv ({@link AustrittRegel}): kurz nach Mitternacht und
 * beim Start, falls der Server aus war. Stellt nie jemanden auf aktiv und löscht nichts.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AustrittTageslauf {

    private final MitarbeiterRepository repository;
    private final AustrittAusfuehrung ausfuehrung;
    private final Clock clock;

    @Scheduled(cron = "0 5 0 * * *", zone = "Europe/Berlin")
    public void taeglich() {
        LocalDate heute = LocalDate.now(clock);
        for (Long id : repository.findIdsMitVergangenemAustritt(heute)) {
            try {
                if (ausfuehrung.stelleAufNichtAktiv(id, heute)) {
                    log.info("Austrittsdatum vorbei: Mitarbeiter {} ist nicht mehr aktiv", id);
                }
            } catch (RuntimeException e) {
                // Ohne Meldung der Ausnahme: Sie könnte Personendaten enthalten
                log.error("Austrittsdatum vorbei: Mitarbeiter {} nicht umgestellt ({})", id, e.getClass().getSimpleName());
            }
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void beimStart() {
        try {
            taeglich();
        } catch (RuntimeException e) {
            log.error("Austrittsdaten beim Start nicht geprüft ({})", e.getClass().getSimpleName());
        }
    }
}
