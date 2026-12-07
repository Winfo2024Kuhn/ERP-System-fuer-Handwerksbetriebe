package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Sprachnachricht;
import org.example.kalkulationsprogramm.domain.TelefonZuordnung;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface SprachnachrichtRepository extends JpaRepository<Sprachnachricht, Long> {

    boolean existsByAnrufbeantworterAndZeitpunktAndNummerRoh(int anrufbeantworter, LocalDateTime zeitpunkt, String nummerRoh);

    /**
     * Eine Seite des Anrufbeantworters, neueste zuerst ({@code zeitpunkt DESC, id DESC}, stabil über Seiten).
     * Kontakt, Anruf und "abgehört von" werden gleich mitgeladen (keine Abfrage pro Zeile); das geht mit
     * Seitenschnitt in der Datenbank, weil alle FETCH-Joins To-one sind. Die Zählabfrage kommt ohne FETCH aus.
     * Die Sortierung steht in der Abfrage, das {@link Pageable} bleibt unsortiert.
     */
    @Query(value = """
            SELECT s FROM Sprachnachricht s
            LEFT JOIN FETCH s.kunde k
            LEFT JOIN FETCH s.lieferant l
            LEFT JOIN FETCH s.steuerberater
            LEFT JOIN FETCH s.anruf
            LEFT JOIN FETCH s.abgehoertVon
            WHERE (:nurNeue = false OR s.abgehoertAm IS NULL)
              AND (:anrufbeantworter IS NULL OR s.anrufbeantworter = :anrufbeantworter)
              AND (:kundeId IS NULL OR k.id = :kundeId)
              AND (:lieferantId IS NULL OR l.id = :lieferantId)
              AND (CAST(:von AS LocalDateTime) IS NULL OR s.zeitpunkt >= :von)
              AND (CAST(:bis AS LocalDateTime) IS NULL OR s.zeitpunkt < :bis)
            ORDER BY s.zeitpunkt DESC, s.id DESC
            """,
            countQuery = """
            SELECT count(s) FROM Sprachnachricht s
            LEFT JOIN s.kunde k
            LEFT JOIN s.lieferant l
            WHERE (:nurNeue = false OR s.abgehoertAm IS NULL)
              AND (:anrufbeantworter IS NULL OR s.anrufbeantworter = :anrufbeantworter)
              AND (:kundeId IS NULL OR k.id = :kundeId)
              AND (:lieferantId IS NULL OR l.id = :lieferantId)
              AND (CAST(:von AS LocalDateTime) IS NULL OR s.zeitpunkt >= :von)
              AND (CAST(:bis AS LocalDateTime) IS NULL OR s.zeitpunkt < :bis)
            """)
    Page<Sprachnachricht> suche(@Param("nurNeue") boolean nurNeue,
                                @Param("anrufbeantworter") Integer anrufbeantworter,
                                @Param("kundeId") Long kundeId,
                                @Param("lieferantId") Long lieferantId,
                                @Param("von") LocalDateTime von,
                                @Param("bis") LocalDateTime bis,
                                Pageable seite);

    long countByAbgehoertAmIsNull();

    List<Sprachnachricht> findByAnrufId(Long anrufId);

    List<Sprachnachricht> findByAnrufIdIn(List<Long> anrufIds);

    List<Sprachnachricht> findByZuordnungAndNummerNormalisiertIsNotNullAndZeitpunktAfter(
            TelefonZuordnung zuordnung, LocalDateTime nach);

    List<Sprachnachricht> findByZuordnungAndNummerNormalisiert(TelefonZuordnung zuordnung, String nummerNormalisiert);

    List<Sprachnachricht> findByZeitpunktBefore(LocalDateTime grenze);

    long countByKundeId(Long kundeId);

    long countByLieferantId(Long lieferantId);

    /** Gegenstück zu {@link TelefonAnrufRepository#setzeVerwaisteZuordnungenZurueck()}. */
    @Modifying
    @Query("""
            UPDATE Sprachnachricht s SET s.zuordnung = org.example.kalkulationsprogramm.domain.TelefonZuordnung.KEINE
            WHERE s.zuordnung <> org.example.kalkulationsprogramm.domain.TelefonZuordnung.KEINE
              AND s.kunde IS NULL AND s.lieferant IS NULL AND s.steuerberater IS NULL
            """)
    int setzeVerwaisteZuordnungenZurueck();

    @Modifying
    @Query("UPDATE Sprachnachricht s SET s.anruf = null WHERE s.anruf.id IN (SELECT a.id FROM TelefonAnruf a WHERE a.zeitpunkt < :grenze)")
    int loeseAnrufeAelterAls(@Param("grenze") LocalDateTime grenze);

    @Query("""
            SELECT s FROM Sprachnachricht s
            LEFT JOIN FETCH s.kunde
            LEFT JOIN FETCH s.lieferant
            LEFT JOIN FETCH s.steuerberater
            WHERE s.abgehoertAm IS NULL
            ORDER BY s.zeitpunkt DESC
            """)
    List<Sprachnachricht> findeNeue();

    /** Datenschutz-Sperre eines Kunden: Sprachnachrichten verlieren den Bezug zum Kunden. */
    @Modifying
    @Query("""
            UPDATE Sprachnachricht s SET s.kunde = NULL,
                s.zuordnung = org.example.kalkulationsprogramm.domain.TelefonZuordnung.KEINE
            WHERE s.kunde.id = :kundeId
            """)
    int loeseVonKunde(@Param("kundeId") Long kundeId);
}
