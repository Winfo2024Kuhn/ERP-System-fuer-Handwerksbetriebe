package org.example.kalkulationsprogramm.config;

import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisUebernahmeNachlauf;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.core.task.TaskExecutor;

import lombok.extern.slf4j.Slf4j;

/**
 * Startet einmal den {@link PreisUebernahmeNachlauf} (Preise aus den seit dem 16.08.2026 per Mail
 * gespeicherten Belegen). Erledigt steht in den System-Einstellungen unter {@value #EINSTELLUNG}. Läuft
 * nach dem Hochfahren im Hintergrund und blockiert den Start nicht; scheitert er, wird es beim nächsten
 * Start erneut versucht (der Nachlauf ist idempotent).
 *
 * <p><b>Reihenfolge:</b> Der Nachlauf liest die Positionen aus {@code lieferant_dokument_position}, die der
 * {@link LieferantDokumentPositionNachtragRunner} für ältere Belege erst nachträgt. Beide laufen im
 * Thread-Pool, {@code @Order} legt nur die Übergabe fest, nicht das Ende. Deshalb läuft der Nachlauf nur,
 * wenn der Merker des Nachtrags ({@value LieferantDokumentPositionNachtragRunner#EINSTELLUNG}) fertig meldet;
 * sonst wird nichts gemerkt und er versucht es beim nächsten Start erneut.
 *
 * <p>Abschaltbar mit {@code preisuebernahme.nachlauf-on-start=false} (Tests). Keine Verbindung nach
 * außen – deshalb braucht {@code scripts/prodkopie/abschotten.sql} dafür nichts.
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "preisuebernahme.nachlauf-on-start", havingValue = "true", matchIfMissing = true)
public class PreisUebernahmeNachlaufRunner {

    static final String EINSTELLUNG = "preisuebernahme.nachlauf-16-08.fertig";

    private final PreisUebernahmeNachlauf nachlauf;
    private final SystemSettingsService einstellungen;
    private final TaskExecutor taskExecutor;

    public PreisUebernahmeNachlaufRunner(PreisUebernahmeNachlauf nachlauf, SystemSettingsService einstellungen,
            @Qualifier("taskExecutor") TaskExecutor taskExecutor) {
        this.nachlauf = nachlauf;
        this.einstellungen = einstellungen;
        this.taskExecutor = taskExecutor;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Order(195) // nur die Reihenfolge der Übergabe an den Thread-Pool – kein Warten auf den Nachtrag (190)
    public void nachDemStart() {
        taskExecutor.execute(this::laufeFallsNoetig);
    }

    /** @return {@code true}, wenn der Nachlauf gelaufen ist */
    public boolean laufeFallsNoetig() {
        try {
            if ("true".equalsIgnoreCase(String.valueOf(einstellungen.get(EINSTELLUNG, "false")).trim())) {
                return false;
            }
            if (!positionenNachtragFertig()) {
                // Der Nachtrag läuft parallel im Thread-Pool; ohne seine Positionen fehlten Preise.
                log.info("[Preis-Nachlauf] Positionen-Nachtrag noch nicht fertig – nächster Versuch beim nächsten Start.");
                return false;
            }
            int uebernommen = nachlauf.laufe();
            einstellungen.save(EINSTELLUNG, "true",
                    "Einmalige Preisübernahme aus den Belegen seit dem 16.08.2026 erledigt");
            log.info("[Preis-Nachlauf] Fertig: {} Preise übernommen.", uebernommen);
            return true;
        } catch (Exception e) {
            // Darf den Betrieb nicht stören – beim nächsten Start neuer Versuch.
            log.error("[Preis-Nachlauf] fehlgeschlagen: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    private boolean positionenNachtragFertig() {
        String wert = einstellungen.get(LieferantDokumentPositionNachtragRunner.EINSTELLUNG, "0");
        try {
            return Integer.parseInt(wert == null ? "0" : wert.trim())
                    >= LieferantDokumentPositionNachtragRunner.NACHTRAG_VERSION;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
