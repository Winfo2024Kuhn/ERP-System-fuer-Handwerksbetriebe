package org.example.kalkulationsprogramm.repository;

import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.DateiStand;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DateiStandRepository extends JpaRepository<DateiStand, Long> {

    /** Neuester zuerst. Die ID zählt, nicht die Änderungszeit: PCs können eine alte Zeit mitschicken. */
    List<DateiStand> findByDateiStaendeIdOrderByIdDesc(Long dateiStaendeId);

    /** Nur Stände genau dieser Datei; eine fremde ID ergibt nichts. */
    @Query("SELECT s FROM DateiStand s WHERE s.id = :id AND s.dateiStaende.dateiname = :dateiname")
    Optional<DateiStand> findStand(@Param("id") Long id, @Param("dateiname") String dateiname);

    @Query("SELECT COUNT(s) FROM DateiStand s WHERE s.id = :id")
    long zaehle(@Param("id") Long id);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM DateiStand s WHERE s.dateiStaende.id = :dateiStaendeId")
    void loescheAlle(@Param("dateiStaendeId") Long dateiStaendeId);
}
