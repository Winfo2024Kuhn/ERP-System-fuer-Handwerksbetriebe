package org.example.kalkulationsprogramm.config;

import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.textbezug.TextbezugNachlauf;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;

import lombok.extern.slf4j.Slf4j;

/**
 * Startet einmal den {@link TextbezugNachlauf} (alte E-Rechnungen ohne Nummern im PDF-Text suchen).
 * Erledigt steht in den System-Einstellungen unter {@value #EINSTELLUNG}. Läuft nach dem Hochfahren im
 * Hintergrund, im selben Thread wie die laufende Suche. Bleibt er unvollständig
 * ({@link TextbezugNachlauf.Ergebnis#vollstaendig}), wird er beim nächsten Start wiederholt.
 *
 * <p>Abschaltbar mit {@code lieferant.textbezug.nachlauf-on-start=false} (Tests). Keine KI und keine
 * Verbindung nach außen – deshalb braucht {@code scripts/prodkopie/abschotten.sql} dafür nichts.
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "lieferant.textbezug.nachlauf-on-start", havingValue = "true", matchIfMissing = true)
public class TextbezugNachlaufRunner {

    static final String EINSTELLUNG = "lieferant.textbezug.nachlauf.fertig";

    private final TextbezugNachlauf nachlauf;
    private final SystemSettingsService einstellungen;
    private final TaskExecutor taskExecutor;

    public TextbezugNachlaufRunner(TextbezugNachlauf nachlauf, SystemSettingsService einstellungen,
            @Qualifier("textbezugExecutor") TaskExecutor taskExecutor) {
        this.nachlauf = nachlauf;
        this.einstellungen = einstellungen;
        this.taskExecutor = taskExecutor;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Order(205) // nach dem Neu-Verknüpfen (200) übergeben, wartet aber nicht darauf
    public void nachDemStart() {
        try {
            taskExecutor.execute(this::laufeFallsNoetig);
        } catch (TaskRejectedException e) {
            log.warn("[Textbezug-Nachlauf] nicht gestartet: {}", e.getClass().getSimpleName());
        }
    }

    /** @return {@code true}, wenn der Nachlauf vollständig gelaufen ist */
    public boolean laufeFallsNoetig() {
        try {
            if ("true".equalsIgnoreCase(String.valueOf(einstellungen.get(EINSTELLUNG, "false")).trim())) {
                return false;
            }
            var ergebnis = nachlauf.laufe();
            log.info("[Textbezug-Nachlauf] {} E-Rechnungen geprüft: {} zugeordnet, {} offen, {} ohne möglichen Beleg,"
                    + " {} ohne Datei, {} nicht lesbar, {} Fehler.", ergebnis.geprueft(), ergebnis.zugeordnet(),
                    ergebnis.offen(), ergebnis.ohneBeleg(), ergebnis.dateiFehlt(), ergebnis.nichtLesbar(),
                    ergebnis.fehler());
            if (!ergebnis.vollstaendig()) {
                log.warn("[Textbezug-Nachlauf] Nicht vollständig, wird beim nächsten Start wiederholt.");
                return false;
            }
            einstellungen.save(EINSTELLUNG, "true",
                    "Einmalige Suche nach Auftragsnummern im PDF-Text alter E-Rechnungen erledigt");
            return true;
        } catch (RuntimeException e) {
            // Darf den Betrieb nicht stören – beim nächsten Start neuer Versuch.
            log.error("[Textbezug-Nachlauf] fehlgeschlagen: {}", e.getClass().getSimpleName());
            return false;
        }
    }
}
