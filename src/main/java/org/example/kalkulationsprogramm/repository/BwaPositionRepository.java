package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.BwaPosition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface BwaPositionRepository extends JpaRepository<BwaPosition, Long> {

    Optional<BwaPosition> findByIdAndBwaUploadId(Long id, Long bwaUploadId);

    /**
     * Je BWA: Anzahl Zeilen und Summe der Kosten (kumuliert, sonst Monat) – für die Liste,
     * ohne die Zeilen zu laden. Zeilen: [bwaId, anzahl, summe].
     */
    @Query("SELECT p.bwaUpload.id, COUNT(p), SUM(COALESCE(p.betragKumuliert, p.betragMonat)) "
            + "FROM BwaPosition p WHERE p.bwaUpload.id IN :ids GROUP BY p.bwaUpload.id")
    List<Object[]> summenJeBwa(@Param("ids") Collection<Long> ids);

    /**
     * Die Werte aller Zeilen der angegebenen BWAs, ohne Entitäten zu laden – Grundlage des
     * Jahreswerts im Stundensatz-Rechner (höchstens 12 Monate + Jahreswerte je Jahr).
     * Zeilen: [bwaId, kostengruppe, betragMonat, betragKumuliert, quelle].
     */
    @Query("SELECT p.bwaUpload.id, p.kostengruppe, p.betragMonat, p.betragKumuliert, p.quelle "
            + "FROM BwaPosition p WHERE p.bwaUpload.id IN :ids")
    List<Object[]> werteFuerRechner(@Param("ids") Collection<Long> ids);
}
