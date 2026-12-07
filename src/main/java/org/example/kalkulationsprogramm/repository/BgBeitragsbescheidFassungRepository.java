package org.example.kalkulationsprogramm.repository;

import java.util.List;

import org.example.kalkulationsprogramm.domain.BgBeitragsbescheidFassung;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface BgBeitragsbescheidFassungRepository extends JpaRepository<BgBeitragsbescheidFassung, Long> {

    /** Fassungen eines Bescheids, neueste zuerst ({@code ersetztAm desc, id desc}), eine Seite. */
    @Query(value = "SELECT f FROM BgBeitragsbescheidFassung f WHERE f.bescheid.id = :bescheidId "
            + "ORDER BY f.ersetztAm DESC, f.id DESC",
            countQuery = "SELECT COUNT(f) FROM BgBeitragsbescheidFassung f WHERE f.bescheid.id = :bescheidId")
    Page<BgBeitragsbescheidFassung> seite(@Param("bescheidId") Long bescheidId, Pageable seite);

    /** Anzahl Fassungen je Bescheid für eine ganze Seite in einer Abfrage: Zeilen {@code [bescheidId, anzahl]}. */
    @Query("SELECT f.bescheid.id, COUNT(f) FROM BgBeitragsbescheidFassung f WHERE f.bescheid.id IN :bescheidIds "
            + "GROUP BY f.bescheid.id")
    List<Object[]> anzahlJeBescheid(@Param("bescheidIds") List<Long> bescheidIds);
}
