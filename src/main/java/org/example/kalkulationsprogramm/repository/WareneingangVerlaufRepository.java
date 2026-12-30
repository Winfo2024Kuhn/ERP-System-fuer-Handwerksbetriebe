package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.WareneingangVerlauf;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

/** Nur schreiben und lesen: Ändern und Löschen gibt es für den Verlauf nicht. */
public interface WareneingangVerlaufRepository extends Repository<WareneingangVerlauf, Long> {

    WareneingangVerlauf save(WareneingangVerlauf eintrag);

    Page<WareneingangVerlauf> findByKontrolle_IdOrderByAmDescIdDesc(Long kontrolleId, Pageable seite);
}
