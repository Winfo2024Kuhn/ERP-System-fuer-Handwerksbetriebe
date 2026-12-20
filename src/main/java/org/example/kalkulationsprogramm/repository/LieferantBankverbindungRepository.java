package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Bankverbindungen der Lieferanten (V472). Fachlich höchstens 50 je Lieferant. */
public interface LieferantBankverbindungRepository extends JpaRepository<LieferantBankverbindung, Long>,
        LieferantBankverbindungRepositoryErweiterung {

    /** Liste eines Lieferanten: Standard zuerst, dann aktive, dann nach ID. */
    @Query("""
            SELECT b FROM LieferantBankverbindung b
            WHERE b.lieferant.id = :lieferantId
            ORDER BY b.standard DESC, b.aktiv DESC, b.id ASC
            """)
    List<LieferantBankverbindung> findeFuerLieferant(@Param("lieferantId") Long lieferantId, Pageable seite);

    Optional<LieferantBankverbindung> findByIdAndLieferantId(Long id, Long lieferantId);

    Optional<LieferantBankverbindung> findByLieferantIdAndIban(Long lieferantId, String iban);

    long countByLieferantId(Long lieferantId);

    long countByLieferantIdAndAktivTrue(Long lieferantId);

    /** Aktive Verbindungen mehrerer Lieferanten auf einmal (Offene Posten, Sammelüberweisung – kein N+1). */
    @Query("""
            SELECT b FROM LieferantBankverbindung b
            WHERE b.aktiv = true AND b.lieferant.id IN :lieferantIds
            ORDER BY b.id ASC
            """)
    List<LieferantBankverbindung> findAktiveFuerLieferanten(@Param("lieferantIds") Collection<Long> lieferantIds);

    /** Unbestätigte, aktive Verbindungen samt Lieferant für die Glocke, jüngste zuerst. */
    @Query("""
            SELECT b FROM LieferantBankverbindung b JOIN FETCH b.lieferant
            WHERE b.bestaetigt = false AND b.aktiv = true
            ORDER BY b.erstelltAm DESC, b.id DESC
            """)
    List<LieferantBankverbindung> findeUnbestaetigteMitLieferant(Pageable seite);

    /** Nimmt allen anderen Verbindungen des Lieferanten den Standard (höchstens eine). */
    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("""
            UPDATE LieferantBankverbindung b SET b.standard = false
            WHERE b.lieferant.id = :lieferantId AND b.id <> :ausserId AND b.standard = true
            """)
    int entferneStandardAusser(@Param("lieferantId") Long lieferantId, @Param("ausserId") Long ausserId);
}
