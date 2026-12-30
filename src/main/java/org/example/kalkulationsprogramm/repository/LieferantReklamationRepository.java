package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LieferantReklamationRepository extends JpaRepository<LieferantReklamation, Long> {
    List<LieferantReklamation> findByLieferantIdOrderByStatusAscErstelltAmDesc(Long lieferantId);

    List<LieferantReklamation> findByStatusOrderByErstelltAmDesc(ReklamationStatus status);

    boolean existsByLieferscheinId(Long lieferscheinId);

    /** Nur solche aus einer Wareneingangskontrolle; sie lassen sich nicht löschen. */
    boolean existsByLieferscheinIdAndKontrolleIsNotNull(Long lieferscheinId);

    /** Nur von Hand angelegte. */
    boolean existsByLieferscheinIdAndKontrolleIsNull(Long lieferscheinId);
}
