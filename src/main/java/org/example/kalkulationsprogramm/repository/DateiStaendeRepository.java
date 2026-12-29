package org.example.kalkulationsprogramm.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.DateiStaende;
import org.example.kalkulationsprogramm.domain.DateiStaendeFehler;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

public interface DateiStaendeRepository extends JpaRepository<DateiStaende, Long> {

    /** Höchstens so lange (ms) wartet ein Aufruf, bis eine andere Arbeit an derselben Datei fertig ist. */
    String SPERRE_WARTEN_MS = "5000";

    /** Was die Hintergrundprüfung je Datei braucht. */
    record Eingeschaltet(Long id, String dateiname, Long geprueftGroesse, Instant geprueftGeaendertAm,
            DateiStaendeFehler letzterFehler) {
    }

    Optional<DateiStaende> findByDateiname(String dateiname);

    boolean existsByDateiname(String dateiname);

    /** Nur über {@code StaendeSperre} aufrufen: Dort wird der Stand nach dem Warten neu gelesen. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = SPERRE_WARTEN_MS))
    @Query("SELECT d FROM DateiStaende d WHERE d.dateiname = :dateiname")
    Optional<DateiStaende> findMitSperre(@Param("dateiname") String dateiname);

    @Query("SELECT d.dateiname FROM DateiStaende d WHERE d.aktiv = true AND d.dateiname IN :dateinamen")
    Set<String> findEingeschaltete(@Param("dateinamen") Collection<String> dateinamen);

    /** Eine Seite aller Kopfsätze nach der ID {@code nachId}, auch ausgeschalteter. */
    List<DateiStaende> findByIdGreaterThanOrderById(long nachId, Limit limit);

    /** Eine Seite eingeschalteter Dateien nach der ID {@code nachId}. */
    @Query("""
            SELECT new org.example.kalkulationsprogramm.repository.DateiStaendeRepository$Eingeschaltet(
                d.id, d.dateiname, d.geprueftGroesse, d.geprueftGeaendertAm, d.letzterFehler)
            FROM DateiStaende d WHERE d.aktiv = true AND d.id > :nachId ORDER BY d.id
            """)
    List<Eingeschaltet> findEingeschalteteNach(@Param("nachId") long nachId, Limit limit);
}
