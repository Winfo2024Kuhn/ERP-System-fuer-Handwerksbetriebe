package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.LieferantAnsprechpartner;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Ansprechpartner der Lieferanten. Sortiert wird überall gleich: Nachname, dann Vorname
 * (leer zuerst), ohne Groß-/Kleinschreibung, zuletzt nach ID.
 */
public interface LieferantAnsprechpartnerRepository extends JpaRepository<LieferantAnsprechpartner, Long> {

    /** Ansprechpartner eines Lieferanten; die Obergrenze kommt über {@code seite}. */
    @Query("SELECT a FROM LieferantAnsprechpartner a WHERE a.lieferant.id = :lieferantId "
            + "ORDER BY lower(a.nachname) ASC, lower(a.vorname) ASC NULLS FIRST, a.id ASC")
    List<LieferantAnsprechpartner> findeFuerLieferant(@Param("lieferantId") Long lieferantId, Pageable seite);

    /**
     * Ansprechpartner mehrerer Lieferanten auf einmal (eine Seite der Liste, Handy-App),
     * nach Lieferant gruppiert und je Lieferant wie {@link #findeFuerLieferant} sortiert.
     */
    @Query("SELECT a FROM LieferantAnsprechpartner a WHERE a.lieferant.id IN :lieferantIds "
            + "ORDER BY a.lieferant.id ASC, lower(a.nachname) ASC, lower(a.vorname) ASC NULLS FIRST, a.id ASC")
    List<LieferantAnsprechpartner> findeFuerLieferanten(@Param("lieferantIds") Collection<Long> lieferantIds);

    /**
     * Empfänger-Vorschläge im E-Mail-Center: Ansprechpartner mit E-Mail, deren Vorname, Nachname,
     * „Vorname Nachname“, E-Mail, Aufgabe oder Lieferantenname das Muster enthält (ohne Groß/Klein,
     * Muster aus {@code LikeMuster.enthaelt}). Wie die Lieferanten-Adressen der Suche
     * ({@code LieferantenRepository#searchByNameOrEmail}) auch bei inaktiven Lieferanten.
     * Sortiert nach Lieferant, dann Person; die Obergrenze kommt über {@code seite}.
     */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.LieferantKontaktTreffer("
            + "a.id, a.vorname, a.nachname, a.aufgabe, a.email, l.lieferantenname) "
            + "FROM LieferantAnsprechpartner a JOIN a.lieferant l "
            + "WHERE a.email IS NOT NULL AND trim(a.email) <> '' "
            + "AND (lower(a.vorname) LIKE :muster ESCAPE '\\' OR lower(a.nachname) LIKE :muster ESCAPE '\\' "
            + "OR lower(concat(coalesce(a.vorname, ''), ' ', a.nachname)) LIKE :muster ESCAPE '\\' "
            + "OR lower(a.email) LIKE :muster ESCAPE '\\' OR lower(a.aufgabe) LIKE :muster ESCAPE '\\' "
            + "OR lower(l.lieferantenname) LIKE :muster ESCAPE '\\') "
            + "ORDER BY lower(l.lieferantenname) ASC, l.id ASC, lower(a.nachname) ASC, "
            + "lower(a.vorname) ASC NULLS FIRST, a.id ASC")
    List<LieferantKontaktTreffer> sucheKontakte(@Param("muster") String muster, Pageable seite);

    /**
     * Alle E-Mail-Adressen der Ansprechpartner für die Mail-Zuordnung ({@code LieferantEmailResolver}):
     * Lieferant, Adresse und Aufgabe (Handelsvertreter), eine Abfrage für alle Lieferanten (kein Nachladen je Person).
     */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerAdresse("
            + "a.lieferant.id, a.email, a.aufgabe) FROM LieferantAnsprechpartner a "
            + "WHERE a.email IS NOT NULL AND trim(a.email) <> ''")
    List<LieferantAnsprechpartnerAdresse> findeAlleAdressen();

    /** Adressen (mit Aufgabe) der Ansprechpartner eines Lieferanten – für die Endungs-Auswahl. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerAdresse("
            + "a.lieferant.id, a.email, a.aufgabe) FROM LieferantAnsprechpartner a "
            + "WHERE a.lieferant.id = :lieferantId AND a.email IS NOT NULL AND trim(a.email) <> ''")
    List<LieferantAnsprechpartnerAdresse> findeAdressenVonLieferant(@Param("lieferantId") Long lieferantId);

    Optional<LieferantAnsprechpartner> findByIdAndLieferantId(Long id, Long lieferantId);

    long countByLieferantId(Long lieferantId);

    /**
     * Nummern der Ansprechpartner für die Anruferkennung – sie zählen zum Lieferanten:
     * je Zeile {@code [lieferantId, lieferantenname, ort, telefon, mobiltelefon, vorname, nachname]}.
     */
    @Query("SELECT l.id, l.lieferantenname, l.ort, a.telefon, a.mobiltelefon, a.vorname, a.nachname "
            + "FROM LieferantAnsprechpartner a JOIN a.lieferant l "
            + "WHERE (a.telefon IS NOT NULL AND a.telefon <> '') OR (a.mobiltelefon IS NOT NULL AND a.mobiltelefon <> '')")
    List<Object[]> findeTelefonverzeichnis();

    /**
     * Ansprechpartner aktiver Lieferanten (ohne Angabe gilt als aktiv) mit Nummer für das
     * FRITZ!Box-Telefonbuch: je Zeile {@code [id, vorname, nachname, telefon, mobiltelefon, lieferantenname]}.
     */
    @Query("SELECT a.id, a.vorname, a.nachname, a.telefon, a.mobiltelefon, l.lieferantenname "
            + "FROM LieferantAnsprechpartner a JOIN a.lieferant l "
            + "WHERE (l.istAktiv IS NULL OR l.istAktiv = true) "
            + "AND ((a.telefon IS NOT NULL AND a.telefon <> '') OR (a.mobiltelefon IS NOT NULL AND a.mobiltelefon <> ''))")
    List<Object[]> findeFuerTelefonbuch();
}
