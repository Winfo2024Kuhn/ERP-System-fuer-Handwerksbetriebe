package org.example.kalkulationsprogramm.service.organigramm;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Organigramm;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.OrganigrammRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Liest und schreibt die eine Zeile {@code organigramm}; niemand sonst schreibt sie. Läuft in der Transaktion des
 * Aufrufers.
 */
@Component
@RequiredArgsConstructor
class OrganigrammAblage {

    /** @param version nach außen ab 1, damit 0 „noch nichts gespeichert“ heißen kann */
    record Gespeichert(long version, LocalDateTime geaendertAm, String geaendertVon, OrganigrammInhalt inhalt,
            OrganigrammMerker merker) {
    }

    private final OrganigrammRepository repository;
    private final OrganigrammJson json;

    Optional<Gespeichert> lade() {
        return repository.findById(Organigramm.EINZIGE_ID).map(this::lese);
    }

    /** Wie {@link #lade()}, aber andere Schreibende warten bis zum Ende der Transaktion. */
    Optional<Gespeichert> sperre() {
        return repository.findByIdZumAendern(Organigramm.EINZIGE_ID).map(this::lese);
    }

    /**
     * Sperrt die Zeile und prüft, dass der Browser den aktuellen Stand vor sich hatte.
     *
     * @throws OrganigrammVeraltetException wenn inzwischen jemand gespeichert hat
     */
    Optional<Gespeichert> sperre(Long erwarteteVersion) {
        if (erwarteteVersion == null) {
            throw new UngueltigeEingabeException("Die Version fehlt. Lade die Seite bitte neu.");
        }
        Optional<Gespeichert> vorher = sperre();
        if (vorher.map(Gespeichert::version).orElse(0L).longValue() != erwarteteVersion) {
            throw new OrganigrammVeraltetException();
        }
        return vorher;
    }

    /**
     * @param vorher das Ergebnis von {@link #sperre(Long)}. War es leer, wird immer neu angelegt und nicht noch einmal
     *            gesucht: Eine inzwischen aufgetauchte Zeile gehört jemand anderem und würde sonst still überschrieben.
     * @throws OrganigrammVeraltetException wenn inzwischen jemand das erste Organigramm angelegt hat
     */
    Gespeichert schreibe(Optional<Gespeichert> vorher, OrganigrammInhalt inhalt, OrganigrammMerker merker, String von) {
        Organigramm zeile = vorher.isPresent() ? repository.findById(Organigramm.EINZIGE_ID).orElseThrow()
                : new Organigramm();
        zeile.setInhalt(json.schreibe(inhalt));
        zeile.setMerker(json.schreibe(merker));
        zeile.setGeaendertAm(LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS));
        zeile.setGeaendertVon(von);
        try {
            return lese(repository.saveAndFlush(zeile));
        } catch (DataIntegrityViolationException gleichzeitigAngelegt) {
            throw new OrganigrammVeraltetException();
        }
    }

    private Gespeichert lese(Organigramm o) {
        return new Gespeichert(o.getVersion() + 1, o.getGeaendertAm(), o.getGeaendertVon(), json.inhalt(o.getInhalt()),
                json.merker(o.getMerker()));
    }

    static ResponseStatusException nochKeins() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Es ist noch kein Organigramm gespeichert.");
    }
}
