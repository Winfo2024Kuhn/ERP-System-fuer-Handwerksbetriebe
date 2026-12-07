package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LohnabrechnungFassung;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Frühere Fassungen von Lohnabrechnungen. */
public interface LohnabrechnungFassungRepository extends JpaRepository<LohnabrechnungFassung, Long> {

    /** Alle Fassungen einer Abrechnung, die neueste zuerst. Wenige je Abrechnung, deshalb ohne Seiten. */
    List<LohnabrechnungFassung> findByLohnabrechnungIdOrderByErsetztAmDescIdDesc(Long lohnabrechnungId);

    long countByLohnabrechnungId(Long lohnabrechnungId);

    /**
     * Je Abrechnung die Zahl ihrer Fassungen: [lohnabrechnungId (Long), Anzahl (Long)], nur Abrechnungen
     * mit Fassungen. Eine Abfrage für eine ganze Liste.
     */
    @Query("SELECT f.lohnabrechnung.id, COUNT(f) FROM LohnabrechnungFassung f "
            + "WHERE f.lohnabrechnung.id IN :ids GROUP BY f.lohnabrechnung.id")
    List<Object[]> anzahlJeAbrechnung(@Param("ids") Collection<Long> ids);
}
