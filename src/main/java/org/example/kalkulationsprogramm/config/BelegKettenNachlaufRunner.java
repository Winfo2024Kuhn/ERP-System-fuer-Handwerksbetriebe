package org.example.kalkulationsprogramm.config;

import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.beleg.BelegKettenNachlauf;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;

/**
 * Startet einmal den {@link BelegKettenNachlauf} nach dem Hochfahren im Hintergrund. In den System-Einstellungen steht
 * unter {@value #EINSTELLUNG} erst die höchste Beleg-ID beim ersten Start (nur bis dahin ist es Altbestand), danach
 * {@value #FERTIG}. Scheitert ein Beleg, versucht es der nächste Start erneut.
 *
 * <p>Abschaltbar mit {@code beleg.kette.nachlauf-on-start=false} (Tests). Nur Datenbank, keine Verbindung nach außen,
 * deshalb braucht {@code scripts/prodkopie/abschotten.sql} dafür nichts.
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "beleg.kette.nachlauf-on-start", havingValue = "true", matchIfMissing = true)
public class BelegKettenNachlaufRunner {

    static final String EINSTELLUNG = "beleg.kette.nachlauf";
    static final String FERTIG = "fertig";
    private static final String BESCHREIBUNG = "Einmalige Übernahme alter Belege mit Lieferant in die Bestellungen";

    private final BelegKettenNachlauf nachlauf;
    private final SystemSettingsService einstellungen;
    private final TaskExecutor taskExecutor;

    public BelegKettenNachlaufRunner(BelegKettenNachlauf nachlauf, SystemSettingsService einstellungen,
                                     @Qualifier("taskExecutor") TaskExecutor taskExecutor) {
        this.nachlauf = nachlauf;
        this.einstellungen = einstellungen;
        this.taskExecutor = taskExecutor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void nachDemStart() {
        try {
            taskExecutor.execute(this::laufeFallsNoetig);
        } catch (RuntimeException e) {
            log.error("[Ketten-Nachlauf] nicht gestartet: {}", e.getClass().getSimpleName());
        }
    }

    void laufeFallsNoetig() {
        try {
            String stand = einstellungen.get(EINSTELLUNG, null);
            if (FERTIG.equals(stand)) {
                return;
            }
            long bisId = grenze(stand);
            if (nachlauf.laufe(bisId)) {
                einstellungen.save(EINSTELLUNG, FERTIG, BESCHREIBUNG);
            }
        } catch (RuntimeException e) {
            // Darf den Betrieb nicht stören, beim nächsten Start neuer Versuch.
            log.error("[Ketten-Nachlauf] fehlgeschlagen: {}", e.getClass().getSimpleName());
        }
    }

    private long grenze(String stand) {
        if (stand != null && stand.matches("[0-9]{1,18}+")) {
            return Long.parseLong(stand);
        }
        long bisId = nachlauf.hoechsteBelegId();
        einstellungen.save(EINSTELLUNG, Long.toString(bisId), BESCHREIBUNG);
        return bisId;
    }
}
