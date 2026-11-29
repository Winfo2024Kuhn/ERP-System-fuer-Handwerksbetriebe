package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.StundensatzZusatzkosten;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StundensatzZusatzkostenRepository extends JpaRepository<StundensatzZusatzkosten, Long> {

    @Query("SELECT z FROM StundensatzZusatzkosten z WHERE z.jahr = :jahr ORDER BY z.id ASC")
    List<StundensatzZusatzkosten> findByJahrSortiert(@Param("jahr") Integer jahr);

    long countByJahr(Integer jahr);

    Optional<StundensatzZusatzkosten> findByIdAndJahr(Long id, Integer jahr);
}
