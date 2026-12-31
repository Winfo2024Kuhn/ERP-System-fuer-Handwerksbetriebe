package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.dto.PositionsSuchtreffer;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LieferantDokumentPositionRepository extends JpaRepository<LieferantDokumentPosition, Long> {

    /**
     * Positionssuche: Jedes Suchwort muss im {@code suchtext} derselben Position
     * stehen (UND). Muster kommen fertig maskiert aus
     * {@link org.example.kalkulationsprogramm.domain.PositionsSuchtext#enthaeltMuster}
     * (Maskierzeichen {@code !}); nicht genutzte Wörter sind {@code null}. Neueste
     * Dokumente zuerst.
     *
     * @param lieferantId {@code null} = alle Lieferanten
     * @param typen       nur Dokumente dieser Typen (Rechte, Typfilter)
     * @param von         Belegdatum ab (inklusive), ohne Belegdatum das Eingangsdatum; {@code null} = ohne Grenze
     * @param bis         Belegdatum bis (inklusive), ohne Belegdatum das Eingangsdatum; {@code null} = ohne Grenze
     */
    @Query("SELECT new org.example.kalkulationsprogramm.dto.PositionsSuchtreffer("
            + "d.id, p.positionNr, p.bezeichnung, p.werkstoff, p.charge, p.abmessung, p.menge, p.mengeneinheit) "
            + "FROM LieferantDokumentPosition p "
            + "JOIN p.geschaeftsdokument gd "
            + "JOIN gd.dokument d "
            + "WHERE d.typ IN :typen "
            + "AND (:lieferantId IS NULL OR d.lieferant.id = :lieferantId) "
            + "AND (CAST(:von AS LocalDate) IS NULL OR COALESCE(gd.dokumentDatum, CAST(d.uploadDatum AS LocalDate)) >= :von) "
            + "AND (CAST(:bis AS LocalDate) IS NULL OR COALESCE(gd.dokumentDatum, CAST(d.uploadDatum AS LocalDate)) <= :bis) "
            + "AND p.suchtext LIKE :wort1 ESCAPE '!' "
            + "AND (:wort2 IS NULL OR p.suchtext LIKE :wort2 ESCAPE '!') "
            + "AND (:wort3 IS NULL OR p.suchtext LIKE :wort3 ESCAPE '!') "
            + "AND (:wort4 IS NULL OR p.suchtext LIKE :wort4 ESCAPE '!') "
            + "AND (:wort5 IS NULL OR p.suchtext LIKE :wort5 ESCAPE '!') "
            + "ORDER BY d.id DESC, p.positionNr")
    List<PositionsSuchtreffer> suche(@Param("typen") Collection<LieferantDokumentTyp> typen,
            @Param("lieferantId") Long lieferantId,
            @Param("von") LocalDate von, @Param("bis") LocalDate bis,
            @Param("wort1") String wort1, @Param("wort2") String wort2, @Param("wort3") String wort3,
            @Param("wort4") String wort4, @Param("wort5") String wort5,
            Pageable seite);

    /**
     * Positionen eines Dokuments in Belegreihenfolge, mit Projekt samt Kunde (Anzeige „Nummer –
     * Bauvorhaben (Kunde)“), Kostenstelle, Teilmengen und Bezug der Nebenkosten. Beide Listen in einer Abfrage sind
     * unschädlich: Teilmengen hat nur Ware, einen Bezug nur Nebenkosten.
     */
    @Query("SELECT p FROM LieferantDokumentPosition p "
            + "LEFT JOIN FETCH p.projekt pr "
            + "LEFT JOIN FETCH pr.kundenId "
            + "LEFT JOIN FETCH p.kostenstelle "
            + "LEFT JOIN FETCH p.teilziele tz "
            + "LEFT JOIN FETCH tz.projekt tp "
            + "LEFT JOIN FETCH tp.kundenId "
            + "LEFT JOIN FETCH tz.kostenstelle "
            + "LEFT JOIN FETCH p.bezugPositionIds "
            + "WHERE p.geschaeftsdokument.id = :geschaeftsdokumentId "
            + "ORDER BY p.positionNr")
    List<LieferantDokumentPosition> findByGeschaeftsdokumentId(
            @Param("geschaeftsdokumentId") Long geschaeftsdokumentId);

    /** Wie {@link #findByGeschaeftsdokumentId} für viele Dokumente auf einmal. Der Aufrufer begrenzt die IDs. */
    @Query("SELECT p FROM LieferantDokumentPosition p "
            + "LEFT JOIN FETCH p.projekt pr "
            + "LEFT JOIN FETCH pr.kundenId "
            + "LEFT JOIN FETCH p.kostenstelle "
            + "LEFT JOIN FETCH p.teilziele tz "
            + "LEFT JOIN FETCH tz.projekt tp "
            + "LEFT JOIN FETCH tp.kundenId "
            + "LEFT JOIN FETCH tz.kostenstelle "
            + "LEFT JOIN FETCH p.bezugPositionIds "
            + "WHERE p.geschaeftsdokument.id IN :geschaeftsdokumentIds "
            + "ORDER BY p.geschaeftsdokument.id, p.positionNr")
    List<LieferantDokumentPosition> findeMitZielen(
            @Param("geschaeftsdokumentIds") Collection<Long> geschaeftsdokumentIds);

    /**
     * Positionen vieler Dokumente auf einmal in Belegreihenfolge, nur mit den Spalten für den Vergleich
     * von Belegen ({@code service/GespeichertePositionen}, {@code service/wareneingang}). Der Aufrufer begrenzt
     * die Anzahl der IDs.
     */
    @Query("SELECT new org.example.kalkulationsprogramm.dto.GespeichertePosition("
            + "p.id, p.geschaeftsdokument.id, p.positionsArt, p.externeArtikelnummer, p.bezeichnung, p.menge, "
            + "p.mengeneinheit, p.werkstoff, p.charge, p.abmessung) "
            + "FROM LieferantDokumentPosition p WHERE p.geschaeftsdokument.id IN :geschaeftsdokumentIds "
            + "ORDER BY p.geschaeftsdokument.id, p.positionNr")
    List<GespeichertePosition> findeFuerVergleich(
            @Param("geschaeftsdokumentIds") Collection<Long> geschaeftsdokumentIds);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM LieferantDokumentPosition p WHERE p.geschaeftsdokument.id = :geschaeftsdokumentId")
    int deleteByGeschaeftsdokumentId(@Param("geschaeftsdokumentId") Long geschaeftsdokumentId);

    /** Steigt mit jedem Auslesen, weil die Positionen dabei neu angelegt werden; {@code null} ohne Positionen. */
    @Query("SELECT MAX(p.id) FROM LieferantDokumentPosition p WHERE p.geschaeftsdokument.id = :geschaeftsdokumentId")
    Long findeLetzteId(@Param("geschaeftsdokumentId") Long geschaeftsdokumentId);

    /** Löscht die Positionsaufteilung samt Teilmengen (z. B. wenn wieder nach Prozent/Betrag aufgeteilt wird). */
    default void entferneZuordnungen(Long geschaeftsdokumentId) {
        loescheTeilziele(geschaeftsdokumentId);
        leereZiele(geschaeftsdokumentId);
    }

    /** Nur über {@link #entferneZuordnungen}. */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM LieferantDokumentPositionZiel z WHERE z.position.id IN ("
            + "SELECT p.id FROM LieferantDokumentPosition p WHERE p.geschaeftsdokument.id = :geschaeftsdokumentId)")
    int loescheTeilziele(@Param("geschaeftsdokumentId") Long geschaeftsdokumentId);

    /** Nur über {@link #entferneZuordnungen}. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE LieferantDokumentPosition p SET p.projekt = null, p.kostenstelle = null "
            + "WHERE p.geschaeftsdokument.id = :geschaeftsdokumentId")
    int leereZiele(@Param("geschaeftsdokumentId") Long geschaeftsdokumentId);

    /**
     * Geschäftsdokumente mit KI-Antwort, aber ohne gespeicherte Positionen – für den
     * einmaligen Nachtrag. Älteste zuerst.
     */
    @Query("SELECT gd.id FROM LieferantGeschaeftsdokument gd JOIN gd.dokument d "
            + "WHERE d.typ IN :typen AND gd.aiRawJson IS NOT NULL "
            + "AND NOT EXISTS (SELECT p.id FROM LieferantDokumentPosition p WHERE p.geschaeftsdokument = gd) "
            + "ORDER BY gd.id")
    List<Long> findeIdsOhnePositionenMitKiAntwort(@Param("typen") Collection<LieferantDokumentTyp> typen);

    /** Anzahl der Positionen eines Dokuments. */
    long countByGeschaeftsdokumentId(Long geschaeftsdokumentId);

    /** Anzahl der Positionen je Dokument, eine Abfrage für viele Dokumente. Dokumente ohne Positionen fehlen. */
    @Query("SELECT p.geschaeftsdokument.id AS dokumentId, COUNT(p) AS anzahl FROM LieferantDokumentPosition p "
            + "WHERE p.geschaeftsdokument.id IN :dokumentIds GROUP BY p.geschaeftsdokument.id")
    List<DokumentAnzahl> zaehleJeDokument(@Param("dokumentIds") Collection<Long> dokumentIds);

    interface DokumentAnzahl {
        Long getDokumentId();

        Long getAnzahl();
    }
}
