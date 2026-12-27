package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.ProjektArt;

import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Repository für Zeitbuchungen (Arbeitszeit auf Projekte).
 */
@Repository
public interface ZeitbuchungRepository extends JpaRepository<Zeitbuchung, Long> {

        /** Alle offenen Buchungen, unabhängig vom heutigen Zeitkonto-/Aktiv-Status. */
        @Query("SELECT z FROM Zeitbuchung z LEFT JOIN FETCH z.mitarbeiter WHERE z.endeZeit IS NULL")
        List<Zeitbuchung> findByEndeZeitIsNull();

        /** Wann ein Mitarbeiter zuletzt gestempelt hat. */
        interface LetzteBuchung {
                Long getMitarbeiterId();
                LocalDateTime getStart();
        }

        /** Letzter Beginn einer Buchung in [von, bis) je Mitarbeiter; wer nicht gestempelt hat, fehlt. */
        @Query("SELECT z.mitarbeiter.id AS mitarbeiterId, MAX(z.startZeit) AS start FROM Zeitbuchung z "
                        + "WHERE z.mitarbeiter.id IN :mitarbeiterIds AND z.startZeit >= :von AND z.startZeit < :bis GROUP BY z.mitarbeiter.id")
        List<LetzteBuchung> findLetzteBuchungen(@Param("mitarbeiterIds") java.util.Collection<Long> mitarbeiterIds,
                        @Param("von") LocalDateTime von, @Param("bis") LocalDateTime bis);

        // ==================== Mobile Zeiterfassung ====================

        /**
         * Findet alle aktiven Buchungen (ohne Endzeit) für einen Mitarbeiter.
         */
        List<Zeitbuchung> findByMitarbeiterIdAndEndeZeitIsNull(Long mitarbeiterId);

        /**
         * Findet die neueste aktive Buchung für einen Mitarbeiter.
         */
        Optional<Zeitbuchung> findFirstByMitarbeiterIdAndEndeZeitIsNullOrderByStartZeitDesc(Long mitarbeiterId);

        /**
         * Findet Buchungen eines Mitarbeiters ab einem bestimmten Zeitpunkt. Projekt und Kunde kommen
         * gleich mit, weil Buchungsliste und Kalender Auftragsnummer und Kunde anzeigen (keine Abfrage je Projekt).
         */
        @Query("SELECT z FROM Zeitbuchung z LEFT JOIN FETCH z.projekt p LEFT JOIN FETCH p.kundenId "
                        + "WHERE z.mitarbeiter.id = :mitarbeiterId AND z.startZeit >= :startTime ORDER BY z.startZeit ASC")
        List<Zeitbuchung> findByMitarbeiterIdAndStartZeitAfter(
                        @Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("startTime") LocalDateTime startTime);

        /**
         * Findet Buchungen eines Mitarbeiters zwischen zwei Zeitpunkten (inklusiv).
         */
        @Query("SELECT z FROM Zeitbuchung z WHERE z.mitarbeiter.id = :mitarbeiterId AND z.startZeit >= :startTime AND z.startZeit <= :endTime ORDER BY z.startZeit ASC")
        List<Zeitbuchung> findByMitarbeiterIdAndStartZeitBetween(
                        @Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("startTime") LocalDateTime startTime,
                        @Param("endTime") LocalDateTime endTime);

        /**
         * Findet die allererste Buchung eines Mitarbeiters (für Gesamtsaldo).
         */
        Optional<Zeitbuchung> findFirstByMitarbeiterIdOrderByStartZeitAsc(Long mitarbeiterId);

        // ==================== Projekt-Auswertungen ====================

        /**
         * Findet alle Buchungen für ein Projekt.
         */
        List<Zeitbuchung> findByProjektId(Long projektId);

        /**
         * Findet Buchungen für ein Projekt in einem Zeitraum.
         */
        @Query("SELECT z FROM Zeitbuchung z WHERE z.projekt.id = :projektId AND z.startZeit >= :von AND z.startZeit < :bis ORDER BY z.startZeit ASC")
        List<Zeitbuchung> findByProjektIdAndZeitraum(
                        @Param("projektId") Long projektId,
                        @Param("von") LocalDateTime von,
                        @Param("bis") LocalDateTime bis);

        /**
         * Zählt Buchungen für einen Arbeitsgang (für Lösch-Prüfung).
         */
        long countByArbeitsgangId(Long arbeitsgangId);

        /**
         * Löscht alle Buchungen für ein Projekt.
         */
        void deleteByProjektId(Long projektId);

        /**
         * Findet eine Buchung anhand der Kombination Projekt/Arbeitsgang/Kategorie.
         */
        Optional<Zeitbuchung> findByProjektIdAndArbeitsgangIdAndProjektProduktkategorieId(
                        Long projektId,
                        Long arbeitsgangId,
                        Long projektProduktkategorieId);

        /**
         * Findet eine Buchung anhand des Idempotency-Keys (UUID vom Client).
         * Wird für Offline-Sync verwendet, um Duplikate zu verhindern.
         */
        Optional<Zeitbuchung> findByIdempotencyKey(String idempotencyKey);

        /**
         * Findet eine Buchung anhand des Stop-Idempotency-Keys.
         */
        Optional<Zeitbuchung> findByStopIdempotencyKey(String stopIdempotencyKey);

        /**
         * Prüft ob Zeitbuchungen für eine bestimmte ProjektProduktkategorie existieren.
         */
        boolean existsByProjektProduktkategorieId(Long projektProduktkategorieId);

