package org.example.kalkulationsprogramm.repository;

import java.util.List;

import org.example.kalkulationsprogramm.domain.MitarbeiterPosition;
import org.example.kalkulationsprogramm.dto.Position.PositionDto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MitarbeiterPositionRepository extends JpaRepository<MitarbeiterPosition, Long> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    /** Alle Positionen mit Anzahl der Mitarbeiter (auch ausgeschiedener) in einer Abfrage; kleine Stammdatenliste. */
    @Query("SELECT new org.example.kalkulationsprogramm.dto.Position.PositionDto(p.id, p.name, p.beschreibung, "
            + "(SELECT count(m) FROM Mitarbeiter m WHERE m.position = p)) FROM MitarbeiterPosition p")
    List<PositionDto> findMitAnzahl();
}
