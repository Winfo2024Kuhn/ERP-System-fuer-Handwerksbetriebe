package org.example.kalkulationsprogramm.repository;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.OrganigrammStand;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammStandZeile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrganigrammStandRepository extends JpaRepository<OrganigrammStand, Long> {

    /** Eine Seite der Liste ohne die großen Inhalte, neueste zuerst. */
    @Query(value = "SELECT new org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammStandZeile(s.id, s.nummer, "
            + "s.erstelltAm, s.erstelltVon, s.notiz, s.anzahlKarten, s.format, s.ausrichtung) FROM OrganigrammStand s "
            + "ORDER BY s.nummer DESC", countQuery = "SELECT count(s) FROM OrganigrammStand s")
    Page<OrganigrammStandZeile> findZeilen(Pageable seite);

    Optional<OrganigrammStand> findFirstByOrderByNummerDesc();
}
