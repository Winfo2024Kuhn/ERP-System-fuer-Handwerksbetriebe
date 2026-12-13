package org.example.kalkulationsprogramm.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil;
import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.SpamUrteilArt;
import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.UrteilQuelle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Urteile über Mails ({@code spam_urteil}); geschrieben nur vom Einordnungs-Kern. */
public interface SpamUrteilRepository extends JpaRepository<SpamUrteil, Long>, SpamUrteilRepositoryErweiterung {

    Optional<SpamUrteil> findByEmailId(Long emailId);

    /** Für die Spam-Auswertung: Urteile einer Quelle und Art seit {@code ab}. */
    @Query("SELECT COUNT(u) FROM SpamUrteil u WHERE u.quelle = :quelle AND u.urteil = :urteil AND u.erstelltAm >= :ab")
    long zaehleAb(@Param("quelle") UrteilQuelle quelle, @Param("urteil") SpamUrteilArt urteil,
            @Param("ab") LocalDateTime ab);
}
