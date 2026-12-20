package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.LieferantArtikelnummerIgnoriert;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Ausgeblendete Artikelnummern je Lieferant (V471) und die Liste der offenen Nummern
 * ({@link OffeneArtikelnummernRepositoryErweiterung}).
 */
public interface LieferantArtikelnummerIgnoriertRepository extends JpaRepository<LieferantArtikelnummerIgnoriert, Long>,
        OffeneArtikelnummernRepositoryErweiterung {

    /** @param externeArtikelnummer Schlüssel (getrimmt, Großbuchstaben), wie beim Ausblenden gespeichert */
    boolean existsByLieferantIdAndExterneArtikelnummer(Long lieferantId, String externeArtikelnummer);
}
