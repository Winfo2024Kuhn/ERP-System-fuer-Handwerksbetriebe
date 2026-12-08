package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.FesteKosten;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FesteKostenRepository extends JpaRepository<FesteKosten, Long> {

    /**
     * Seite der festen Kosten: laufende zuerst (ohne Ende oder Ende ab {@code aktuellerMonat}),
     * dann nach Bezeichnung, dann ID (stabil über Seiten).
     */
    @Query(value = "SELECT f FROM FesteKosten f ORDER BY "
            + "CASE WHEN f.bisMonat IS NULL OR f.bisMonat >= :aktuellerMonat THEN 0 ELSE 1 END, "
            + "LOWER(f.bezeichnung), f.id",
            countQuery = "SELECT COUNT(f) FROM FesteKosten f")
    Page<FesteKosten> seite(@Param("aktuellerMonat") LocalDate aktuellerMonat, Pageable seite);

    /**
     * Einträge, die in mindestens einem Monat zwischen {@code von} und {@code bis} zählen (je der 1.
     * eines Monats). Fachlich begrenzt: nur die in diesem Zeitraum laufenden festen Kosten eines
     * Betriebs (wenige Dutzend), deshalb ohne Seiten.
     */
    @Query("SELECT f FROM FesteKosten f WHERE f.abMonat <= :bis AND (f.bisMonat IS NULL OR f.bisMonat >= :von)")
    List<FesteKosten> geltendZwischen(@Param("von") LocalDate von, @Param("bis") LocalDate bis);

    /** BWA-Konten, die schon als feste Kosten übernommen sind (für die Vorschläge). */
    @Query("SELECT DISTINCT f.bwaKontonummer FROM FesteKosten f WHERE f.bwaKontonummer IS NOT NULL")
    List<String> uebernommeneKonten();
}
