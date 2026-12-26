package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

public interface FrontendUserProfileRepository extends JpaRepository<FrontendUserProfile, Long> {

    Optional<FrontendUserProfile> findByDisplayNameIgnoreCase(String displayName);

    Optional<FrontendUserProfile> findByUsernameIgnoreCase(String username);

    Optional<FrontendUserProfile> findByMitarbeiterIdAndActiveTrue(Long mitarbeiterId);

    List<FrontendUserProfile> findByEmailAbsenderId(Long emailAbsenderId);

    List<FrontendUserProfile> findByEmailAbsenderIsNotNull();

    /** Postfächer, die einem Benutzer als eigenes gehören – alle anderen sind allgemeine (info@, buero@). */
    @Query("SELECT DISTINCT p.emailAbsender.id FROM FrontendUserProfile p WHERE p.emailAbsender IS NOT NULL")
    List<Long> findEmailAbsenderIdsMitBesitzer();

    boolean existsByUsernameIgnoreCase(String username);

    /** Nur „aktiv?“ – ohne die eager geladenen Verknüpfungen; läuft bei jeder Anfrage (SitzungsRechteFilter). */
    @Query("SELECT p.active FROM FrontendUserProfile p WHERE p.id = :id")
    Optional<Boolean> findAktivById(@Param("id") Long id);

    /** Nur die Rollen eines Benutzers; läuft bei jeder Anfrage (SitzungsRechteFilter). */
    @Query("SELECT r FROM FrontendUserProfile p JOIN p.roleSet r WHERE p.id = :id")
    Set<FrontendUserRole> findRollenById(@Param("id") Long id);

    long countByUsernameIsNotNull();

    @Query("SELECT COUNT(p) FROM FrontendUserProfile p " +
           "JOIN p.roleSet r " +
           "WHERE p.active = true AND r = :role AND p.id <> :excludedId")
    long countActiveByRoleExcludingId(@Param("role") FrontendUserRole role, @Param("excludedId") Long excludedId);

    /**
     * Aktive Benutzer mit allem, was in ihrer Signatur steht. Die Rollen lädt Hibernate gebündelt nach: Im selben Join
     * käme jeder Benutzer je Rolle und Abteilung einmal.
     */
    @Query("SELECT DISTINCT p FROM FrontendUserProfile p LEFT JOIN FETCH p.emailAbsender "
            + "LEFT JOIN FETCH p.mitarbeiter m LEFT JOIN FETCH m.abteilungen "
            + "WHERE p.active = true")
    List<FrontendUserProfile> findAktiveFuerSignatur();

    /** Wie {@link #findAktiveFuerSignatur()}, nur für diese Benutzer. */
    @Query("SELECT DISTINCT p FROM FrontendUserProfile p LEFT JOIN FETCH p.emailAbsender "
            + "LEFT JOIN FETCH p.mitarbeiter m LEFT JOIN FETCH m.abteilungen "
            + "WHERE p.active = true AND p.id IN (:ids)")
    List<FrontendUserProfile> findAktiveFuerSignatur(@Param("ids") Collection<Long> ids);

    /** IDs der aktiven Benutzer, sortiert nach Name; die Seite holt danach die Benutzer selbst. */
    @Query("SELECT p.id FROM FrontendUserProfile p WHERE p.active = true ORDER BY LOWER(p.displayName) ASC, p.id ASC")
    Page<Long> findAktiveIdsNachName(Pageable seite);

    /**
     * Wie {@link #findAktiveIdsNachName}, nur Benutzer, deren Anzeigename oder Mitarbeiter-Name zum Muster passt.
     *
     * @param muster Kleinbuchstaben, aus {@link org.example.kalkulationsprogramm.util.LikeMuster#enthaelt}
     */
    @Query("SELECT p.id FROM FrontendUserProfile p LEFT JOIN p.mitarbeiter m WHERE p.active = true "
            + "AND (LOWER(p.displayName) LIKE :muster ESCAPE '\\' "
            + "OR LOWER(CONCAT(COALESCE(m.vorname, ''), ' ', COALESCE(m.nachname, ''))) LIKE :muster ESCAPE '\\') "
            + "ORDER BY LOWER(p.displayName) ASC, p.id ASC")
    Page<Long> findAktiveIdsNachNameUndSuche(@Param("muster") String muster, Pageable seite);

    /** Höchstens so lange (ms) wartet {@link #findAktivenZumSperren} auf eine gesperrte Zeile. */
    String SPERRE_WARTEN_MS = "5000";

    /**
     * Aktiver Benutzer mit Zeilensperre: Wer zu ihm etwas speichert, das sich nicht überschneiden darf (Abwesenheiten),
     * kommt nacheinander dran, auch bei einem Doppelklick.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = SPERRE_WARTEN_MS))
    @Query("SELECT p FROM FrontendUserProfile p WHERE p.id = :id AND p.active = true")
    Optional<FrontendUserProfile> findAktivenZumSperren(@Param("id") Long id);

    @Query("SELECT p.id FROM FrontendUserProfile p WHERE p.mitarbeiter.id = :mitarbeiterId")
    List<Long> findIdsByMitarbeiter(@Param("mitarbeiterId") Long mitarbeiterId);

    @Query("SELECT p.id FROM FrontendUserProfile p JOIN p.mitarbeiter m JOIN m.abteilungen a WHERE a.id = :abteilungId")
    List<Long> findIdsByAbteilung(@Param("abteilungId") Long abteilungId);

    @Query("SELECT p.id FROM FrontendUserProfile p WHERE p.emailAbsender.id = :postfachId")
    List<Long> findIdsByPostfach(@Param("postfachId") Long postfachId);

    boolean existsByDefaultSignatureId(Long signaturId);
}
