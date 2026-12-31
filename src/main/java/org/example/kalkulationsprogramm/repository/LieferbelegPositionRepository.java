package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.dto.LieferbelegPosition;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Warenpositionen vieler Belege mit Belegart und Nummer, ohne Preise. Liest nur. */
public interface LieferbelegPositionRepository extends Repository<LieferantDokumentPosition, Long> {

    /** In Belegreihenfolge. Der Aufrufer begrenzt die IDs. */
    @Query("SELECT new org.example.kalkulationsprogramm.dto.LieferbelegPosition(d.typ, gd.dokumentNummer, p.positionNr, "
            + "p.id, gd.id, p.positionsArt, p.externeArtikelnummer, p.bezeichnung, p.menge, p.mengeneinheit, "
            + "p.werkstoff, p.charge, p.abmessung) "
            + "FROM LieferantDokumentPosition p JOIN p.geschaeftsdokument gd JOIN gd.dokument d "
            + "WHERE gd.id IN :dokumentIds "
            + "AND p.positionsArt = org.example.kalkulationsprogramm.domain.PositionsArt.WARE "
            + "ORDER BY gd.id, p.positionNr")
    List<LieferbelegPosition> findeWare(@Param("dokumentIds") Collection<Long> dokumentIds);

    @Query("SELECT d.id AS dokumentId, d.lieferant.lieferantenname AS name FROM LieferantDokument d "
            + "WHERE d.id IN :dokumentIds")
    List<BelegLieferant> findeLieferanten(@Param("dokumentIds") Collection<Long> dokumentIds);

    interface BelegLieferant {
        Long getDokumentId();

        String getName();
    }
}
