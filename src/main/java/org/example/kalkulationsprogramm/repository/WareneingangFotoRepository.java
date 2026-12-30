package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.example.kalkulationsprogramm.domain.WareneingangFoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WareneingangFotoRepository extends JpaRepository<WareneingangFoto, Long> {

    Optional<WareneingangFoto> findByKontrolle_IdAndFotoId(Long kontrolleId, String fotoId);

    long countByKontrolle_Id(Long kontrolleId);

    /** Gehört das Bild zum Nachweis einer Kontrolle? */
    boolean existsByBild_Id(Long bildId);

    /** Nur Fotos, deren Bild es noch gibt, in der Reihenfolge der Aufnahme. */
    @Query("SELECT f FROM WareneingangFoto f JOIN FETCH f.bild b LEFT JOIN FETCH b.hochgeladenVon "
            + "WHERE f.kontrolle.id = :kontrolleId ORDER BY f.id")
    List<WareneingangFoto> findeZuKontrolle(@Param("kontrolleId") Long kontrolleId);

    @Query("SELECT f.kontrolle.lieferschein.id AS lieferungId, COUNT(f) AS anzahl FROM WareneingangFoto f "
            + "WHERE f.bild IS NOT NULL AND f.kontrolle.lieferschein.id IN :lieferungIds "
            + "GROUP BY f.kontrolle.lieferschein.id")
    List<Anzahl> zaehleJeLieferung(@Param("lieferungIds") Collection<Long> lieferungIds);

    interface Anzahl {
        Long getLieferungId();

        Long getAnzahl();
    }
}
