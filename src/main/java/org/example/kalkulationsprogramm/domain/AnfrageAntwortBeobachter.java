package org.example.kalkulationsprogramm.domain;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostUpdate;
import lombok.extern.slf4j.Slf4j;

/**
 * Entity-Listener an {@link Email} und {@link Anfrage}: meldet {@link AnfrageVielleichtBeantwortet}, sobald eine
 * ausgehende Mail an einer Anfrage hängt oder die Anfrage abgeschlossen bzw. zum Projekt wird – egal über welchen
 * der vielen Schreibwege. So wird der Rückmelde-Termin im Kalender erledigt, ohne jeden Versandweg anzufassen.
 *
 * <p>Hibernate erzeugt den Listener über Spring (Konstruktor mit {@link Autowired}); ohne Spring (reines Hibernate)
 * bleibt er stumm. Ein Fehler beim Melden darf das Speichern nie verhindern.
 */
@Slf4j
public class AnfrageAntwortBeobachter {

    private final ApplicationEventPublisher publisher;

    public AnfrageAntwortBeobachter() {
        this(null);
    }

    @Autowired
    public AnfrageAntwortBeobachter(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @PostPersist
    @PostUpdate
    void gespeichert(Object entitaet) {
        Long anfrageId = anfrageId(entitaet);
        if (anfrageId == null || publisher == null) {
            return;
        }
        try {
            publisher.publishEvent(new AnfrageVielleichtBeantwortet(anfrageId));
        } catch (RuntimeException e) {
            log.warn("Anfrage {}: Rückmelde-Termin konnte nicht geprüft werden ({})", anfrageId,
                    e.getClass().getSimpleName());
        }
    }

    private static Long anfrageId(Object entitaet) {
        if (entitaet instanceof Email email) {
            // Nur was die Anfrage beantworten kann: eigene Mail an den Kunden, nicht die Eingangsbestätigung.
            return email.getDirection() == EmailDirection.OUT && !email.isAutomatischeBestaetigung()
                    && email.getAnfrage() != null ? email.getAnfrage().getId() : null;
        }
        if (entitaet instanceof Anfrage anfrage) {
            return anfrage.isAbgeschlossen() || anfrage.getProjekt() != null ? anfrage.getId() : null;
        }
        return null;
    }
}
