package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import java.util.List;

@Repository
public interface MitarbeiterRepository extends JpaRepository<Mitarbeiter, Long>, MitarbeiterRepositoryErweiterung {

    /** Reihenfolge der Mitarbeiter-Übersicht: Nachname, Vorname ohne Groß-/Kleinschreibung, dann ID (stabil). */
    String SORTIERUNG_MENSCH = "ORDER BY lower(m.nachname) ASC NULLS LAST, lower(m.vorname) ASC NULLS LAST, m.id ASC";

    /**
     * Bedingungen der Mitarbeiter-Übersicht ({@link #filtereMenschenIds}): nur Menschen, dazu optional Suche
     * ({@code :muster} aus {@code LikeMuster.enthaelt}), Abteilung und Aktiv – in Abfrage und Zählung gleich.
     */
    String FILTER_MENSCH = "m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH "
            + "AND (:muster IS NULL OR lower(m.vorname) LIKE :muster ESCAPE '\\' "
            + "OR lower(m.nachname) LIKE :muster ESCAPE '\\' "
            + "OR lower(concat(m.vorname, ' ', m.nachname)) LIKE :muster ESCAPE '\\' "
            + "OR lower(m.email) LIKE :muster ESCAPE '\\') "
            + "AND (:abteilungId IS NULL OR EXISTS (SELECT a FROM m.abteilungen a WHERE a.id = :abteilungId)) "
            + "AND (:aktiv IS NULL OR COALESCE(m.aktiv, true) = :aktiv) ";

    /** System-Mitarbeiter über seine feste Kennung (z. B. „Webseite“); nie für eine Anmeldung verwenden. */
    Optional<Mitarbeiter> findBySystemKennung(String systemKennung);

    /** Wie viele Mitarbeiter (auch ausgeschiedene) gehören zu dieser Abteilung? Solange es welche gibt, darf sie nicht gelöscht werden. */
    long countByAbteilungen_Id(Long abteilungId);

    /**
     * Anmeldung der Handy-App: aktiver Mensch (auch ohne Zeitkonto) zum Hash seines Anmelde-Codes.
     * Nur über {@code service/anmeldecode/AnmeldeCodes} aufrufen, das den Hash bildet.
     */
    @Query("SELECT m FROM Mitarbeiter m WHERE m.anmeldeCodeHash = :hash AND m.aktiv = true AND m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH")
    Optional<Mitarbeiter> findAktivenMenschZumAnmeldeCodeHash(@Param("hash") String hash);

    /** Wie viele Mitarbeiter (auch ausgeschiedene) haben diese Position? Solange es welche gibt, darf sie nicht gelöscht werden. */
    long countByPosition_Id(Long positionId);

    /** Aktive Menschen, deren letzter Tag im Betrieb vor {@code heute} liegt. Nur für {@code service.austritt}. */
    @Query("SELECT m.id FROM Mitarbeiter m WHERE m.austrittsdatum < :heute AND m.aktiv = true "
            + "AND m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH ORDER BY m.id")
    List<Long> findIdsMitVergangenemAustritt(@Param("heute") LocalDate heute);

    /** Menschenstamm einschließlich ausgeschiedener Personen und Personen ohne Zeitkonto, samt Abteilungen und Position. */
    @Query("SELECT DISTINCT m FROM Mitarbeiter m LEFT JOIN FETCH m.abteilungen LEFT JOIN FETCH m.position "
            + "WHERE m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH")
    List<Mitarbeiter> findMenschen();

    @Query("SELECT m FROM Mitarbeiter m WHERE m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH AND m.aktiv = true")
    List<Mitarbeiter> findAktiveMenschen();

    /** Aktive Menschen in mindestens einer Abteilung mit „Webseiten-Anfragen“ (Rückmelde-Termin, Push). */
    @Query("SELECT DISTINCT m.id FROM Mitarbeiter m JOIN m.abteilungen a "
            + "WHERE m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH AND m.aktiv = true "
            + "AND a.darfWebseitenAnfragenPushen = true")
    List<Long> findAktiveIdsMitWebseitenAnfragen();

    /**
     * IDs einer Seite der Mitarbeiter-Übersicht: Menschen (wie {@link #findMenschen()}), sortiert nach Nachname,
     * Vorname; Gesamtzahl über dieselben Bedingungen. Jeder Filter ist optional ({@code null} = ohne diesen Filter):
     * <ul>
     *   <li>{@code muster}: Vorname, Nachname, „Vorname Nachname“ oder E-Mail enthält es
     *       ({@code LikeMuster.enthaelt(…)}, klein geschrieben)</li>
     *   <li>{@code abteilungId}: Person gehört (u. a.) dieser Abteilung an – per {@code EXISTS}, damit Personen
     *       mit mehreren Abteilungen nie doppelt erscheinen und die Zählung stimmt</li>
     *   <li>{@code aktiv}: {@code true} = aktiv (ein leerer Wert zählt als aktiv), {@code false} = nicht aktiv</li>
     * </ul>
     */
    @Query(value = "SELECT m.id FROM Mitarbeiter m WHERE " + FILTER_MENSCH + SORTIERUNG_MENSCH,
            countQuery = "SELECT count(m) FROM Mitarbeiter m WHERE " + FILTER_MENSCH)
    Page<Long> filtereMenschenIds(@Param("muster") String muster, @Param("abteilungId") Long abteilungId,
            @Param("aktiv") Boolean aktiv, Pageable seite);

