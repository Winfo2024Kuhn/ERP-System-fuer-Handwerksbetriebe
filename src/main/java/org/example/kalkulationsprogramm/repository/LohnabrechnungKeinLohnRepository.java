package org.example.kalkulationsprogramm.repository;

import java.util.List;

import org.example.kalkulationsprogramm.domain.LohnabrechnungKeinLohn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Vermerke „Kein Lohn in diesem Monat“. */
@Repository
public interface LohnabrechnungKeinLohnRepository extends JpaRepository<LohnabrechnungKeinLohn, Long> {

    boolean existsByMitarbeiterIdAndJahrAndMonat(Long mitarbeiterId, Integer jahr, Integer monat);

    /** Alle Vermerke eines Jahres in einer Abfrage (Lückenprüfung der Erfolgsanalyse). */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.MitarbeiterMonat(k.mitarbeiter.id, k.monat) "
            + "FROM LohnabrechnungKeinLohn k WHERE k.jahr = :jahr")
    List<MitarbeiterMonat> mitarbeiterMonate(@Param("jahr") Integer jahr);

    /** Entfernt den Vermerk; 0, wenn es keinen gab. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM LohnabrechnungKeinLohn k "
            + "WHERE k.mitarbeiter.id = :mitarbeiterId AND k.jahr = :jahr AND k.monat = :monat")
    int deleteByMitarbeiterIdAndJahrAndMonat(@Param("mitarbeiterId") Long mitarbeiterId,
            @Param("jahr") Integer jahr, @Param("monat") Integer monat);
}
