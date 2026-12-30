package org.example.kalkulationsprogramm.repository;

import java.util.Optional;
import org.example.kalkulationsprogramm.domain.WareneingangFoto;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WareneingangFotoRepository extends JpaRepository<WareneingangFoto, Long> {

    Optional<WareneingangFoto> findByKontrolle_IdAndFotoId(Long kontrolleId, String fotoId);

    long countByKontrolle_Id(Long kontrolleId);
}