    /** Die Personen einer Seite samt Abteilungen, Krankenkasse und Position in einer Abfrage (ohne Reihenfolge). */
    @Query("SELECT DISTINCT m FROM Mitarbeiter m LEFT JOIN FETCH m.abteilungen LEFT JOIN FETCH m.krankenkasse "
            + "LEFT JOIN FETCH m.position "
            + "WHERE m.id IN :ids")
    List<Mitarbeiter> findMitDetailsByIdIn(@Param("ids") Collection<Long> ids);

    /** Heutige Kontoführung; nicht für historische Auswertungen verwenden. */
    @Query("SELECT m FROM Mitarbeiter m WHERE m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH AND m.aktiv = true AND m.fuehrtZeitkonto = true")
    List<Mitarbeiter> findAktiveMenschenMitZeitkonto();

    // Für Lohnabrechnung-Zuweisung: alle aktiven Mitarbeiter
    java.util.List<Mitarbeiter> findByAktivTrue();

    /**
     * Lädt den Mitarbeiter und sperrt die Zeile (SELECT ... FOR UPDATE).
     * Wird in Start/Stop/Pause-Operationen verwendet, um konkurrierende
     * Buchungs-Mutationen pro Mitarbeiter zu serialisieren und Race
     * Conditions zu verhindern (z. B. zwei Start-Requests, die beide
     * "keine aktive Buchung" sehen und beide eine neue Buchung anlegen).
     *
     * Muss innerhalb einer aktiven @Transactional aufgerufen werden,
     * sonst hat der Lock keine Wirkung.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Mitarbeiter m WHERE m.anmeldeCodeHash = :hash AND m.aktiv = true AND m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH")
    Optional<Mitarbeiter> findAktivenMenschZumAnmeldeCodeHashForUpdate(@Param("hash") String hash);

    /**
     * Sperrt den Mitarbeiter, damit sein Handy dieselbe Datei nicht zweimal gleichzeitig ablegt. Wartet höchstens
     * fünf Sekunden, sonst {@code PessimisticLockingFailureException}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT m FROM Mitarbeiter m WHERE m.id = :id")
    Optional<Mitarbeiter> sperreFuerScan(@Param("id") Long id);

    /**
     * Aktive Mitarbeiter (nur Menschen) für das FRITZ!Box-Telefonbuch, nur mit Nummer.
     * Je Zeile {@code [id, vorname, nachname, telefon (Handy), festnetz]}.
     */
    @Query("SELECT m.id, m.vorname, m.nachname, m.telefon, m.festnetz FROM Mitarbeiter m "
            + "WHERE m.aktiv = true AND m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH "
            + "AND ((m.telefon IS NOT NULL AND m.telefon <> '') OR (m.festnetz IS NOT NULL AND m.festnetz <> ''))")
    List<Object[]> findeFuerTelefonbuch();

    /**
     * Empfänger-Vorschläge im E-Mail-Center: aktive Menschen mit E-Mail, deren Vorname, Nachname,
     * „Vorname Nachname“ oder E-Mail das Muster enthält. {@code muster} kommt aus
     * {@code LikeMuster.enthaelt(…)}; Sortierung Nachname, Vorname, ID, Anzahl über {@code seite}.
     */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.MitarbeiterKontaktTreffer("
            + "m.id, m.vorname, m.nachname, m.email) FROM Mitarbeiter m "
            + "WHERE m.aktiv = true AND m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH "
            + "AND m.email IS NOT NULL AND trim(m.email) <> '' "
            + "AND (lower(m.vorname) LIKE :muster ESCAPE '\\' OR lower(m.nachname) LIKE :muster ESCAPE '\\' "
            + "OR lower(concat(m.vorname, ' ', m.nachname)) LIKE :muster ESCAPE '\\' "
            + "OR lower(m.email) LIKE :muster ESCAPE '\\') "
            + "ORDER BY lower(m.nachname), lower(m.vorname), m.id")
    List<MitarbeiterKontaktTreffer> sucheKontakte(@Param("muster") String muster, Pageable seite);

    /**
     * Wer jeden Monat eine Lohnabrechnung bekommen muss: aktive Menschen außer
     * sozialversicherungsfreien Geschäftsführern. Ein Mitarbeiter mit Haken „Geschäftsführer“ zählt
     * nur mit Beschäftigungsart „Geschäftsführer sozialversicherungspflichtig“ – der Inhaber eines
     * Einzelunternehmens (Haken gesetzt, Beschäftigungsart oft noch „regulär“) bekommt keine
     * Abrechnung. Eine Abfrage für die Lückenprüfung der Erfolgsanalyse.
     */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.LohnpflichtigePerson("
            + "m.id, m.vorname, m.nachname, m.eintrittsdatum) FROM Mitarbeiter m "
            + "WHERE m.aktiv = true AND m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH "
            + "AND m.beschaeftigungsart <> org.example.kalkulationsprogramm.domain.Beschaeftigungsart.GF_SV_FREI "
            + "AND (m.istGeschaeftsfuehrer IS NULL OR m.istGeschaeftsfuehrer = false "
            + "OR m.beschaeftigungsart = org.example.kalkulationsprogramm.domain.Beschaeftigungsart.GF_SV_PFLICHTIG)")
    List<LohnpflichtigePerson> findLohnpflichtige();

    /**
     * Vor- und Nachnamen aller Menschen, auch ausgeschiedener, damit die E-Mail-KI sie nur als Beispielnamen sieht.
     * Je Zeile {@code [vorname, nachname]}; kleine Tabelle, deshalb ohne Seiten.
     */
    @Query("SELECT m.vorname, m.nachname FROM Mitarbeiter m "
            + "WHERE m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH ORDER BY m.id")
    List<Object[]> findeNamen();
}
