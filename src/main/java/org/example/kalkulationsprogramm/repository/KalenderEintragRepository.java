package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.KalenderEintrag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface KalenderEintragRepository extends JpaRepository<KalenderEintrag, Long> {

        /**
         * Findet alle Einträge im angegebenen Datumsbereich, sortiert nach Datum und
         * Startzeit.
         */
        @Query("SELECT k FROM KalenderEintrag k " +
                        "LEFT JOIN FETCH k.projekt " +
                        "LEFT JOIN FETCH k.kunde " +
                        "LEFT JOIN FETCH k.lieferant " +
                        "LEFT JOIN FETCH k.anfrage " +
                        "LEFT JOIN FETCH k.ersteller " +
                        "WHERE k.datum BETWEEN :von AND :bis " +
                        "ORDER BY k.datum, k.startZeit NULLS FIRST")
        List<KalenderEintrag> findByDatumBetween(@Param("von") LocalDate von, @Param("bis") LocalDate bis);

        /**
         * Nur Firmenkalender-Einträge (ohne Ersteller und ohne Teilnehmer) – für
         * Benutzer ohne zugeordneten Mitarbeiter.
         */
        @Query("SELECT k FROM KalenderEintrag k " +
                        "LEFT JOIN FETCH k.projekt " +
                        "LEFT JOIN FETCH k.kunde " +
                        "LEFT JOIN FETCH k.lieferant " +
                        "LEFT JOIN FETCH k.anfrage " +
                        "WHERE k.datum BETWEEN :von AND :bis " +
                        "AND k.ersteller IS NULL AND SIZE(k.teilnehmer) = 0 " +
                        "ORDER BY k.datum, k.startZeit NULLS FIRST")
        List<KalenderEintrag> findFirmenEintraegeBetween(@Param("von") LocalDate von, @Param("bis") LocalDate bis);

        /**
         * Findet alle Einträge für einen Mitarbeiter in einem Datumsbereich.
         * Zeigt Einträge, wo der Mitarbeiter Ersteller ODER Teilnehmer ist.
         * Firmenkalender-Einträge (ersteller = null UND keine Teilnehmer) werden allen
         * gezeigt.
         */
        @Query("SELECT DISTINCT k FROM KalenderEintrag k " +
                        "LEFT JOIN FETCH k.projekt " +
                        "LEFT JOIN FETCH k.kunde " +
                        "LEFT JOIN FETCH k.lieferant " +
                        "LEFT JOIN FETCH k.anfrage " +
                        "LEFT JOIN FETCH k.ersteller " +
                        "LEFT JOIN k.teilnehmer t " +
                        "WHERE k.datum BETWEEN :von AND :bis " +
                        "AND (k.ersteller.id = :mitarbeiterId " +
                        "     OR t.id = :mitarbeiterId " +
                        "     OR (k.ersteller IS NULL AND SIZE(k.teilnehmer) = 0)) " +
                        "ORDER BY k.datum, k.startZeit NULLS FIRST")
        List<KalenderEintrag> findByMitarbeiterAndDatumBetween(
                        @Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("von") LocalDate von,
                        @Param("bis") LocalDate bis);

        /**
         * Findet alle Einträge für einen Mitarbeiter an einem bestimmten Tag.
         * Zeigt Einträge, wo der Mitarbeiter Ersteller ODER Teilnehmer ist.
         * Firmenkalender-Einträge (ersteller = null UND keine Teilnehmer) werden allen
         * gezeigt.
         */
        @Query("SELECT DISTINCT k FROM KalenderEintrag k " +
                        "LEFT JOIN FETCH k.projekt " +
                        "LEFT JOIN FETCH k.kunde " +
                        "LEFT JOIN FETCH k.lieferant " +
                        "LEFT JOIN FETCH k.anfrage " +
                        "LEFT JOIN FETCH k.ersteller " +
                        "LEFT JOIN k.teilnehmer t " +
                        "WHERE k.datum = :datum " +
                        "AND (k.ersteller.id = :mitarbeiterId " +
                        "     OR t.id = :mitarbeiterId " +
                        "     OR (k.ersteller IS NULL AND SIZE(k.teilnehmer) = 0)) " +
                        "ORDER BY k.startZeit NULLS FIRST")
        List<KalenderEintrag> findByMitarbeiterAndDatum(
                        @Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("datum") LocalDate datum);

        /**
         * Findet alle Einträge für ein bestimmtes Projekt.
         */
        List<KalenderEintrag> findByProjektIdOrderByDatumDesc(Long projektId);

        /**
         * Findet alle Einträge für einen bestimmten Kunden.
         */
        List<KalenderEintrag> findByKundeIdOrderByDatumDesc(Long kundeId);

        /**
         * Findet alle Einträge für einen bestimmten Lieferanten.
         */
        List<KalenderEintrag> findByLieferantIdOrderByDatumDesc(Long lieferantId);

        /**
         * Findet alle Einträge für ein bestimmtes Anfrage.
         */
        List<KalenderEintrag> findByAnfrageIdOrderByDatumDesc(Long anfrageId);

        /**
         * Lädt Teilnehmer für einen Kalendereintrag.
         */
        @Query("SELECT k FROM KalenderEintrag k LEFT JOIN FETCH k.teilnehmer WHERE k.id = :id")
        KalenderEintrag findByIdWithTeilnehmer(@Param("id") Long id);

    /** Gibt es zu dieser Anfrage schon einen Eintrag dieser Art (z. B. den Rückmelde-Termin)? */
    boolean existsByAnfrageIdAndArt(Long anfrageId, org.example.kalkulationsprogramm.domain.KalenderEintragArt art);

    /**
     * Setzt offene Rückmelde-Termine einer Anfrage auf erledigt, wenn die Anfrage nicht mehr auf eine Antwort
     * wartet – genau dieselbe Bedingung wie die Glocke ({@link AnfrageRepository#UNBEANTWORTET}).
     *
     * @return Anzahl erledigter Termine
     */
    @Modifying
    @Query("UPDATE KalenderEintrag k SET k.erledigtAm = :jetzt "
            + "WHERE k.art = org.example.kalkulationsprogramm.domain.KalenderEintragArt.ANFRAGE_FRIST "
            + "AND k.erledigtAm IS NULL AND k.anfrage.id = :anfrageId "
            + "AND NOT EXISTS (SELECT 1 FROM Anfrage a WHERE a.id = :anfrageId AND " + AnfrageRepository.UNBEANTWORTET + ")")
    int erledigeBeantworteteFristen(@Param("anfrageId") Long anfrageId, @Param("jetzt") java.time.LocalDateTime jetzt);

    /**
     * Datenschutz (Sperren, Anonymisieren, Löschen): Rückmelde-Termine des Kunden tragen seinen Namen und das
     * Bauvorhaben im Titel – sie bekommen einen neutralen Titel und verlieren die Beschreibung. Von Hand angelegte
     * Termine bleiben unverändert (wie bisher).
     */
    @Modifying
    @Query("UPDATE KalenderEintrag k SET k.titel = '" + NEUTRALER_FRIST_TITEL + "', k.beschreibung = NULL "
            + "WHERE k.kunde.id = :kundeId "
            + "AND k.art = org.example.kalkulationsprogramm.domain.KalenderEintragArt.ANFRAGE_FRIST")
    int neutralisiereRueckmeldeTermine(@Param("kundeId") Long kundeId);

    /** Titel eines Rückmelde-Termins nach dem Datenschutz-Löschen (nur Konstante, keine Eingabe). */
    String NEUTRALER_FRIST_TITEL = "Rückmeldung: Website-Anfrage";

    /** Datenschutz-Sperre eines Kunden: Termine bleiben, verlieren nur den Bezug zum Kunden. */
    @Modifying
    @Query("UPDATE KalenderEintrag k SET k.kunde = NULL WHERE k.kunde.id = :kundeId")
    int loeseVonKunde(@Param("kundeId") Long kundeId);
}
