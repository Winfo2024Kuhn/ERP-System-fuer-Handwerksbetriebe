package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.ZeugnisProjekt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ZeugnisProjektRepository extends JpaRepository<ZeugnisProjekt, Long> {

    /** Von Hand hinzugefügte Zeugnisse eines Projekts mit Dokument; ohne ausgeblendete. */
    @Query("SELECT v FROM ZeugnisProjekt v JOIN FETCH v.teil t JOIN FETCH t.aufteilung a JOIN FETCH a.dokument d "
            + "JOIN FETCH d.lieferant LEFT JOIN FETCH d.geschaeftsdaten LEFT JOIN FETCH v.hinzugefuegtVon "
            + "WHERE v.projekt.id = :projektId AND d.ausgeblendet = false "
            + "AND d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.WERKSTOFFZEUGNIS "
            + "ORDER BY v.id")
    List<ZeugnisProjekt> findeZuProjekt(@Param("projektId") Long projektId);

    @Query("SELECT v FROM ZeugnisProjekt v JOIN FETCH v.teil JOIN FETCH v.projekt LEFT JOIN FETCH v.hinzugefuegtVon "
            + "WHERE v.teil.id IN :teilIds ORDER BY v.id")
    List<ZeugnisProjekt> findeZuTeilen(@Param("teilIds") Collection<Long> teilIds);

    Optional<ZeugnisProjekt> findByTeilIdAndProjektId(Long teilId, Long projektId);
}
