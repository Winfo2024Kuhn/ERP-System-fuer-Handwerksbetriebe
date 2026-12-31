package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.EhegattengehaltZahlung;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface EhegattengehaltZahlungRepository extends JpaRepository<EhegattengehaltZahlung, Long> {

    Optional<EhegattengehaltZahlung> findByMonat(String monat);

    /** Ausgezahlte Monate (JJJJ-MM) ab dem Monat: überwiesen, oder bar mit einer Buchung, die noch gilt. */
    @Query("SELECT z.monat FROM EhegattengehaltZahlung z LEFT JOIN z.beleg b WHERE z.monat >= :ab "
            + "AND (b.id IS NULL OR b.storniertDurchBelegId IS NULL "
            + "  AND b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT)")
    List<String> findErledigteMonate(@Param("ab") String ab);

    /**
     * Gültige Lohn-Barausgaben, die die alte Automatik oder der alte Knopf ab dem Tag gebucht haben, mit dem Monat laut
     * Eintrag. Ohne Eintrag (Buchungen von vor V491) zählt der Monat des Belegdatums. Man erkennt sie daran, dass beide
     * Wege den Lohn als Umbuchung angelegt haben; von Hand gebuchter Lohn für jemand anderen ist keine, und ein alter
     * Ersatzbeleg (auch als Umbuchung angelegt) hat die Quelle EIGENBELEG.
     */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.LohnBarausgabe(b.belegDatum, z.monat) "
            + "FROM Beleg b JOIN b.sachkonto sk LEFT JOIN EhegattengehaltZahlung z ON z.beleg = b "
            + "WHERE sk.nummer = :lohnkonto AND b.belegDatum >= :ab "
            + "AND b.istUmbuchung = true "
            + "AND b.quelle <> org.example.kalkulationsprogramm.domain.BelegQuelle.EIGENBELEG "
            + "AND b.belegKategorie = org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_AUSGABE "
            + "AND b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT "
            + "AND b.storniertDurchBelegId IS NULL AND b.stornoFuerBelegId IS NULL")
    List<LohnBarausgabe> findLohnBarausgaben(@Param("lohnkonto") String lohnkonto, @Param("ab") LocalDate ab);
}
