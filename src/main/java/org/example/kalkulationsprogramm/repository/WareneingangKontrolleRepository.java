package org.example.kalkulationsprogramm.repository;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface WareneingangKontrolleRepository extends JpaRepository<WareneingangKontrolle, Long> {

    boolean existsByLieferscheinId(Long lieferscheinId);

    @Query("SELECT k FROM WareneingangKontrolle k JOIN FETCH k.mitarbeiter WHERE k.lieferschein.id = :lieferscheinId")
    Optional<WareneingangKontrolle> findeZuLieferschein(@Param("lieferscheinId") Long lieferscheinId);

    @Query("SELECT k FROM WareneingangKontrolle k JOIN FETCH k.mitarbeiter "
            + "WHERE k.mitarbeiter.id = :mitarbeiterId AND k.vorgangId = :vorgangId")
    Optional<WareneingangKontrolle> findeVorgang(@Param("mitarbeiterId") Long mitarbeiterId,
                                                 @Param("vorgangId") String vorgangId);

    /** Sperrt die Kontrolle, damit zwei gleichzeitige Fotos weder doppelt noch über die Höchstzahl hinaus landen. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT k FROM WareneingangKontrolle k WHERE k.id = :id AND k.mitarbeiter.id = :mitarbeiterId")
    Optional<WareneingangKontrolle> sperreEigene(@Param("id") Long id, @Param("mitarbeiterId") Long mitarbeiterId);

    /**
     * Fürs Klären und Berichtigen im Büro: Von zwei Gleichzeitigen wartet einer und sieht danach die neue Fassung.
     * Wer auch den Lieferschein sperrt, tut das vorher (Reihenfolge wie {@code WareneingangSchutz}).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT k FROM WareneingangKontrolle k WHERE k.lieferschein.id = :lieferscheinId")
    Optional<WareneingangKontrolle> sperreZuLieferschein(@Param("lieferscheinId") Long lieferscheinId);

    /**
     * Vor jeder Änderung an einer Reklamation: erst die Kontrolle, dann die Reklamation. Findet die Kontrolle auch,
     * wenn an ihr schon eine neuere Reklamation hängt.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT k FROM WareneingangKontrolle k WHERE k.id = "
            + "(SELECT r.kontrolle.id FROM LieferantReklamation r WHERE r.id = :reklamationId)")
    Optional<WareneingangKontrolle> sperreZuReklamation(@Param("reklamationId") Long reklamationId);

    /** Kontrollen vieler Lieferungen mit allem, was die Zurückstellung von Rechnungen braucht. */
    @Query("SELECT k FROM WareneingangKontrolle k LEFT JOIN FETCH k.reklamation LEFT JOIN FETCH k.positionen "
            + "WHERE k.lieferschein.id IN :lieferscheinIds")
    List<WareneingangKontrolle> findeMitPositionen(@Param("lieferscheinIds") Collection<Long> lieferscheinIds);

    /** Aus welcher Lieferung kommen diese Reklamationen? Die ohne Kontrolle fehlen. */
    @Query("SELECT k.reklamation.id AS reklamationId, k.lieferschein.id AS lieferungId FROM WareneingangKontrolle k "
            + "WHERE k.reklamation.id IN :reklamationIds")
    List<ReklamationLieferung> findeLieferungen(@Param("reklamationIds") Collection<Long> reklamationIds);

    interface ReklamationLieferung {
        Long getReklamationId();

        Long getLieferungId();
    }

    /** Welche dieser Dokumente schon kontrolliert sind. */
    @Query("SELECT k.lieferschein.id FROM WareneingangKontrolle k WHERE k.lieferschein.id IN :ids")
    List<Long> findeKontrollierte(@Param("ids") Collection<Long> ids);

    /** Der alte Lieferschein verschwindet, die Kontrolle gehört ab jetzt zum bleibenden. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE WareneingangKontrolle k SET k.lieferschein = :neu WHERE k.lieferschein.id = :alt")
    int haengeUm(@Param("alt") Long alt, @Param("neu") LieferantDokument neu);
}
