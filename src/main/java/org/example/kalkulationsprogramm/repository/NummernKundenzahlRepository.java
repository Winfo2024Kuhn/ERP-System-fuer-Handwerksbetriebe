package org.example.kalkulationsprogramm.repository;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernKundenzahl;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Liest nur Zahlen, keine Entities: So sieht jede Abfrage den aktuellen Stand der Datenbank. */
public interface NummernKundenzahlRepository extends JpaRepository<NummernKundenzahl, Long> {

    @Query("SELECT k.zahl FROM NummernKundenzahl k WHERE k.bereich = :bereich AND k.jahr = :jahr AND k.kundeId = :kundeId")
    Optional<Long> findeZahl(@Param("bereich") NummernBereich bereich, @Param("jahr") int jahr, @Param("kundeId") long kundeId);

    @Query("SELECT MAX(k.zahl) FROM NummernKundenzahl k WHERE k.bereich = :bereich AND k.jahr = :jahr")
    Optional<Long> findeHoechste(@Param("bereich") NummernBereich bereich, @Param("jahr") int jahr);
}
