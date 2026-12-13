package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.KiTagesverbrauch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Tageszähler der KI-Aufrufe je Funktion ({@code ki_tagesverbrauch}). */
public interface KiTagesverbrauchRepository
        extends JpaRepository<KiTagesverbrauch, KiTagesverbrauch.Schluessel>, KiTagesverbrauchRepositoryErweiterung {

    @Query("SELECT v.anzahl FROM KiTagesverbrauch v WHERE v.funktion = :funktion AND v.tag = :tag")
    Optional<Integer> anzahlAm(@Param("funktion") String funktion, @Param("tag") LocalDate tag);

    @Query("SELECT COALESCE(SUM(v.anzahl), 0) FROM KiTagesverbrauch v WHERE v.funktion = :funktion AND v.tag >= :ab")
    long summeAb(@Param("funktion") String funktion, @Param("ab") LocalDate ab);
}
