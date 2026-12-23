package org.example.kalkulationsprogramm.repository;

import java.util.List;

import org.example.kalkulationsprogramm.domain.NummernProtokoll;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

/**
 * Protokoll der Nummern-Einstellungen. Bewusst kein {@code JpaRepository}: Es gibt nur Anhängen und Lesen,
 * keine Methode zum Ändern oder Löschen (GoBD).
 */
public interface NummernProtokollRepository extends Repository<NummernProtokoll, Long> {

    NummernProtokoll save(NummernProtokoll eintrag);

    Page<NummernProtokoll> findAll(Pageable seite);

    /**
     * Alle Einträge in zeitlicher Reihenfolge, nur für den Export der Steuerprüfung. Wächst nur mit den
     * Änderungen an den Einstellungen, also um wenige Zeilen im Jahr.
     */
    List<NummernProtokoll> findAllByOrderByIdAsc();
}
