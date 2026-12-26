package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OutOfOfficeScheduleRepository extends JpaRepository<OutOfOfficeSchedule, Long> {

    // ==================== Persönliche Notizen ====================

    Optional<OutOfOfficeSchedule> findByIdAndBenutzerId(Long id, Long benutzerId);

    /** Laufende und künftige Notizen eines Benutzers, auch ausgeschaltete, nach Beginn. */
    @Query("SELECT s FROM OutOfOfficeSchedule s WHERE s.benutzer.id = :benutzerId AND s.endAt >= :heute ORDER BY s.startAt, s.id")
    List<OutOfOfficeSchedule> findLaufendeUndKuenftige(@Param("benutzerId") Long benutzerId, @Param("heute") LocalDate heute, Limit limit);

    /** Notizen eines Benutzers, die schon vorbei sind, die neueste zuerst. */
    @Query("SELECT s FROM OutOfOfficeSchedule s WHERE s.benutzer.id = :benutzerId AND s.endAt < :heute ORDER BY s.startAt DESC, s.id DESC")
    Page<OutOfOfficeSchedule> findVergangene(@Param("benutzerId") Long benutzerId, @Param("heute") LocalDate heute, Pageable seite);

    long countByBenutzerIdAndEndAtBefore(Long benutzerId, LocalDate heute);

    /** Eingeschaltete Notizen des Benutzers, die sich mit {@code von}–{@code bis} überschneiden, ohne {@code ausserId}. */
    @Query("SELECT s FROM OutOfOfficeSchedule s WHERE s.benutzer.id = :benutzerId AND s.active = true AND s.id <> :ausserId "
            + "AND s.startAt <= :bis AND s.endAt >= :von ORDER BY s.startAt, s.id")
    List<OutOfOfficeSchedule> findAktiveUeberschneidende(@Param("benutzerId") Long benutzerId, @Param("von") LocalDate von,
            @Param("bis") LocalDate bis, @Param("ausserId") Long ausserId, Limit limit);

    /** Nur Besitzer und Zeitraum einer persönlichen Notiz – für Listen, ohne den langen Text. */
    record Zeitraum(Long benutzerId, LocalDate von, LocalDate bis) {
    }

    /** Eingeschaltete Notizen dieser Benutzer, die laufen oder noch kommen, nach Beginn. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.OutOfOfficeScheduleRepository$Zeitraum(s.benutzer.id, s.startAt, s.endAt) "
            + "FROM OutOfOfficeSchedule s WHERE s.benutzer.id IN (:benutzerIds) AND s.active = true AND s.endAt >= :heute "
            + "ORDER BY s.startAt, s.id")
    List<Zeitraum> findAktiveZeitraeume(@Param("benutzerIds") Collection<Long> benutzerIds, @Param("heute") LocalDate heute);

    /** Alle Zeiträume des Benutzers, die {@code von}–{@code bis} berühren – auch ausgeschaltete. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.OutOfOfficeScheduleRepository$Zeitraum(s.benutzer.id, s.startAt, s.endAt) "
            + "FROM OutOfOfficeSchedule s WHERE s.benutzer.id = :benutzerId AND s.startAt <= :bis AND s.endAt >= :von")
    List<Zeitraum> findZeitraeume(@Param("benutzerId") Long benutzerId, @Param("von") LocalDate von, @Param("bis") LocalDate bis);

    // ==================== Notizen des Betriebs ====================

    Optional<OutOfOfficeSchedule> findByIdAndBenutzerIsNull(Long id);

    /** Alle Notizen des Betriebs, die neueste zuerst. */
    @Query("SELECT s FROM OutOfOfficeSchedule s WHERE s.benutzer IS NULL ORDER BY s.startAt DESC, s.id DESC")
    Page<OutOfOfficeSchedule> findBetrieb(Pageable seite);

    /** Notizen des Betriebs für gewählte Postfächer, die alle in {@code erlaubt} liegen, die neueste zuerst. */
    @Query("SELECT s FROM OutOfOfficeSchedule s WHERE s.benutzer IS NULL AND s.allePostfaecher = false "
            + "AND s.postfaecher IS NOT EMPTY "
            + "AND NOT EXISTS (SELECT p.id FROM OutOfOfficeSchedule s2 JOIN s2.postfaecher p WHERE s2 = s AND p.id NOT IN (:erlaubt)) "
            + "ORDER BY s.startAt DESC, s.id DESC")
    Page<OutOfOfficeSchedule> findBetriebNurMit(@Param("erlaubt") Collection<Long> erlaubt, Pageable seite);

    /** Eingeschalteter Firmenurlaub für alle Postfächer, der läuft oder noch kommt, nach Beginn. */
    @Query("SELECT s FROM OutOfOfficeSchedule s WHERE s.benutzer IS NULL AND s.allePostfaecher = true AND s.active = true "
            + "AND s.endAt >= :heute ORDER BY s.startAt, s.id")
    List<OutOfOfficeSchedule> findFirmenurlaub(@Param("heute") LocalDate heute, Limit limit);

    // ==================== Passende Notiz für eine eingehende Mail ====================
    // Alle: eingeschaltet, {@code tag} liegt im Zeitraum, die zuletzt beginnende zuerst.

    /** Persönliche Notizen aktiver Benutzer, denen dieses Postfach gerade zugeordnet ist. */
    @Query("SELECT s FROM OutOfOfficeSchedule s LEFT JOIN FETCH s.signature "
            + "WHERE s.benutzer.emailAbsender.id = :postfachId AND s.benutzer.active = true "
            + "AND s.active = true AND s.startAt <= :tag AND s.endAt >= :tag ORDER BY s.startAt DESC, s.id DESC")
    List<OutOfOfficeSchedule> findAktivePersoenliche(@Param("postfachId") Long postfachId, @Param("tag") LocalDate tag, Limit limit);

    /** Notizen des Betriebs, für die genau dieses Postfach gewählt ist. */
    @Query("SELECT s FROM OutOfOfficeSchedule s JOIN s.postfaecher p LEFT JOIN FETCH s.signature "
            + "WHERE p.id = :postfachId AND s.benutzer IS NULL AND s.allePostfaecher = false "
            + "AND s.active = true AND s.startAt <= :tag AND s.endAt >= :tag ORDER BY s.startAt DESC, s.id DESC")
    List<OutOfOfficeSchedule> findAktiveFuerPostfach(@Param("postfachId") Long postfachId, @Param("tag") LocalDate tag, Limit limit);

    /** Notizen des Betriebs für alle Postfächer. */
    @Query("SELECT s FROM OutOfOfficeSchedule s LEFT JOIN FETCH s.signature "
            + "WHERE s.benutzer IS NULL AND s.allePostfaecher = true "
            + "AND s.active = true AND s.startAt <= :tag AND s.endAt >= :tag ORDER BY s.startAt DESC, s.id DESC")
    List<OutOfOfficeSchedule> findAktiveFuerAlle(@Param("tag") LocalDate tag, Limit limit);

    /** Alte Notizen aus Betrieben ganz ohne Postfach; sie gelten für Mails des Standard-Kontos. */
    @Query("SELECT s FROM OutOfOfficeSchedule s LEFT JOIN FETCH s.signature "
            + "WHERE s.benutzer IS NULL AND s.allePostfaecher = false AND s.postfaecher IS EMPTY "
            + "AND s.active = true AND s.startAt <= :tag AND s.endAt >= :tag ORDER BY s.startAt DESC, s.id DESC")
    List<OutOfOfficeSchedule> findAktiveOhnePostfach(@Param("tag") LocalDate tag, Limit limit);

    /** Schaltet Notizen aus, deren letzter Tag vor {@code heute} liegt. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE OutOfOfficeSchedule s SET s.active = false WHERE s.active = true AND s.endAt < :heute")
    int schalteAbgelaufeneAus(@Param("heute") LocalDate heute);

    // ==================== Feste Signaturen (Altbestand) ====================

    /** Löst eine Signatur von allen Abwesenheitsnotizen, bevor sie gelöscht wird. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE OutOfOfficeSchedule s SET s.signature = null WHERE s.signature.id = :signaturId")
    int entferneSignatur(@Param("signaturId") Long signaturId);

    /** Laufende und geplante Notizen mit einer alten Signatur des Benutzers bekommen seine neue. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE OutOfOfficeSchedule s SET s.signature = :neue WHERE s.endAt >= :heute AND s.signature.id IN "
            + "(SELECT e.id FROM EmailSignature e WHERE e.besitzer.id = :profilId AND e.ausFirmenstandard = false)")
    int stelleSignaturUm(@Param("profilId") Long profilId, @Param("neue") EmailSignature neue, @Param("heute") LocalDate heute);
}
