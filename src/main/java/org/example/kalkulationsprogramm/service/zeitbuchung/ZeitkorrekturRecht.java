package org.example.kalkulationsprogramm.service.zeitbuchung;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Was der Angemeldete am PC an Zeiten ändern darf, ermittelt von {@link ZeitkorrekturRegel}. Zugleich die Antwort
 * von {@code GET /api/zeitverwaltung/zeitkorrektur-regel}.
 *
 * @param heute    der heutige Tag in Deutschland, einmal je Anfrage bestimmt
 * @param nurHeute {@code true} = nur Zeiten von {@code heute}; {@code false} = jeder Tag
 */
public record ZeitkorrekturRecht(LocalDate heute, boolean nurHeute) {

    public static final String NUR_ADMIN = "Zeiten für andere Tage als heute kann nur ein Admin ändern. "
            + "Bitte melde dich bei einem Admin.";

    /**
     * Beginn und (falls gesetzt) Ende müssen heute sein, sonst 403. Ein fehlender Beginn gilt als anderer Tag.
     */
    void pruefe(LocalDateTime beginn, LocalDateTime ende) {
        if (nurHeute && (!istHeute(beginn) || (ende != null && !istHeute(ende)))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, NUR_ADMIN);
        }
    }

    private boolean istHeute(LocalDateTime zeitpunkt) {
        return zeitpunkt != null && zeitpunkt.toLocalDate().equals(heute);
    }
}
