package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.BelegPosition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

public interface BelegPositionRepository extends JpaRepository<BelegPosition, Long> {

    List<BelegPosition> findByBelegIdOrderBySortierungAsc(Long belegId);

    /** Zu welchen dieser Belege gibt es Positionen? Eine Abfrage für eine ganze Liste. */
    @Query("SELECT DISTINCT p.beleg.id FROM BelegPosition p WHERE p.beleg.id IN :belegIds")
    List<Long> findBelegIdsMitPositionen(@Param("belegIds") Collection<Long> belegIds);

    void deleteByBelegId(Long belegId);

    /** Positionen eines Belegs mit einem der Sätze – nur gelesen, ohne die Entität zu laden (Issue #577). */
    @Query("SELECT p.id AS id, p.mwstSatz AS mwstSatz, p.istFuerFirma AS istFuerFirma FROM BelegPosition p "
           + "WHERE p.beleg.id = :belegId AND p.mwstSatz IN :saetze ORDER BY p.id")
    List<PositionsSatz> findSaetze(@Param("belegId") Long belegId, @Param("saetze") Collection<BigDecimal> saetze);

    /**
     * Ersetzt nur den Satz, und nur wenn er noch der alte ist. {@link BelegPosition} hat keine Version: Eine gespeicherte
     * Entität würde eine gleichzeitige Firma/Privat-Auswahl am Handy überschreiben.
     */
    @Modifying
    @Query("UPDATE BelegPosition p SET p.mwstSatz = :neu WHERE p.id = :id AND p.mwstSatz = :alt")
    int ersetzeMwstSatz(@Param("id") Long id, @Param("alt") BigDecimal alt, @Param("neu") BigDecimal neu);

    interface PositionsSatz {
        Long getId();

        BigDecimal getMwstSatz();

        Boolean getIstFuerFirma();
    }
}
