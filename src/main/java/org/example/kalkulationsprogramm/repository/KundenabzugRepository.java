package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Was Kunden weniger gezahlt haben (Skonto und Nachlass), für Erfolgsanalyse und Nachkalkulation. Die einzige Stelle,
 * die festlegt, welche Abzüge zählen: bezahlte Rechnungen, keine stornierten (die mindern den Umsatz schon ganz).
 */
public interface KundenabzugRepository extends Repository<ProjektGeschaeftsdokument, Long> {

    String ZAEHLT = "g.bezahlt = true AND g.abzugNetto IS NOT NULL AND g.mahnstufe IS NULL "
            + "AND LOWER(g.geschaeftsdokumentart) LIKE '%rechnung%' "
            + "AND NOT EXISTS (SELECT a.id FROM AusgangsGeschaeftsDokument a "
            + "    WHERE a.dokumentNummer = g.dokumentid AND a.storniert = true) ";

    /** Je Monat des Geldeingangs (§ 17 UStG); Monate ohne Abzug fehlen. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.KundenabzugJeMonat("
            + "month(g.bezahltAm), SUM(g.abzugNetto)) FROM ProjektGeschaeftsdokument g "
            + "WHERE g.bezahltAm BETWEEN :von AND :bis AND " + ZAEHLT + "GROUP BY month(g.bezahltAm)")
    List<KundenabzugJeMonat> summeJeMonat(@Param("von") LocalDate von, @Param("bis") LocalDate bis);

    /** Für mehrere Projekte in einer Abfrage; Projekte ohne Abzug fehlen. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.KundenabzugJeProjekt("
            + "g.projekt.id, SUM(g.abzugNetto)) FROM ProjektGeschaeftsdokument g "
            + "WHERE g.projekt.id IN :projektIds AND " + ZAEHLT + "GROUP BY g.projekt.id")
    List<KundenabzugJeProjekt> summeJeProjekt(@Param("projektIds") Collection<Long> projektIds);
}
