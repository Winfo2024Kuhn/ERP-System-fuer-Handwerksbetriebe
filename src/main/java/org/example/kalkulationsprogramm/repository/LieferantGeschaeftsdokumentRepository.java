package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LieferantGeschaeftsdokumentRepository extends JpaRepository<LieferantGeschaeftsdokument, Long>, LieferantGeschaeftsdokumentRepositoryErweiterung {

        /**
         * Findet Geschäftsdaten anhand der Dokumentnummer.
         */
        Optional<LieferantGeschaeftsdokument> findByDokumentNummer(String dokumentNummer);

        /**
         * Findet Geschäftsdaten mit passender Referenznummer beim angegebenen
         * Lieferanten. Wie alle Nummern-Vergleiche hier ohne Groß-/Kleinschreibung:
         * MySQL vergleicht über die Kollation so, PostgreSQL nur mit {@code lower()}
         * ("RE-123" und "re-123" sind derselbe Beleg).
         */
        @Query("SELECT gd FROM LieferantGeschaeftsdokument gd " +
                        "WHERE gd.dokument.lieferant.id = :lieferantId " +
                        "AND lower(gd.dokumentNummer) = lower(:referenzNummer)")
        List<LieferantGeschaeftsdokument> findByLieferantIdAndDokumentNummer(
                        @Param("lieferantId") Long lieferantId,
                        @Param("referenzNummer") String referenzNummer);

        /** Wie {@link #findByLieferantIdAndDokumentNummer} für viele auf einmal; Nummern kleingeschrieben. */
        @Query("SELECT gd FROM LieferantGeschaeftsdokument gd JOIN FETCH gd.dokument d " +
                        "WHERE d.lieferant.id IN :lieferantIds AND lower(gd.dokumentNummer) IN :nummern")
        List<LieferantGeschaeftsdokument> findeZuNummern(@Param("lieferantIds") Collection<Long> lieferantIds,
                        @Param("nummern") Collection<String> nummern);

        /**
         * Prüft ob ein Dokument mit der Dokumentnummer und Bruttobetrag bereits beim
         * Lieferanten existiert.
         */
        @Query("SELECT CASE WHEN COUNT(gd) > 0 THEN true ELSE false END " +
                        "FROM LieferantGeschaeftsdokument gd " +
                        "WHERE gd.dokument.lieferant.id = :lieferantId " +
                        "AND lower(gd.dokumentNummer) = lower(:dokumentNummer) " +
                        "AND gd.betragBrutto = :betragBrutto")
        boolean existsByLieferantIdAndDokumentNummerAndBetragBrutto(
                        @Param("lieferantId") Long lieferantId,
                        @Param("dokumentNummer") String dokumentNummer,
                        @Param("betragBrutto") java.math.BigDecimal betragBrutto);

        /**
         * Findet alle Eingangsrechnungen die noch nicht bezahlt sind. Entscheidend
         * ist allein {@code bezahlt}; {@code bereitsGezahlt} ist nur ein Hinweis.
         * Inkludiert RECHNUNG und EINGANGSRECHNUNG Typen.
         */
        @Query("SELECT gd FROM LieferantGeschaeftsdokument gd " +
                        "JOIN gd.dokument d " +
                        "WHERE d.typ IN (org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG, org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.GUTSCHRIFT) "
                        +
                        "AND gd.bezahlt = false " +
                        "ORDER BY gd.zahlungsziel ASC NULLS LAST, gd.dokumentDatum ASC NULLS FIRST")
        List<LieferantGeschaeftsdokument> findAllOffeneEingangsrechnungen();

        /**
         * Findet alle offenen Eingangsrechnungen die genehmigt sind (für Buchhaltung).
         * Inkludiert RECHNUNG und EINGANGSRECHNUNG Typen.
         */
        @Query("SELECT gd FROM LieferantGeschaeftsdokument gd " +
                        "JOIN gd.dokument d " +
                        "WHERE d.typ IN (org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG, org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.GUTSCHRIFT) "
                        +
                        "AND gd.bezahlt = false " +
                        "AND gd.genehmigt = true " +
                        "ORDER BY gd.zahlungsziel ASC NULLS LAST, gd.dokumentDatum ASC NULLS FIRST")
        List<LieferantGeschaeftsdokument> findAllOffeneGenehmigte();

        /**
         * Findet alle Eingangsrechnungen (bezahlt und unbezahlt) für Übersicht.
         * Inkludiert RECHNUNG und EINGANGSRECHNUNG Typen.
         */
        @Query("SELECT gd FROM LieferantGeschaeftsdokument gd " +
                        "JOIN gd.dokument d " +
                        "WHERE d.typ IN (org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG, org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.GUTSCHRIFT) "
                        +
                        "ORDER BY gd.dokumentDatum DESC NULLS LAST")
        List<LieferantGeschaeftsdokument> findAllEingangsrechnungen();

        /**
         * Findet alle genehmigten Eingangsrechnungen (für Buchhaltung).
         * Inkludiert RECHNUNG und EINGANGSRECHNUNG Typen.
         */
        @Query("SELECT gd FROM LieferantGeschaeftsdokument gd " +
                        "JOIN gd.dokument d " +
                        "WHERE d.typ IN (org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG, org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.GUTSCHRIFT) "
                        +
                        "AND gd.genehmigt = true " +
                        "ORDER BY gd.dokumentDatum DESC NULLS LAST")
        List<LieferantGeschaeftsdokument> findAllGenehmigte();

        /**
         * Findet alle Lieferanten-Rechnungen in einem Datumsbereich (für
         * Erfolgsanalyse).
         */
        @Query("SELECT gd FROM LieferantGeschaeftsdokument gd " +
                        "JOIN gd.dokument d " +
                        "WHERE d.typ IN (org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG, org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.GUTSCHRIFT) "
                        +
                        "AND gd.dokumentDatum BETWEEN :startDate AND :endDate")
        List<LieferantGeschaeftsdokument> findRechnungenByDatumBetween(
                        @Param("startDate") java.time.LocalDate startDate,
                        @Param("endDate") java.time.LocalDate endDate);

        /**
         * Findet alle LieferantGeschaeftsdokumente in einem Datumsbereich – ohne Typ-Filter,
         * für die Dokumentübersicht (umfasst auch Auftragsbestätigungen, Lieferscheine etc.).
         * Ohne erkanntes Dokumentdatum zählt das Eingangsdatum (Upload) – sonst fielen
         * z. B. Werkstoffzeugnisse ohne Datum aus jedem Jahres- und Monatsfilter.
         */
        @Query("SELECT gd FROM LieferantGeschaeftsdokument gd " +
                        "JOIN FETCH gd.dokument d " +
                        "LEFT JOIN FETCH d.lieferant " +
                        "WHERE COALESCE(gd.dokumentDatum, CAST(d.uploadDatum AS LocalDate)) " +
                        "BETWEEN :startDate AND :endDate " +
                        "ORDER BY gd.dokumentDatum DESC NULLS LAST")
        List<LieferantGeschaeftsdokument> findAllByDatumOderEingangBetween(
                        @Param("startDate") java.time.LocalDate startDate,
                        @Param("endDate") java.time.LocalDate endDate);

        /**
         * Findet alle LieferantGeschaeftsdokumente – ohne Typ-Filter, für die Dokumentübersicht.
         */
        @Query("SELECT gd FROM LieferantGeschaeftsdokument gd " +
                        "ORDER BY gd.dokumentDatum DESC NULLS LAST")
        List<LieferantGeschaeftsdokument> findAllSortedByDatum();

        /**
         * Findet alle bezahlten Lieferanten-Rechnungen in einem Zeitraum
         * basierend auf dem Bezahlt-Datum (für Erfolgsanalyse - Kosten
         * werden im Monat der tatsächlichen Zahlung angezeigt).
         */
        @Query("SELECT gd FROM LieferantGeschaeftsdokument gd " +
                        "JOIN gd.dokument d " +
                        "WHERE d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG " +
                        "AND gd.bezahlt = true " +
                        "AND gd.bezahltAm BETWEEN :startDate AND :endDate")
        List<LieferantGeschaeftsdokument> findBezahlteRechnungenByBezahltAmBetween(
                        @Param("startDate") java.time.LocalDate startDate,
                        @Param("endDate") java.time.LocalDate endDate);

        /**
         * Zählt die Anzahl der Bestellungen (Auftragsbestätigungen) für einen
         * Lieferanten. Eine geänderte Auftragsbestätigung zählt nur einmal.
         */
        @NativeQuery("SELECT COUNT(*) FROM lieferant_dokument d " +
                        "WHERE d.lieferant_id = :lieferantId " +
                        "AND d.typ = 'AUFTRAGSBESTAETIGUNG' AND " + UeberholteBelege.GILT_NOCH_SQL)
        Long countBestellungenByLieferantId(@Param("lieferantId") Long lieferantId);

        /**
         * Berechnet die Gesamtkosten (Summe aller Rechnungen Netto) für einen
         * Lieferanten.
         */
        @NativeQuery("SELECT COALESCE(SUM(gd.betrag_netto), 0) " +
                        "FROM lieferant_geschaeftsdokument gd " +
                        "JOIN lieferant_dokument d ON gd.id = d.id " +
                        "WHERE d.lieferant_id = :lieferantId " +
                        "AND d.typ = 'RECHNUNG'")
        Double sumGesamtkostenByLieferantId(@Param("lieferantId") Long lieferantId);

        /**
         * Lieferantenkosten pro Jahr (für Erfolgsanalyse).
         * Gibt Jahreszahl und Summe Netto aller Rechnungen zurück.
         */
        @NativeQuery("SELECT EXTRACT(YEAR FROM gd.dokument_datum) as jahr, " +
                        "COUNT(DISTINCT d.id) as bestellungen, " +
                        "COALESCE(SUM(gd.betrag_netto), 0) as netto " +
                        "FROM lieferant_geschaeftsdokument gd " +
                        "JOIN lieferant_dokument d ON gd.id = d.id " +
                        "WHERE d.typ = 'RECHNUNG' " +
                        "AND gd.dokument_datum IS NOT NULL " +
                        "GROUP BY EXTRACT(YEAR FROM gd.dokument_datum) " +
                        "ORDER BY EXTRACT(YEAR FROM gd.dokument_datum) DESC")
        java.util.List<Object[]> getLieferantenkostenProJahr();

        /**
         * Lieferanten-Performance: Statistik pro Lieferant (Bestellungen und Summe
         * Netto).
         */
        @NativeQuery("SELECT l.lieferantenname, " +
                        "COUNT(CASE WHEN d.typ = 'AUFTRAGSBESTAETIGUNG' AND " + UeberholteBelege.GILT_NOCH_SQL +
                        "THEN 1 END) as bestellungen, " +
                        "SUM(CASE WHEN d.typ = 'RECHNUNG' THEN gd.betrag_netto ELSE 0 END) as netto " +
                        "FROM lieferanten l " +
                        "LEFT JOIN lieferant_dokument d ON d.lieferant_id = l.id " +
                        "LEFT JOIN lieferant_geschaeftsdokument gd ON gd.id = d.id " +
                        "GROUP BY l.id, l.lieferantenname " +
                        "HAVING COUNT(d.id) > 0 " +
                        "ORDER BY netto DESC")
        java.util.List<Object[]> getLieferantenPerformance();

        /**
         * Lieferanten-Performance gefiltert nach Jahr und optionalem Monat.
         */
        @NativeQuery("SELECT l.lieferantenname, " +
                        "COUNT(CASE WHEN d.typ = 'AUFTRAGSBESTAETIGUNG' AND " + UeberholteBelege.GILT_NOCH_SQL +
                        "THEN 1 END) as bestellungen, " +
                        "SUM(CASE WHEN d.typ = 'RECHNUNG' THEN gd.betrag_netto ELSE 0 END) as netto " +
                        "FROM lieferanten l " +
                        "LEFT JOIN lieferant_dokument d ON d.lieferant_id = l.id " +
                        "LEFT JOIN lieferant_geschaeftsdokument gd ON gd.id = d.id " +
                        "WHERE (gd.dokument_datum IS NULL OR " +
                        "       (EXTRACT(YEAR FROM gd.dokument_datum) = :jahr " +
                        // COALESCE statt ":monat IS NULL": PostgreSQL kann den Typ eines leeren
                        // Parameters sonst nicht bestimmen
                        "        AND EXTRACT(MONTH FROM gd.dokument_datum) = COALESCE(:monat, EXTRACT(MONTH FROM gd.dokument_datum)))) " +
                        "GROUP BY l.id, l.lieferantenname " +
                        "HAVING SUM(CASE WHEN d.typ = 'RECHNUNG' THEN gd.betrag_netto ELSE 0 END) > 0 " +
                        "ORDER BY netto DESC")
        java.util.List<Object[]> getLieferantenPerformanceFiltered(
                        @Param("jahr") Integer jahr,
                        @Param("monat") Integer monat);

        /**
         * Prüft ob ein Dokument mit der Dokumentnummer bereits beim Lieferanten existiert.
         * Nur die Nummer: Ob es dasselbe Papier ist (Art, Betrag bei Scans), entscheidet
         * {@code service/beleg/DoppelSuche#nummerVergeben}.
         */
        @Query("SELECT CASE WHEN COUNT(gd) > 0 THEN true ELSE false END " +
                        "FROM LieferantGeschaeftsdokument gd " +
                        "WHERE gd.dokument.lieferant.id = :lieferantId " +
                        "AND lower(gd.dokumentNummer) = lower(:dokumentNummer)")
        boolean existsByLieferantIdAndDokumentNummer(
                        @Param("lieferantId") Long lieferantId,
                        @Param("dokumentNummer") String dokumentNummer);

        /**
         * Doppelte Belege: gleicher Lieferant, gleiche Dokumentart und gleiche Nummer. Ein Lieferschein
         * und eine Rechnung mit derselben Nummer sind zwei Papiere. Profilkennungen ({@code urn:…}) und
         * leere Nummern sagen nichts über das Papier und zählen nie als Doppel, ebenso Belege ohne Art.
         * Zeilen: {@code [id, dokumentNummer, lieferantId, lieferantenname, typ]}, je Gruppe das
         * älteste (kleinste ID) zuerst. Welcher Beleg bleibt, entscheidet
         * {@code service/lieferantduplikat/DoppelZusammenfuehrung}.
         */
        @NativeQuery("SELECT gd.id, gd.dokument_nummer, d.lieferant_id, l.lieferantenname, d.typ " +
                        "FROM lieferant_geschaeftsdokument gd " +
                        "JOIN lieferant_dokument d ON gd.id = d.id " +
                        "JOIN lieferanten l ON d.lieferant_id = l.id " +
                        "WHERE d.typ IS NOT NULL AND TRIM(gd.dokument_nummer) <> '' " +
                        "AND LOWER(gd.dokument_nummer) NOT LIKE 'urn:%' " +
                        "AND (d.lieferant_id, d.typ, gd.dokument_nummer) IN (" +
                        "   SELECT d2.lieferant_id, d2.typ, gd2.dokument_nummer " +
                        "   FROM lieferant_geschaeftsdokument gd2 " +
                        "   JOIN lieferant_dokument d2 ON gd2.id = d2.id " +
                        "   WHERE d2.typ IS NOT NULL AND TRIM(gd2.dokument_nummer) <> '' " +
                        "   AND LOWER(gd2.dokument_nummer) NOT LIKE 'urn:%' " +
                        "   GROUP BY d2.lieferant_id, d2.typ, gd2.dokument_nummer " +
                        "   HAVING COUNT(*) > 1" +
                        ") " +
                        "ORDER BY d.lieferant_id, d.typ, gd.dokument_nummer, gd.id")
        java.util.List<Object[]> findAllDuplicates();

        /**
         * Sperrt die Geschäftsdaten (bezahlt, freigegeben, Nummer) vor dem Löschen von Doppeln, nach ID
         * sortiert gegen Deadlocks. Die Geschäftsdaten sind bewusst die Wurzel: Mit {@code JOIN FETCH} vom
         * Dokument aus sperrt PostgreSQL nur das Dokument. Wartet höchstens {@link #SPERRE_WARTEN_MS} ms auf
         * eine andere Speicherung, sonst {@code PessimisticLockingFailureException}. Danach gilt der neue
         * Stand, aber nur, wenn die Belege in dieser Transaktion noch nicht geladen waren.
         *
         * <p>Reihenfolge für alle, die mehr als eine Zeile sperren: erst die Geschäftsdaten, dann die Dokumente
         * ({@link LieferungRepository#sperreAlle}), jeweils nach ID. Wer nur ein Dokument sperrt und danach nichts
         * weiter (Kontrolle am Handy), kommt niemandem in die Quere.
         */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = SPERRE_WARTEN_MS))
        @Query("SELECT gd FROM LieferantGeschaeftsdokument gd WHERE gd.id IN :ids ORDER BY gd.id")
        List<LieferantGeschaeftsdokument> sperreZumBereinigen(@Param("ids") Collection<Long> ids);

        /** Höchstens so lange (ms) wartet {@link #sperreZumBereinigen} auf gesperrte Belege. */
        String SPERRE_WARTEN_MS = "5000";

        /**
         * Belege, deren Aufteilung nach erneutem Auslesen noch jemand nachsehen muss, neueste zuerst; für die Glocke
         * gleich mit Dokument, Lieferant und Anhang.
         */
        @Query(value = "SELECT gd FROM LieferantGeschaeftsdokument gd JOIN FETCH gd.dokument d "
                        + "JOIN FETCH d.lieferant LEFT JOIN FETCH d.attachment "
                        + "WHERE gd.aufteilungPruefenSeit IS NOT NULL AND d.ausgeblendet = false AND d.typ IN :typen "
                        + "ORDER BY gd.aufteilungPruefenSeit DESC, gd.id DESC",
                        countQuery = "SELECT COUNT(gd) FROM LieferantGeschaeftsdokument gd JOIN gd.dokument d "
                        + "WHERE gd.aufteilungPruefenSeit IS NOT NULL AND d.ausgeblendet = false AND d.typ IN :typen")
        Page<LieferantGeschaeftsdokument> findeNeuAufzuteilende(@Param("typen") Collection<LieferantDokumentTyp> typen,
                        Pageable seite);

        /** Nicht ausgeblendete Rechnungen dieses Projekts, deren Aufteilung noch jemand nachsehen muss. */
        @Query("SELECT COUNT(DISTINCT gd.id) FROM LieferantDokumentProjektAnteil pa JOIN pa.dokument d "
                        + "JOIN d.geschaeftsdaten gd WHERE pa.projekt.id = :projektId AND d.ausgeblendet = false "
                        + "AND d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG "
                        + "AND gd.aufteilungPruefenSeit IS NOT NULL")
        long zaehleNeuAufzuteilende(@Param("projektId") Long projektId);

        /** Sätze, die als Prozent (7) statt als Anteil (0,07) gespeichert sind (Issue #577). */
        @Query("SELECT DISTINCT gd.mwstSatz FROM LieferantGeschaeftsdokument gd WHERE gd.mwstSatz >= 1")
        List<java.math.BigDecimal> findMwstSaetzeInProzent();

        /** Ersetzt einen Satz durch einen anderen, ohne sonst etwas an den Rechnungen anzufassen. */
        @Modifying
        @Query("UPDATE LieferantGeschaeftsdokument gd SET gd.mwstSatz = :neu WHERE gd.mwstSatz = :alt")
        int ersetzeMwstSatz(@Param("alt") java.math.BigDecimal alt, @Param("neu") java.math.BigDecimal neu);

    /** Setzt nur den Verweis auf die Bankverbindung und nur, wenn noch keiner da ist. */
    @Modifying
    @Query("UPDATE LieferantGeschaeftsdokument g SET g.bankverbindung = :bankverbindung "
            + "WHERE g.id = :id AND g.bankverbindung IS NULL")
    int setzeBankverbindungWennLeer(@Param("id") Long id,
            @Param("bankverbindung") LieferantBankverbindung bankverbindung);

        /**
         * Ersetzt nur die Dokumentnummer und nur, wenn noch die alte dasteht. Kein Speichern der
         * ganzen Zeile, damit eine gleichzeitige Freigabe oder Zahlung nicht überschrieben wird.
         * Von Hand geprüfte Angaben bleiben.
         */
        @Modifying
        @Query("UPDATE LieferantGeschaeftsdokument gd SET gd.dokumentNummer = :neu " +
                        "WHERE gd.id = :id AND gd.dokumentNummer = :alt AND gd.vonHandGeprueftAm IS NULL")
        int ersetzeDokumentNummer(@Param("id") Long id, @Param("alt") String alt, @Param("neu") String neu);
}
