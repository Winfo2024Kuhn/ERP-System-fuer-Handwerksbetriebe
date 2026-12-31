package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ZeugnisZeileRepository extends JpaRepository<ZeugnisZeile, Long> {

    /** Zeilen vieler Zeugnisse mit Entscheidung und gewählten Positionen. Der Aufrufer begrenzt die IDs. */
    @Query("SELECT z FROM ZeugnisZeile z JOIN FETCH z.teil t LEFT JOIN FETCH z.gewaehlt "
            + "LEFT JOIN FETCH z.entschiedenVon WHERE t.aufteilung.dokumentId IN :dokumentIds "
            + "ORDER BY t.aufteilung.dokumentId, t.nr, z.nr, z.id")
    List<ZeugnisZeile> findeZuDokumenten(@Param("dokumentIds") Collection<Long> dokumentIds);

    /** Zu welchem Werkstoffzeugnis gehört die Zeile? Leer, wenn es sie nicht (mehr) gibt. */
    @Query("SELECT d.id FROM ZeugnisZeile z JOIN z.teil t JOIN t.aufteilung a JOIN a.dokument d WHERE z.id = :id "
            + "AND d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.WERKSTOFFZEUGNIS")
    Optional<Long> findeDokumentId(@Param("id") Long id);

    /** Bei welchen dieser Zeugnisse steht Material da, gelesen oder von Hand eingetragen? */
    @Query("SELECT DISTINCT t.aufteilung.dokumentId FROM ZeugnisZeile z JOIN z.teil t "
            + "WHERE t.aufteilung.dokumentId IN :dokumentIds AND z.platzhalter = false")
    Set<Long> findeMitMaterial(@Param("dokumentIds") Collection<Long> dokumentIds);

    /** Beim Zusammenführen doppelter Belege: Von Hand gewählte Positionen zeigen danach auf den bleibenden Beleg. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE ZeugnisZeilePosition p SET p.dokument.id = :nach WHERE p.dokument.id = :von")
    void haengeUm(@Param("von") Long von, @Param("nach") Long nach);
}
