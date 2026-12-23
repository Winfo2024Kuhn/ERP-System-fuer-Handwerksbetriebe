package org.example.kalkulationsprogramm.repository;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernRegel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface NummernRegelRepository extends JpaRepository<NummernRegel, NummernBereich> {

    /**
     * Sperrt die Regel: beim Speichern gegen gleichzeitige Änderungen und beim Vergeben von „Kunde im
     * Jahr“, damit zwei neue Kunden nie dieselbe Zahl bekommen. Reihenfolge der Sperren immer erst die
     * Regel, dann der Zähler.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM NummernRegel r WHERE r.bereich = :bereich")
    Optional<NummernRegel> sperre(@Param("bereich") NummernBereich bereich);
}
