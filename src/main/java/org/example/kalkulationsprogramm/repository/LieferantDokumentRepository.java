package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface LieferantDokumentRepository extends JpaRepository<LieferantDokument, Long>,
                VergangeneKettenRepositoryErweiterung {

        // JOIN FETCH lädt Geschäftsdaten + Uploader + Lieferant in EINEM Query mit,
        // sonst gibt es N+1 wenn das DTO später darauf zugreift.
        @Query("SELECT d FROM LieferantDokument d "
                        + "LEFT JOIN FETCH d.geschaeftsdaten "
                        + "LEFT JOIN FETCH d.uploadedBy "
                        + "LEFT JOIN FETCH d.lieferant "
                        + "WHERE d.lieferant.id = :lieferantId "
                        + "ORDER BY d.uploadDatum DESC")
        List<LieferantDokument> findByLieferantIdOrderByUploadDatumDesc(@Param("lieferantId") Long lieferantId);

        @Query("SELECT COUNT(d) FROM LieferantDokument d WHERE d.lieferant.id = :lieferantId")
        long zaehleByLieferantId(@Param("lieferantId") Long lieferantId);

        /**
         * IDs der E-Mail-Anhänge, die als Lieferanten-Dokument eines der übergebenen Typen
         * abgelegt sind (z. B. eine Rechnung, die per Mail kam). Der Bezug besteht je nach
         * Importweg in einer von zwei Richtungen: {@code LieferantDokument.attachment}
         * (manuell/verarbeitet) oder {@code EmailAttachment.lieferantDokument} (Mail-Import,
         * dort bleibt {@code attachment_id} leer) – beide zählen.
         */
        @Query("SELECT a.id FROM EmailAttachment a WHERE a.id IN :anhangIds AND ("
                        + "EXISTS (SELECT 1 FROM LieferantDokument d WHERE d.attachment = a AND d.typ IN :typen) "
                        + "OR EXISTS (SELECT 1 FROM LieferantDokument d2 WHERE a.lieferantDokument = d2 "
                        + "AND d2.typ IN :typen))")
        List<Long> findAnhangIdsMitDokumentTyp(@Param("anhangIds") Collection<Long> anhangIds,
                        @Param("typen") Collection<LieferantDokumentTyp> typen);

        @Query("SELECT COUNT(d) FROM LieferantDokument d WHERE d.lieferant.id = :lieferantId AND d.typ IN :typen")
        long zaehleByLieferantIdAndTypIn(@Param("lieferantId") Long lieferantId,
                        @Param("typen") List<LieferantDokumentTyp> typen);

        @Query("SELECT d FROM LieferantDokument d "
                        + "LEFT JOIN FETCH d.geschaeftsdaten "
                        + "LEFT JOIN FETCH d.uploadedBy "
                        + "LEFT JOIN FETCH d.lieferant "
                        + "WHERE d.lieferant.id = :lieferantId AND d.typ = :typ "
                        + "ORDER BY d.uploadDatum DESC")
        List<LieferantDokument> findByLieferantIdAndTypOrderByUploadDatumDesc(@Param("lieferantId") Long lieferantId,
                        @Param("typ") LieferantDokumentTyp typ);

        @Query("SELECT d FROM LieferantDokument d "
                        + "LEFT JOIN FETCH d.geschaeftsdaten "
                        + "LEFT JOIN FETCH d.uploadedBy "
                        + "LEFT JOIN FETCH d.lieferant "
                        + "WHERE d.lieferant.id = :lieferantId AND d.typ IN :typen "
                        + "ORDER BY d.uploadDatum DESC")
        List<LieferantDokument> findByLieferantIdAndTypIn(@Param("lieferantId") Long lieferantId,
                        @Param("typen") List<LieferantDokumentTyp> typen);

        /**
         * Findet alle Dokumente die einem Projekt zugeordnet sind (über
         * projektAnteile).
         */
        @Query("SELECT DISTINCT d FROM LieferantDokument d JOIN d.projektAnteile pa WHERE pa.projekt.id = :projektId ORDER BY d.uploadDatum DESC")
        List<LieferantDokument> findByProjektId(@Param("projektId") Long projektId);

        /**
         * Findet alle Dokumente eines bestimmten Typs die einem Projekt zugeordnet
         * sind.
         */
        @Query("SELECT DISTINCT d FROM LieferantDokument d JOIN d.projektAnteile pa WHERE pa.projekt.id = :projektId AND d.typ = :typ ORDER BY d.uploadDatum DESC")
        List<LieferantDokument> findByProjektIdAndTyp(@Param("projektId") Long projektId,
                        @Param("typ") LieferantDokumentTyp typ);

        /**
         * Prüft ob ein Dokument mit diesem Dateinamen bereits für diesen Lieferanten
         * existiert.
         * Wird für Vendor Invoice Import verwendet um Duplikate zu vermeiden.
         */
        boolean existsByLieferantIdAndOriginalDateinameContaining(Long lieferantId, String filenameFragment);

        // FETCH auf geschaeftsdaten + attachment, weil das DTO-Mapping danach
        // beide Felder anfasst (sonst N+1 ueber Treffer-Liste).
        @Query("SELECT DISTINCT d FROM LieferantDokument d " +
                        "LEFT JOIN FETCH d.geschaeftsdaten g " +
                        "LEFT JOIN FETCH d.attachment a " +
                        "WHERE d.lieferant.id = :lieferantId " +
                        "AND d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN " +
                        "AND (LOWER(g.dokumentNummer) LIKE LOWER(CONCAT('%', :query, '%')) " +
                        "OR LOWER(d.originalDateiname) LIKE LOWER(CONCAT('%', :query, '%')) " +
                        "OR LOWER(a.originalFilename) LIKE LOWER(CONCAT('%', :query, '%'))) " +
                        "ORDER BY d.uploadDatum DESC")
        List<LieferantDokument> searchLieferscheine(@Param("lieferantId") Long lieferantId,
                        @Param("query") String query);

        /**
         * Findet alle Lieferscheine die nach einem bestimmten Zeitpunkt hochgeladen
         * wurden (für Benachrichtigungen auf dem PC-Desktop).
         */
        @Query("SELECT d FROM LieferantDokument d WHERE d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN AND d.uploadDatum >= :since ORDER BY d.uploadDatum DESC")
        List<LieferantDokument> findRecentLieferscheine(@Param("since") java.time.LocalDateTime since);

        /**
         * Findet das LieferantDokument, das zu einem mobilen Beleg-Scan
         * automatisch angelegt wurde (Beleg-Verknuepfung). Wird vom BelegMapper
         * benutzt, um beim Anzeigen eines Belegs die zugehoerige Eingangsrechnungs-
         * ID zurueckzuliefern und um doppelte Erzeugung beim Re-Run der KI zu
         * verhindern.
         */
        @Query("SELECT d FROM LieferantDokument d " +
                        "LEFT JOIN FETCH d.geschaeftsdaten " +
                        "WHERE d.beleg.id = :belegId")
        java.util.Optional<LieferantDokument> findByBelegId(@Param("belegId") Long belegId);

        @Query("SELECT d FROM LieferantDokument d LEFT JOIN FETCH d.geschaeftsdaten WHERE d.beleg.id IN :belegIds")
        List<LieferantDokument> findByBelegIds(@Param("belegIds") List<Long> belegIds);

        /** Viele Dokumente auf einmal samt Geschäftsdaten, sonst lädt Hibernate diese je Dokument nach. */
        @Query("SELECT d FROM LieferantDokument d LEFT JOIN FETCH d.geschaeftsdaten WHERE d.id IN :ids")
        List<LieferantDokument> findMitGeschaeftsdatenByIdIn(@Param("ids") Collection<Long> ids);

        /**
         * Viele Dokumente mit allem, was eine Zeile der Bestellübersicht zeigt (Lieferant, Geschäftsdaten, Mail-Anhang).
         * Die Rollen des Lieferanten lädt Hibernate immer mit – hier gleich dazu, sonst eine Abfrage je Lieferant.
         */
        @Query("SELECT d FROM LieferantDokument d LEFT JOIN FETCH d.geschaeftsdaten LEFT JOIN FETCH d.lieferant l "
                        + "LEFT JOIN FETCH l.rollen LEFT JOIN FETCH d.attachment WHERE d.id IN :ids")
        List<LieferantDokument> findFuerBestelluebersicht(@Param("ids") Collection<Long> ids);

        /**
         * IDs der Dokumente, deren Anzeige-Datei noch eine XML ist – aufsteigend ab {@code nachId},
         * blockweise. Basis für den Nachlauf, der sie auf die PDF aus derselben Mail oder auf die
         * Lesefassung umstellt ({@code service/erechnung/ERechnungNachlauf}). Dokumente mit
         * gesetztem {@code attachment} zeigen ihre Datei über den Mail-Anhang und bleiben draußen.
         */
        @Query("SELECT d.id FROM LieferantDokument d " +
                        "WHERE d.id > :nachId " +
                        "AND d.attachment IS NULL " +
                        "AND d.lesefassung = false " +
                        "AND LOWER(d.gespeicherterDateiname) LIKE '%.xml' " +
                        "ORDER BY d.id")
        List<Long> findIdsMitXmlAnzeigedatei(@Param("nachId") Long nachId,
                        org.springframework.data.domain.Pageable block);

        /**
         * IDs der Dokumente mit vermerkter Original-XML, bei denen statt der Rechnungsnummer die
         * Profilkennung der E-Rechnung steht ({@code urn:…}) – aufsteigend ab {@code nachId},
         * blockweise. Für den Nachlauf, der die Nummer aus der XML nachträgt
         * ({@code service/erechnung/ERechnungNachlauf}).
         */
        @Query("SELECT d.id FROM LieferantDokument d JOIN d.geschaeftsdaten gd " +
                        "WHERE d.id > :nachId " +
                        "AND d.originalXmlDateiname IS NOT NULL " +
                        "AND LOWER(gd.dokumentNummer) LIKE 'urn:%' " +
                        "ORDER BY d.id")
        List<Long> findIdsMitProfilkennungAlsNummer(@Param("nachId") Long nachId,
                        org.springframework.data.domain.Pageable block);

        /** {@code true}, wenn beim Lieferanten noch ein anderes Dokument diese gespeicherte Datei anzeigt. */
        boolean existsByLieferantIdAndGespeicherterDateinameAndIdNot(Long lieferantId,
                        String gespeicherterDateiname, Long ohneId);

        /** Das (älteste) Dokument eines Lieferanten, zu dem diese XML als Original-E-Rechnung gehört. */
        Optional<LieferantDokument> findFirstByLieferantIdAndOriginalXmlDateinameOrderByIdAsc(
                        Long lieferantId, String originalXmlDateiname);

        /**
         * Dokumente eines Typs, denen noch Daten fehlen: keine Geschäftsdaten, keine
         * Dokumentnummer oder keine einzige Position. Basis für das Nachlesen von
         * Werkstoffzeugnissen, die von Hand von „Sonstiges“ umgestellt wurden.
         */
        @Query("SELECT d.id FROM LieferantDokument d " +
                        "LEFT JOIN d.geschaeftsdaten gd " +
                        "WHERE d.typ = :typ " +
                        "AND (gd IS NULL OR gd.dokumentNummer IS NULL OR TRIM(gd.dokumentNummer) = '' " +
                        "OR NOT EXISTS (SELECT p.id FROM LieferantDokumentPosition p WHERE p.geschaeftsdokument = gd)) " +
                        "ORDER BY d.id")
        List<Long> findIdsOhneVollstaendigeDaten(@Param("typ") LieferantDokumentTyp typ);

        /**
         * Dokumente, deren gespeicherte Datei beim selben Lieferanten noch ein zweites Mal
         * als Dokument existiert (Duplikate aus dem erneuten Verarbeiten von Mail-Anhängen).
         * Zeilen: {@code [id, lieferantId, gespeicherterDateiname]}, nach Gruppe und ID sortiert.
         */
        @Query("SELECT d.id, d.lieferant.id, d.gespeicherterDateiname FROM LieferantDokument d " +
                        "WHERE d.gespeicherterDateiname IS NOT NULL " +
                        "AND EXISTS (SELECT o.id FROM LieferantDokument o WHERE o.lieferant = d.lieferant " +
                        "AND o.gespeicherterDateiname = d.gespeicherterDateiname AND o.id <> d.id) " +
                        "ORDER BY d.lieferant.id, d.gespeicherterDateiname, d.id")
        List<Object[]> findDateiDuplikate();

        /** Das (älteste) Dokument eines Lieferanten zu dieser gespeicherten Datei. */
        Optional<LieferantDokument> findFirstByLieferantIdAndGespeicherterDateinameOrderByIdAsc(
                        Long lieferantId, String gespeicherterDateiname);

        /** Anzahl der Dokumente (0 oder 1) mit dieser ID, die mit mindestens einem anderen Dokument verknüpft sind. */
        @Query("SELECT COUNT(d) FROM LieferantDokument d WHERE d.id = :id " +
                        "AND (d.verknuepfteDokumente IS NOT EMPTY OR d.verknuepftVon IS NOT EMPTY)")
        long zaehleMitVerknuepfung(@Param("id") Long id);

        /**
         * Auftragsbestätigungen eines Lieferanten, die ein neuerer Beleg ersetzen könnte, neueste zuerst. Schon
         * überholte fehlen ({@link UeberholteBelege}).
         *
         * @param ohne  der neuere Beleg selbst und alle, die ihn ihrerseits schon ersetzen (sonst entstünde ein
         *              Kreis); nie leer
         * @param suche Muster für die Nummer, {@code null} = alle
         */
        @NativeQuery(value = "SELECT d.id " + FASSUNG_KANDIDATEN
                        + "ORDER BY gd.dokument_datum DESC NULLS LAST, d.id DESC",
                        countQuery = "SELECT COUNT(*) " + FASSUNG_KANDIDATEN)
        Page<Long> findeFassungKandidaten(@Param("lieferantId") Long lieferantId, @Param("ohne") Collection<Long> ohne,
                        @Param("suche") String suche, Pageable seite);

        /** Filter von {@link #findeFassungKandidaten}. */
        String FASSUNG_KANDIDATEN = "FROM lieferant_dokument d "
                        + "LEFT JOIN lieferant_geschaeftsdokument gd ON gd.id = d.id "
                        + "WHERE d.lieferant_id = :lieferantId AND d.id NOT IN (:ohne) "
                        + "AND d.typ = 'AUFTRAGSBESTAETIGUNG' "
                        + "AND (CAST(:suche AS varchar) IS NULL "
                        + "OR LOWER(gd.dokument_nummer) LIKE CAST(:suche AS varchar) ESCAPE '\\') "
                        + "AND " + UeberholteBelege.GILT_NOCH_SQL;
}
