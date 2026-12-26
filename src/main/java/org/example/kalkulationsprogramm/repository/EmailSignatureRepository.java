package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailSignatureRepository extends JpaRepository<EmailSignature, Long> {

    Optional<EmailSignature> findFirstByIsSystemDefaultTrue();

    /** Vom Programm erzeugte Signaturen dieser Benutzer, je Benutzer höchstens eine. */
    List<EmailSignature> findByBesitzerIdInAndAusFirmenstandardTrue(Collection<Long> besitzerIds);

    /** Früher selbst gestaltete Signaturen eines Benutzers mit Formulardaten, die zuletzt geänderte zuerst. */
    List<EmailSignature> findByBesitzerIdAndAusFirmenstandardFalseAndVorlageDatenIsNotNullOrderByUpdatedAtDescIdDesc(Long besitzerId);

    /** Alte Firmen-Vorlagen mit Formulardaten, die zuletzt geänderte zuerst – Vorbelegung für den ersten Firmenstandard. */
    List<EmailSignature> findTop5ByFirmenVorlageTrueAndVorlageDatenIsNotNullOrderByUpdatedAtDescIdDesc();

    @Modifying
    @Query("UPDATE EmailSignature s SET s.isSystemDefault = false WHERE s.isSystemDefault = true AND s.id <> :keepId")
    int clearSystemDefaultExcept(@Param("keepId") Long keepId);
}
