package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ZeugnisTeilRepository extends JpaRepository<ZeugnisTeil, Long> {

    String MIT_DOKUMENT = "SELECT t FROM ZeugnisTeil t JOIN FETCH t.aufteilung a JOIN FETCH a.dokument d "
            + "JOIN FETCH d.lieferant LEFT JOIN FETCH d.geschaeftsdaten ";
    /** Ein Dokument kann nachträglich eine andere Art bekommen; dann zählen seine Teile nicht mehr. */
    String IST_ZEUGNIS = "d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.WERKSTOFFZEUGNIS ";

    @Query("SELECT t FROM ZeugnisTeil t WHERE t.aufteilung.dokumentId = :dokumentId ORDER BY t.nr, t.id")
    List<ZeugnisTeil> findeZuDokument(@Param("dokumentId") Long dokumentId);

    /** Teile vieler nicht ausgeblendeter Zeugnisse mit Dokument und Lieferant. Der Aufrufer begrenzt die IDs. */
    @Query(MIT_DOKUMENT + "WHERE a.dokumentId IN :dokumentIds AND d.ausgeblendet = false AND " + IST_ZEUGNIS
            + "ORDER BY a.dokumentId, t.nr, t.id")
    List<ZeugnisTeil> findeSichtbare(@Param("dokumentIds") Collection<Long> dokumentIds);

    @Query(MIT_DOKUMENT + "WHERE t.id = :id AND " + IST_ZEUGNIS)
    Optional<ZeugnisTeil> findeTeil(@Param("id") Long id);

    /** Zu welchem Werkstoffzeugnis gehört der Teil? Leer, wenn es ihn nicht (mehr) gibt. */
    @Query("SELECT d.id FROM ZeugnisTeil t JOIN t.aufteilung a JOIN a.dokument d WHERE t.id = :id AND " + IST_ZEUGNIS)
    Optional<Long> findeDokumentId(@Param("id") Long id);

    /** Welche dieser Zeugnisse sind in mehrere Teile geteilt? */
    @Query("SELECT t.aufteilung.dokumentId FROM ZeugnisTeil t WHERE t.aufteilung.dokumentId IN :dokumentIds "
            + "GROUP BY t.aufteilung.dokumentId HAVING COUNT(t) > 1")
    Set<Long> findeGeteilte(@Param("dokumentIds") Collection<Long> dokumentIds);

    @Query(MIT_DOKUMENT + "WHERE t.id IN :ids")
    List<ZeugnisTeil> findeMitDokument(@Param("ids") Collection<Long> ids);

    String ZEILE_MIT = "SELECT z.id FROM ZeugnisZeile z WHERE z.teil = t AND z.suchtext LIKE ";
    String SUCHE = "FROM ZeugnisTeil t JOIN t.aufteilung a JOIN a.dokument d JOIN d.lieferant l "
            + "LEFT JOIN d.geschaeftsdaten gd WHERE d.ausgeblendet = false AND " + IST_ZEUGNIS
            + "AND (t.suchtext LIKE :wort1 ESCAPE '!' "
            + "OR LOWER(l.lieferantenname) LIKE :wort1 ESCAPE '!' OR EXISTS (" + ZEILE_MIT + ":wort1 ESCAPE '!')) "
            + "AND (:wort2 IS NULL OR t.suchtext LIKE :wort2 ESCAPE '!' "
            + "OR LOWER(l.lieferantenname) LIKE :wort2 ESCAPE '!' OR EXISTS (" + ZEILE_MIT + ":wort2 ESCAPE '!')) "
            + "AND (:wort3 IS NULL OR t.suchtext LIKE :wort3 ESCAPE '!' "
            + "OR LOWER(l.lieferantenname) LIKE :wort3 ESCAPE '!' OR EXISTS (" + ZEILE_MIT + ":wort3 ESCAPE '!')) "
            + "AND (:wort4 IS NULL OR t.suchtext LIKE :wort4 ESCAPE '!' "
            + "OR LOWER(l.lieferantenname) LIKE :wort4 ESCAPE '!' OR EXISTS (" + ZEILE_MIT + ":wort4 ESCAPE '!')) "
            + "AND (:wort5 IS NULL OR t.suchtext LIKE :wort5 ESCAPE '!' "
            + "OR LOWER(l.lieferantenname) LIKE :wort5 ESCAPE '!' OR EXISTS (" + ZEILE_MIT + ":wort5 ESCAPE '!')) ";

    /**
     * Jedes Wort muss im Namen des Teils, bei einer seiner Zeilen oder beim Lieferanten stehen. Muster fertig maskiert
     * aus {@link org.example.kalkulationsprogramm.domain.PositionsSuchtext#enthaeltMuster}, nicht genutzte
     * {@code null}. Neueste zuerst.
     */
    @Query(value = "SELECT t.id " + SUCHE
            + "ORDER BY COALESCE(gd.dokumentDatum, CAST(d.uploadDatum AS LocalDate)) DESC, t.id",
            countQuery = "SELECT COUNT(t) " + SUCHE)
    Page<Long> suche(@Param("wort1") String wort1, @Param("wort2") String wort2, @Param("wort3") String wort3,
            @Param("wort4") String wort4, @Param("wort5") String wort5, Pageable seite);
}
