package org.example.kalkulationsprogramm.repository;

import java.util.Optional;

import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil;
import org.springframework.data.jpa.repository.JpaRepository;

/** Urteile über Mails ({@code spam_urteil}); geschrieben nur vom Einordnungs-Kern. */
public interface SpamUrteilRepository extends JpaRepository<SpamUrteil, Long>, SpamUrteilRepositoryErweiterung {

    Optional<SpamUrteil> findByEmailId(Long emailId);
}
