package org.example.kalkulationsprogramm.repository;

import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.BgBeitragsbescheid;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface BgBeitragsbescheidRepository extends JpaRepository<BgBeitragsbescheid, Long>,
        BgBeitragsJahreRepositoryErweiterung {

    Optional<BgBeitragsbescheid> findByJahr(Integer jahr);

    /** Bescheide dieser Jahre (eine Seite der Übersicht). */
    List<BgBeitragsbescheid> findByJahrIn(List<Integer> jahre);

    /**
     * Die Zahlen aller Bescheide für die Satz-Regel. Eine Zeile je Kalenderjahr, die Tabelle bleibt also
     * klein (Jahrzehnte = Dutzende Zeilen) – darum ohne Seiten.
     */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.BgBescheidWerte(b.jahr, b.beitrag, b.lohnsumme) "
            + "FROM BgBeitragsbescheid b ORDER BY b.jahr")
    List<BgBescheidWerte> alleWerte();
}
