package org.example.kalkulationsprogramm.service.wareneingang;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.repository.LieferungRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Holt eine Kontrolle zum Ändern im Büro, gesperrt bis zum Ende der Transaktion. */
@Component
@RequiredArgsConstructor
class KontrolleSperre {

    private final LieferungRepository lieferungen;
    private final WareneingangKontrolleRepository kontrollen;
    private final EntityManager em;

    /**
     * Zählt die Fassung gleich hoch, auch wenn sich danach nur Positionen ändern. Erst der Lieferschein, dann die
     * Kontrolle: So sperrt auch {@link WareneingangSchutz}, wenn eine Kontrolle auf ein Doppel umzieht.
     *
     * @return leer, wenn die Lieferung nicht kontrolliert ist
     * @throws ResponseStatusException 409, wenn inzwischen jemand anders geändert hat oder gerade speichert
     */
    @Transactional(propagation = Propagation.MANDATORY)
    Optional<WareneingangKontrolle> hole(Long lieferungId, long version) {
        return warte(() -> {
            lieferungen.sperreAlle(List.of(lieferungId));
            Optional<WareneingangKontrolle> kontrolle = kontrollen.sperreZuLieferschein(lieferungId);
            kontrolle.ifPresent(k -> {
                if (k.getVersion() != version) {
                    throw konflikt("Die Kontrolle wurde inzwischen geändert. Bitte öffne die Lieferung neu.");
                }
                zaehleHoch(k);
            });
            return kontrolle;
        });
    }

    /**
     * Für die Lieferantenseite, die keine Fassung kennt. Vor der Reklamation aufrufen, sonst gilt deren alter Stand.
     *
     * @return leer, wenn die Reklamation von Hand angelegt ist oder es sie nicht gibt
     * @throws ResponseStatusException 409, wenn gerade jemand speichert
     */
    @Transactional(propagation = Propagation.MANDATORY)
    Optional<WareneingangKontrolle> holeZuReklamation(Long reklamationId) {
        return warte(() -> kontrollen.sperreZuReklamation(reklamationId));
    }

    /** Wer die Kontrolle noch in der alten Fassung vor sich hat, bekommt beim Speichern 409. */
    void zaehleHoch(WareneingangKontrolle kontrolle) {
        em.lock(kontrolle, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    }

    private static <T> T warte(Supplier<T> sperre) {
        try {
            return sperre.get();
        } catch (PessimisticLockingFailureException e) {
            throw konflikt("Die Kontrolle wird gerade gespeichert. Bitte versuche es gleich noch einmal.");
        }
    }

    static ResponseStatusException konflikt(String meldung) {
        return new ResponseStatusException(HttpStatus.CONFLICT, meldung);
    }
}
