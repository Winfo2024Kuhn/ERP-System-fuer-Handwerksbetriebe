package org.example.kalkulationsprogramm.repository;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernZaehler;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NummernZaehlerRepository extends JpaRepository<NummernZaehler, Long>, NummernZaehlerErweiterung {

    /** Stand ohne Sperre, nur für Anzeige und Vorschau. */
    record Stand(long naechste, Long hoechsteVergebene) {
    }

    @Query("SELECT new org.example.kalkulationsprogramm.repository.NummernZaehlerRepository$Stand(z.naechste, z.hoechsteVergebene) "
            + "FROM NummernZaehler z WHERE z.bereich = :bereich AND z.zeitraum = :zeitraum AND z.kundeId = :kundeId")
    Optional<Stand> findeStand(@Param("bereich") NummernBereich bereich, @Param("zeitraum") String zeitraum,
            @Param("kundeId") long kundeId);
}
