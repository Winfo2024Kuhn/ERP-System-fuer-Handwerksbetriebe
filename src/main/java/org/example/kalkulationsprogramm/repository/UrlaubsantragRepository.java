package org.example.kalkulationsprogramm.repository;

import jakarta.persistence.LockModeType;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface UrlaubsantragRepository extends JpaRepository<Urlaubsantrag, Long> {
    /** Anträge aller Mitarbeiter mit diesem Stand, seitenweise. */
    @EntityGraph(attributePaths = "mitarbeiter")
    Page<Urlaubsantrag> findByStatus(Urlaubsantrag.Status status, Pageable seite);

    List<Urlaubsantrag> findByMitarbeiterIdOrderByVonDatumDesc(Long mitarbeiterId);

    /**
     * Zum Ändern des Stands: Wer gleichzeitig über denselben Antrag entscheidet, wartet und sieht danach den neuen Stand.
     * Nur über {@code AntragSperre} aufrufen, die zuerst den Mitarbeiter sperrt.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Urlaubsantrag> findMitSperreById(Long id);

    @Query("SELECT u.mitarbeiter.id FROM Urlaubsantrag u WHERE u.id = :id")
    Optional<Long> findMitarbeiterId(@Param("id") Long id);

    /** Eigene Anträge für „Meine Anträge“, seitenweise; {@code status} leer = alle. */
    @Query("SELECT u FROM Urlaubsantrag u WHERE u.mitarbeiter.id = :mitarbeiterId AND (:status IS NULL OR u.status = :status)")
    Page<Urlaubsantrag> findEigene(@Param("mitarbeiterId") Long mitarbeiterId, @Param("status") Urlaubsantrag.Status status, Pageable seite);

    /** Offene Anfragen zum Zurückziehen, die älteste zuerst. */
    @Query(value = "SELECT u FROM Urlaubsantrag u JOIN FETCH u.mitarbeiter WHERE u.status = 'GENEHMIGT' "
            + "AND u.rueckzugBeantragtAm IS NOT NULL ORDER BY u.rueckzugBeantragtAm NULLS FIRST, u.id",
            countQuery = "SELECT COUNT(u) FROM Urlaubsantrag u WHERE u.status = 'GENEHMIGT' AND u.rueckzugBeantragtAm IS NOT NULL")
    Page<Urlaubsantrag> findRueckzuege(Pageable seite);

    /**
     * Was die Glocke „Meine Anträge“ angehen kann: genehmigter Urlaub, der noch nicht vorbei ist, und alles, was ab
     * {@code grenze} entschieden wurde. Neueste zuerst.
     */
    @Query("SELECT u FROM Urlaubsantrag u WHERE u.mitarbeiter.id = :mitarbeiterId "
            + "AND ((u.typ = 'URLAUB' AND u.status = 'GENEHMIGT' AND u.bisDatum >= :heute) "
            + "OR (u.status <> 'OFFEN' AND u.entschiedenAm >= :grenze)) "
            + "ORDER BY u.entschiedenAm DESC NULLS LAST, u.id DESC")
    List<Urlaubsantrag> findFuerGlocke(@Param("mitarbeiterId") Long mitarbeiterId, @Param("heute") LocalDate heute,
            @Param("grenze") LocalDateTime grenze, Limit limit);

    @Query("SELECT u FROM Urlaubsantrag u WHERE u.mitarbeiter.id = :mitarbeiterId " +
            "AND u.status NOT IN ('ABGELEHNT', 'STORNIERT') " +
            "AND ((u.vonDatum <= :end) AND (u.bisDatum >= :start))")
    List<Urlaubsantrag> findOverlapping(@Param("mitarbeiterId") Long mitarbeiterId,
            @Param("start") LocalDate start,
            @Param("end") LocalDate end);

    List<Urlaubsantrag> findByMitarbeiterIdAndVonDatumBetweenOrderByVonDatumDesc(Long mitarbeiterId, LocalDate start,
            LocalDate end);

    List<Urlaubsantrag> findByMitarbeiterIdAndStatusOrderByVonDatumDesc(Long mitarbeiterId,
            Urlaubsantrag.Status status);

    /** Entschiedene Anträge, deren Entscheidung der Mitarbeiter noch nicht bestätigt hat (neueste zuerst). */
    @Query("SELECT u FROM Urlaubsantrag u WHERE u.mitarbeiter.id = :mitarbeiterId " +
            "AND u.entscheidungGesehen = false AND u.status IN (:status) " +
            "ORDER BY u.entschiedenAm DESC NULLS LAST, u.id DESC")
    List<Urlaubsantrag> findUngeseheneEntscheidungen(@Param("mitarbeiterId") Long mitarbeiterId,
            @Param("status") Collection<Urlaubsantrag.Status> status);
}
