package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.BelegAnhang;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BelegAnhangRepository extends JpaRepository<BelegAnhang, Long> {

    List<BelegAnhang> findByBelegIdOrderByIdAsc(Long belegId);

    long countByBelegId(Long belegId);

    /** Nur wenn der Anhang wirklich zu diesem Beleg gehört. */
    Optional<BelegAnhang> findByIdAndBelegId(Long id, Long belegId);
}