        /**
         * Findet die zuletzt begonnene Buchung eines Mitarbeiters, die der Auto-Stop
         * beendet hat und deren Startzeit im angegebenen Zeitraum liegt.
         *
         * Wird für den Nachtrag eines verspätet eintreffenden Feierabend-Stops genutzt:
         * Das Handy hat offline gestempelt, der Auto-Stop war schneller, und die echte
         * Zeit soll die geschätzte ersetzen.
         */
        Optional<Zeitbuchung> findFirstByMitarbeiterIdAndAutomatischBeendetTrueAndStartZeitBetweenOrderByStartZeitDesc(
                        Long mitarbeiterId,
                        LocalDateTime von,
                        LocalDateTime bis);

        /**
         * Alle automatisch beendeten Buchungen ab einem Stichtag – die offenen
         * Prüffälle für die Benachrichtigungs-Glocke. Mit Mitarbeiter (Name im Text, ohne Nachladen je Eintrag).
         */
        @Query("SELECT z FROM Zeitbuchung z LEFT JOIN FETCH z.mitarbeiter "
                        + "WHERE z.automatischBeendet = true AND z.startZeit > :ab ORDER BY z.startZeit DESC")
        List<Zeitbuchung> findByAutomatischBeendetTrueAndStartZeitAfterOrderByStartZeitDesc(
                        @Param("ab") LocalDateTime ab);

        /**
         * Alle Buchungen eines Mitarbeiters, die den Zeitraum [von, bis) berühren – auch noch
         * laufende. Grundlage für "Handy gewinnt" bei Überschneidungen mit Büro-Einträgen.
         */
        @Query("SELECT z FROM Zeitbuchung z WHERE z.mitarbeiter.id = :mitarbeiterId "
                        + "AND z.startZeit < :bis AND (z.endeZeit IS NULL OR z.endeZeit > :von) "
                        + "ORDER BY z.startZeit ASC")
        List<Zeitbuchung> findUeberlappende(@Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("von") LocalDateTime von, @Param("bis") LocalDateTime bis);

        /**
         * Wie {@link #findUeberlappende}, aber für mehrere Mitarbeiter in einer Abfrage (Glocke
         * „Zeiten ohne Feierabend“: ein Zeitraum über alle Einträge, gefiltert wird danach je Buchung).
         */
        @Query("SELECT z FROM Zeitbuchung z WHERE z.mitarbeiter.id IN :mitarbeiterIds "
                        + "AND z.startZeit < :bis AND (z.endeZeit IS NULL OR z.endeZeit > :von) "
                        + "ORDER BY z.startZeit ASC, z.id ASC")
        List<Zeitbuchung> findUeberlappendeVonMitarbeitern(
                        @Param("mitarbeiterIds") java.util.Collection<Long> mitarbeiterIds,
                        @Param("von") LocalDateTime von, @Param("bis") LocalDateTime bis);

        /** Beginnt beim Mitarbeiter schon eine Buchung genau zu dieser Zeit? (Unique-Index Mitarbeiter + Start) */
        boolean existsByMitarbeiterIdAndStartZeit(Long mitarbeiterId, LocalDateTime startZeit);

        /**
         * Summiert geleistete Stunden eines Mitarbeiters im Zeitraum, gefiltert nach
         * Projekt-Art (z.B. INTERN/GARANTIE fuer unproduktive, PAUSCHAL/REGIE fuer
         * produktive Stunden). Pausen werden ignoriert.
         */
        @Query("SELECT COALESCE(SUM(z.anzahlInStunden), 0) FROM Zeitbuchung z " +
                        "WHERE z.mitarbeiter.id = :mitarbeiterId " +
                        "AND z.startZeit >= :von AND z.startZeit < :bis " +
                        "AND z.projekt.projektArt IN :arten " +
                        "AND z.typ = org.example.kalkulationsprogramm.domain.BuchungsTyp.ARBEIT")
        BigDecimal sumStundenByMitarbeiterAndProjektArtAndZeitraum(
                        @Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("von") LocalDateTime von,
                        @Param("bis") LocalDateTime bis,
                        @Param("arten") List<ProjektArt> arten);

        /** Buchungen, die an diesen Projekt-Zuordnungen hängen (Löschen/Umziehen eines Ordners). */
        List<Zeitbuchung> findByProjektProduktkategorieIdIn(Collection<Long> projektProduktkategorieIds);

        long countByProjektProduktkategorieIdIn(Collection<Long> projektProduktkategorieIds);

        /**
         * Gebuchte Stunden je Kategorie und Projekt, nur abgeschlossene Projekte;
         * mit {@code von}/{@code bis} nur Projekte, die in diesem Zeitraum abgeschlossen wurden.
         * Liefert {@code [kategorieId, projektId, stunden]}.
         */
        @Query("SELECT ppk.produktkategorie.id, p.id, SUM(z.anzahlInStunden) FROM Zeitbuchung z "
                        + "JOIN z.projektProduktkategorie ppk JOIN ppk.projekt p "
                        + "WHERE p.abgeschlossen = true AND (CAST(:von AS LocalDate) IS NULL "
                        + "OR (p.abschlussdatum >= :von AND p.abschlussdatum <= :bis)) "
                        + "GROUP BY ppk.produktkategorie.id, p.id")
        List<Object[]> summiereStundenAbgeschlossenerProjekte(@Param("von") LocalDate von,
                        @Param("bis") LocalDate bis);
}
