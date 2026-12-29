package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Vorauswahl für {@code service/textbezug/}: welche Rechnungen und welche Belegnummern sich für die Suche
 * im PDF-Text lohnen. Entschieden wird erst danach mit frisch geladenen Belegen.
 *
 * <p>E-Rechnung heißt überall: Typ RECHNUNG, Daten aus ZUGFeRD oder XML und ein PDF des Lieferanten
 * (keine selbst erzeugte Lesefassung).
 */
public interface TextbezugRepository extends Repository<LieferantDokument, Long> {

    /**
     * Nummern der Auftragsbestätigungen und Lieferscheine des Lieferanten im Zeitraum, die mit der
     * Rechnung noch nicht verknüpft sind.
     */
    @Query("SELECT DISTINCT gd.dokumentNummer FROM LieferantDokument d JOIN d.geschaeftsdaten gd "
            + "WHERE d.lieferant.id = :lieferantId AND d.typ IN ("
            + "org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "
            + "org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN) "
            + "AND gd.dokumentNummer IS NOT NULL AND gd.dokumentDatum BETWEEN :von AND :bis "
            + "AND NOT EXISTS (SELECT 1 FROM LieferantDokument r JOIN r.verknuepfteDokumente v "
            + "WHERE r.id = :rechnungId AND v.id = d.id)")
    List<String> findeOffeneVorgaengerNummern(@Param("rechnungId") Long rechnungId,
            @Param("lieferantId") Long lieferantId, @Param("von") LocalDate von, @Param("bis") LocalDate bis);

    /** E-Rechnungen des Lieferanten im Zeitraum ohne Verknüpfung zu diesem Beleg, blockweise nach ID. */
    @Query("SELECT d.id FROM LieferantDokument d JOIN d.geschaeftsdaten gd "
            + "WHERE d.lieferant.id = :lieferantId AND d.id > :nachId "
            + "AND d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG "
            + "AND gd.datenquelle IN ('ZUGFERD', 'XML') AND d.lesefassung = false "
            + "AND gd.dokumentDatum BETWEEN :von AND :bis "
            + "AND NOT EXISTS (SELECT 1 FROM LieferantDokument r JOIN r.verknuepfteDokumente v "
            + "WHERE r.id = d.id AND v.id = :vorgaengerId) ORDER BY d.id")
    List<Long> findeERechnungenOhneVorgaenger(@Param("vorgaengerId") Long vorgaengerId,
            @Param("lieferantId") Long lieferantId, @Param("von") LocalDate von, @Param("bis") LocalDate bis,
            @Param("nachId") Long nachId, Pageable block);

    /** Alle E-Rechnungen eines Lieferanten, blockweise nach ID (Neu-Verknüpfen von Hand). */
    @Query("SELECT d.id FROM LieferantDokument d JOIN d.geschaeftsdaten gd "
            + "WHERE d.lieferant.id = :lieferantId AND d.id > :nachId "
            + "AND d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG "
            + "AND gd.datenquelle IN ('ZUGFERD', 'XML') AND d.lesefassung = false ORDER BY d.id")
    List<Long> findeERechnungen(@Param("lieferantId") Long lieferantId, @Param("nachId") Long nachId,
            Pageable block);

    /** Alle E-Rechnungen ohne Bestell- und ohne Referenznummer, blockweise nach ID (Nachlauf). */
    @Query("SELECT d.id FROM LieferantDokument d JOIN d.geschaeftsdaten gd "
            + "WHERE d.id > :nachId AND d.lieferant IS NOT NULL "
            + "AND d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG "
            + "AND gd.datenquelle IN ('ZUGFERD', 'XML') AND d.lesefassung = false "
            + "AND (gd.bestellnummer IS NULL OR TRIM(gd.bestellnummer) = '') "
            + "AND (gd.referenzNummer IS NULL OR TRIM(gd.referenzNummer) = '') ORDER BY d.id")
    List<Long> findeERechnungenOhneNummern(@Param("nachId") Long nachId, Pageable block);
}
