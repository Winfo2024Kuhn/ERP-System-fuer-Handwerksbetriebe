package org.example.kalkulationsprogramm.repository;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Organigramm;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

public interface OrganigrammRepository extends JpaRepository<Organigramm, Long> {

    /** Sperrt die Zeile, damit Speichern, Festhalten und Wiederherstellen nacheinander laufen. Wartet höchstens 5 s. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT o FROM Organigramm o WHERE o.id = :id")
    Optional<Organigramm> findByIdZumAendern(@Param("id") Long id);
}
