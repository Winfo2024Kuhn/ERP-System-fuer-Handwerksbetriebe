package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

import java.util.Optional;

public interface KasseEinstellungRepository extends JpaRepository<KasseEinstellung, Long> {

    /**
     * Liefert die Singleton-Konfiguration (die V319-Migration legt sie an).
     * Falls aus irgendeinem Grund leer, liefert Optional.empty().
     */
    @Query("SELECT k FROM KasseEinstellung k ORDER BY k.id ASC")
    Optional<KasseEinstellung> findSingleton();

    /** Wie {@link #findSingleton()}, gesperrt bis zum Commit: So zahlt niemand dasselbe Gehalt gleichzeitig zweimal aus. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT k FROM KasseEinstellung k ORDER BY k.id ASC")
    Optional<KasseEinstellung> findSingletonZumAendern();
}
