package org.example.kalkulationsprogramm.repository;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.WareneingangDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Lieferscheine aus Sicht des Wareneingangs (docs/WARENEINGANG.md). Liest nur. */
public interface LieferungRepository extends Repository<LieferantDokument, Long> {

    String ZEILE = "SELECT new org.example.kalkulationsprogramm.dto.WareneingangDto$Lieferung("
            + "d.id, l.lieferantenname, gd.dokumentNummer, gd.dokumentDatum, d.uploadDatum, "
            + "CASE WHEN d.attachment IS NOT NULL OR EXISTS (SELECT a.id FROM EmailAttachment a "
            + "WHERE a.lieferantDokument = d) THEN true ELSE false END) ";
    String AUS = "FROM LieferantDokument d JOIN d.lieferant l LEFT JOIN d.geschaeftsdaten gd "
            + "WHERE d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN ";
    String OFFEN = "AND d.ausgeblendet = false "
            + "AND NOT EXISTS (SELECT k.id FROM WareneingangKontrolle k WHERE k.lieferschein = d) ";
    String FILTER = "AND (CAST(:seit AS LocalDateTime) IS NULL OR d.uploadDatum >= :seit) "
            + "AND (:muster IS NULL OR lower(l.lieferantenname) LIKE :muster ESCAPE '\\' "
            + "OR lower(gd.dokumentNummer) LIKE :muster ESCAPE '\\') ";

    /**
     * Nicht kontrollierte, nicht ausgeblendete Lieferungen, neueste zuerst.
     *
     * @param seit   Eingang frühestens; {@code null} = ohne Grenze
     * @param muster fertiges Muster aus {@code LikeMuster.enthaelt} für Lieferant oder Nummer; {@code null} = alle
     */
    @Query(value = ZEILE + AUS + OFFEN + FILTER + "ORDER BY d.uploadDatum DESC, d.id DESC",
            countQuery = "SELECT COUNT(d) " + AUS + OFFEN + FILTER)
    Page<WareneingangDto.Lieferung> findeOffene(@Param("seit") LocalDateTime seit, @Param("muster") String muster,
                                                Pageable seite);

    @Query("SELECT COUNT(d) " + AUS + OFFEN + "AND d.uploadDatum >= :seit")
    long zaehleOffene(@Param("seit") LocalDateTime seit);

    /** Leer, wenn es das Dokument nicht gibt, es kein Lieferschein ist oder das Büro es ausgeblendet hat. */
    @Query(ZEILE + AUS + "AND d.ausgeblendet = false AND d.id = :id")
    Optional<WareneingangDto.Lieferung> findeLieferung(@Param("id") Long id);

    /** Welche dieser Dokumente eine Lieferung sind, die noch jemand kontrollieren muss. */
    @Query("SELECT d.id " + AUS + OFFEN + "AND d.id IN :ids")
    List<Long> findeOffeneIds(@Param("ids") Collection<Long> ids);

    /**
     * Sperrt den Lieferschein für die Dauer der Kontrolle. Wartet höchstens fünf Sekunden, sonst
     * {@code PessimisticLockingFailureException}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT d FROM LieferantDokument d WHERE d.id = :id AND d.ausgeblendet = false "
            + "AND d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN")
    Optional<LieferantDokument> sperre(@Param("id") Long id);

    /**
     * Sperrt Dokumente jeder Art, nach ID sortiert gegen Deadlocks. Braucht jemand auch die Geschäftsdaten, sperrt er
     * die zuerst, siehe {@link LieferantGeschaeftsdokumentRepository#sperreZumBereinigen}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT d FROM LieferantDokument d WHERE d.id IN :ids ORDER BY d.id")
    List<LieferantDokument> sperreAlle(@Param("ids") Collection<Long> ids);

    /**
     * Wie {@link #sperreAlle}, liest aber nur die ID. Für einen Beleg, der in dieser Transaktion schon geladen ist:
     * Hat ihn inzwischen jemand geändert, bräche {@link #sperreAlle} wegen der Versionsnummer ab. Danach mit
     * {@code refresh} neu laden.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT d.id FROM LieferantDokument d WHERE d.id = :id")
    Optional<Long> sperreGeladenes(@Param("id") Long id);

    /** Unmittelbar verknüpfte, nicht ausgeblendete Dokumente einer Art, egal in welcher Richtung; älteste zuerst. */
    @Query("SELECT n FROM LieferantDokument n LEFT JOIN FETCH n.geschaeftsdaten "
            + "WHERE n.typ = :typ AND n.ausgeblendet = false AND n.id <> :id "
            + "AND (EXISTS (SELECT v.id FROM n.verknuepfteDokumente v WHERE v.id = :id) "
            + "OR EXISTS (SELECT w.id FROM n.verknuepftVon w WHERE w.id = :id)) ORDER BY n.id")
    List<LieferantDokument> findeVerknuepfte(@Param("id") Long id, @Param("typ") LieferantDokumentTyp typ);
}
