package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.ScanAblehnung;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BelegRepository extends JpaRepository<Beleg, Long> {

    /**
     * Eine Seite der Belege, die noch zu prüfen sind ({@code service/beleg/BelegListe}), neueste Uploads zuerst, bei
     * gleicher Zeit nach ID (stabil über Seiten): {@code bar} für die Kasse, sonst mit {@code kassenbon} die Bons
     * oder die Rechnungen und Papiere vom Lieferanten.
     * {@code muster} ist {@code null} (keine Suche) oder ein {@code LikeMuster.enthaelt}-Muster in
     * Kleinbuchstaben; gesucht wird in Belegnummer, Beschreibung, Lieferantenname, KI-Lieferant und
     * Dateiname. Alle FETCH-Joins sind To-one, deshalb schneidet die Datenbank die Seite; die
     * Zählabfrage kommt ohne FETCH aus. Sortierung steht hier, das {@link Pageable} bleibt unsortiert.
     */
    @Query(value = "SELECT b FROM Beleg b "
            + "LEFT JOIN FETCH b.lieferant l "
            + "LEFT JOIN FETCH b.sachkonto "
            + "LEFT JOIN FETCH b.uploadedBy "
            + "LEFT JOIN FETCH b.validiertVon "
            + UNGEPRUEFT_FILTER
            + "ORDER BY b.uploadDatum DESC, b.id DESC",
            countQuery = "SELECT count(b) FROM Beleg b LEFT JOIN b.lieferant l " + UNGEPRUEFT_FILTER)
    Page<Beleg> findeUngeprueft(@Param("bar") boolean bar, @Param("kassenbon") boolean kassenbon,
                                @Param("muster") String muster, Pageable seite);

    /**
     * Eine Seite geprüfter Belege, die weder in der Kasse noch bei den Rechnungen stehen. Neueste zuerst nach
     * Belegdatum. {@code muster} wie bei {@link #findeUngeprueft}.
     */
    @Query(value = "SELECT b FROM Beleg b "
            + "LEFT JOIN FETCH b.lieferant l "
            + "LEFT JOIN FETCH b.sachkonto "
            + "LEFT JOIN FETCH b.uploadedBy "
            + "LEFT JOIN FETCH b.validiertVon "
            + KASSENBON_FILTER
            + "ORDER BY b.belegDatum DESC NULLS LAST, b.id DESC",
            countQuery = "SELECT count(b) FROM Beleg b LEFT JOIN b.lieferant l " + KASSENBON_FILTER)
    Page<Beleg> findeKassenbons(@Param("muster") String muster, Pageable seite);

    /**
     * Eine Seite der Belege, die dem Monatsabschluss fehlen, weil sie kein Datum haben, geprüft oder nicht; dieselben,
     * die {@link #countOhneBelegdatum} zählt. Neueste Uploads zuerst. {@code muster} wie bei {@link #findeUngeprueft}.
     */
    @Query(value = "SELECT b FROM Beleg b "
            + "LEFT JOIN FETCH b.lieferant l "
            + "LEFT JOIN FETCH b.sachkonto "
            + "LEFT JOIN FETCH b.uploadedBy "
            + "LEFT JOIN FETCH b.validiertVon "
            + "WHERE " + OHNE_DATUM + SUCHE
            + "ORDER BY b.uploadDatum DESC, b.id DESC",
            countQuery = "SELECT count(b) FROM Beleg b LEFT JOIN b.lieferant l WHERE " + OHNE_DATUM + SUCHE)
    Page<Beleg> findeOhneDatum(@Param("muster") String muster, Pageable seite);

    /** Was noch zu prüfen ist, je Ansicht gezählt; dieselben Bedingungen wie {@link #findeUngeprueft}. */
    @Query("SELECT new org.example.kalkulationsprogramm.dto.BelegDto$AnzahlEingang("
            + "COALESCE(SUM(CASE WHEN " + BAR + " THEN 1 ELSE 0 END), 0), "
            + "COALESCE(SUM(CASE WHEN " + BAR + " THEN b.betragBrutto ELSE 0 END), 0), "
            + "COALESCE(SUM(CASE WHEN NOT " + BAR + " AND NOT " + KASSENBON + " THEN 1 ELSE 0 END), 0), "
            + "COALESCE(SUM(CASE WHEN NOT " + BAR + " AND " + KASSENBON + " THEN 1 ELSE 0 END), 0)) "
            + "FROM Beleg b LEFT JOIN b.lieferant l WHERE " + IM_EINGANG)
    BelegDto.AnzahlEingang zaehleUngeprueft();

    /**
     * Eine Seite von „Kosten zuordnen“: Belege, die Kosten tragen, noch nirgends zugeordnet sind und nicht als
     * Lieferanten-Dokument in der Bestellkette stehen. Neueste zuerst. {@code muster} wie bei {@link #findeUngeprueft}.
     */
    @Query(value = "SELECT b FROM Beleg b LEFT JOIN FETCH b.lieferant l LEFT JOIN FETCH l.standardKostenstelle "
            + "LEFT JOIN b.sachkonto sk " + BELEGKOSTEN_FILTER
            + "ORDER BY b.belegDatum DESC NULLS LAST, b.uploadDatum DESC, b.id DESC",
            countQuery = "SELECT count(b) FROM Beleg b LEFT JOIN b.lieferant l LEFT JOIN b.sachkonto sk "
                    + BELEGKOSTEN_FILTER)
    Page<Beleg> findeOhneKostenzuordnung(@Param("muster") String muster, Pageable seite);

    /**
     * Dieselbe Regel wie {@link Beleg#istKostenrelevant()}, ohne Verworfenes und Stornos. {@code sk.nummer IS NULL}
     * trifft Belege ohne Konto und selbst angelegte Konten ohne Nummer.
     */
    String KOSTENRELEVANT = "b.status <> org.example.kalkulationsprogramm.domain.BelegStatus.VERWORFEN "
            + "AND b.storniertDurchBelegId IS NULL AND b.stornoFuerBelegId IS NULL "
            + "AND (b.istUmbuchung = false OR b.istUmbuchung IS NULL) "
            + "AND b.belegKategorie NOT IN (org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_EINNAHME, "
            + "  org.example.kalkulationsprogramm.domain.BelegKategorie.PRIVATEINLAGE, "
            + "  org.example.kalkulationsprogramm.domain.BelegKategorie.PRIVATENTNAHME) "
            + "AND (b.belegKategorie <> org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_AUSGABE "
            + "  OR sk.nummer IS NULL OR sk.nummer <> '4120') ";

    /** Bewegt Bargeld, wie {@code BelegPlatz.istBar}; {@code BelegPlatzAbfrageTest} prüft beide mit denselben Fällen. */
    String BAR = "(b.belegKategorie IN (org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_EINNAHME, "
            + "org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_AUSGABE, "
            + "org.example.kalkulationsprogramm.domain.BelegKategorie.PRIVATEINLAGE, "
            + "org.example.kalkulationsprogramm.domain.BelegKategorie.PRIVATENTNAHME))";

    /** Kassenbon, wie {@code BelegPlatz.istKassenbon}. Ergibt nie {@code NULL}, darf also verneint werden. */
    String KASSENBON = "((b.dokumentTyp IS NOT NULL "
            + "AND b.dokumentTyp = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.BELEG) "
            + "OR ((b.dokumentTyp IS NULL "
            + "  OR b.dokumentTyp = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.SONSTIG) "
            + "  AND b.lieferant IS NULL))";

    /** Rechnung oder Gutschrift vor dem Prüfen, wie {@code BelegPlatz.istUngepruefteRechnung}. Ergibt nie {@code NULL}. */
    String UNGEPRUEFTE_RECHNUNG = "(b.status = org.example.kalkulationsprogramm.domain.BelegStatus.NEU "
            + "AND NOT " + KASSENBON + " AND (b.dokumentTyp IS NULL OR b.dokumentTyp IN ("
            + "org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG, "
            + "org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.GUTSCHRIFT, "
            + "org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.SONSTIG)))";

    /** Ohne Kostenstelle und Projekt (auch ohne Anteile) und ohne Lieferanten-Dokument, egal welcher Art. */
    String OHNE_ZUORDNUNG = "AND b.kostenstelle IS NULL "
            + "AND NOT EXISTS (SELECT a.id FROM BelegKostenstellenAnteil a WHERE a.beleg = b) "
            + "AND NOT EXISTS (SELECT d.id FROM LieferantDokument d WHERE d.beleg = b) ";

    /** Bruttobetrag, der auf die Firma gebucht wird, wie {@code Beleg.getBuchungsbetragBrutto()}. */
    String BUCHUNGSBETRAG_BRUTTO = "(CASE WHEN "
            + "b.aufteilungsModus = org.example.kalkulationsprogramm.domain.BelegAufteilungsModus.TEILWEISE "
            + "AND b.betragFirmaBrutto IS NOT NULL THEN b.betragFirmaBrutto ELSE b.betragBrutto END)";

    /** Ohne erkannte Art gilt ein Papier als Rechnung. */
    String IST_RECHNUNG = " IN (org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG, "
            + "org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.SONSTIG, "
            + "org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.BELEG)";

    /** Verglichen werden Beleg {@code b} mit Lieferant {@code l} und Dokument {@code gd} mit Daten {@code g}. */
    String GLEICHES_PAPIER = "gd.lieferant = l AND trim(b.belegNummer) <> '' "
            + "    AND lower(g.dokumentNummer) = lower(substring(trim(b.belegNummer), 1, 50)) "
            + "    AND (gd.typ = b.dokumentTyp OR (gd.typ IS NULL OR gd.typ" + IST_RECHNUNG + ") "
            + "      AND (b.dokumentTyp IS NULL OR b.dokumentTyp" + IST_RECHNUNG + ")) "
            + "    AND (abs(g.betragBrutto) = abs(" + BUCHUNGSBETRAG_BRUTTO + ") "
            + "      OR abs(g.betragBrutto) = abs(b.betragBrutto) "
            + "      OR (g.betragBrutto IS NULL OR " + BUCHUNGSBETRAG_BRUTTO + " IS NULL) "
            + "        AND g.dokumentDatum = b.belegDatum) ";

    /**
     * Dasselbe Papier gibt es beim Lieferanten schon: gleiche Nummer (dort höchstens 50 Zeichen), gleiche Art, gleicher
     * Bruttobetrag ohne Vorzeichen (beim Mischbon Firmenanteil oder voller Betrag); fehlt ein Betrag, zählt das
     * gleiche Datum. Dieselbe Regel steht in Java in {@code service/beleg/DokumentMerkmale},
     * {@code BelegKettenDoppelTest} prüft beide mit denselben Fällen.
     */
    String DOPPEL = "EXISTS (SELECT g.id FROM LieferantGeschaeftsdokument g JOIN g.dokument gd WHERE "
            + GLEICHES_PAPIER + ") ";

    /**
     * Ungeprüfter Beleg, dessen Kosten schon am vorhandenen {@link #DOPPEL} stehen: Der Bon war vor der E-Mail
     * zugeordnet, die Rechnung danach. Bis jemand den Beleg prüft, zählen sie nur dort.
     */
    String ZAEHLT_SCHON_AM_DOPPEL = "(b.status = org.example.kalkulationsprogramm.domain.BelegStatus.NEU "
            + "AND EXISTS (SELECT g.id FROM LieferantGeschaeftsdokument g JOIN g.dokument gd WHERE " + GLEICHES_PAPIER
            + "    AND gd.typ <> org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN "
            + "    AND EXISTS (SELECT pa.id FROM LieferantDokumentProjektAnteil pa WHERE pa.dokument = gd))) ";

    /**
     * Lieferschein mit Nummer, der beim Lieferanten schon steht (eigenes Dokument oder {@link #DOPPEL}): Daran gibt es
     * nichts zu prüfen oder zu buchen. Bar bezahlte gehören ins Kassenbuch und bleiben deshalb zu prüfen.
     * Erwartet {@code l} = Lieferant des Belegs; ergibt nie {@code NULL}, darf also verneint werden.
     */
    String ABGELEGTER_LIEFERSCHEIN = "(b.dokumentTyp IS NOT NULL "
            + "AND b.dokumentTyp = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN "
            + "AND trim(coalesce(b.belegNummer, '')) <> '' "
            + "AND b.belegKategorie NOT IN (org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_AUSGABE, "
            + "  org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_EINNAHME) "
            + "AND (EXISTS (SELECT ab.id FROM LieferantDokument ab WHERE ab.beleg = b) OR " + DOPPEL + ")) ";

    /** Noch zu prüfen: ungeprüft und nicht schon als Lieferschein beim Lieferanten abgelegt. */
    String IM_EINGANG = "(b.status = org.example.kalkulationsprogramm.domain.BelegStatus.NEU "
            + "AND NOT " + ABGELEGTER_LIEFERSCHEIN + ")";

    /**
     * Ohne Belegdatum gehört ein Beleg in keinen Monat, jeder Abschluss würde ihn übergehen. Darum zählt alles noch
     * Ungeprüfte und alles Geprüfte, das Geld bewegt. Geprüfte Lieferscheine, Angebote, Auftragsbestätigungen und
     * Zeugnisse werden nie gebucht und brauchen kein Datum, außer sie sind schon bezahlt: bar oder mit einer Zahlungsart,
     * die sofort zahlt ({@code ZahlungsartMapper.giltAlsBezahlt}, {@code BelegListeTest} prüft beide gegeneinander). Mit
     * Datum stünden sie im Paket für den Steuerberater, ohne fehlten sie dort.
     */
    String OHNE_DATUM = "(b.belegDatum IS NULL AND (" + IM_EINGANG
            + " OR b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT AND (" + BAR
            + "   OR b.zahlungsart IN ('EC-Karte', 'Kreditkarte', 'PayPal', 'Online-Zahlung', 'Privat bezahlt') "
            + "   OR b.dokumentTyp IS NULL OR b.dokumentTyp NOT IN ("
            + "     org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN, "
            + "     org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.ANGEBOT, "
            + "     org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "
            + "     org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.WERKSTOFFZEUGNIS)))) ";

    /** Suche der Beleglisten; erwartet {@code l} = Lieferant des Belegs. */
    String SUCHE = "AND (:muster IS NULL "
            + "     OR lower(b.belegNummer) LIKE :muster ESCAPE '\\' "
            + "     OR lower(b.beschreibung) LIKE :muster ESCAPE '\\' "
            + "     OR lower(l.lieferantenname) LIKE :muster ESCAPE '\\' "
            + "     OR lower(b.kiVorgeschlagenerLieferant) LIKE :muster ESCAPE '\\' "
            + "     OR lower(b.originalDateiname) LIKE :muster ESCAPE '\\') ";

    /** Bedingungen von {@link #findeUngeprueft}, gemeinsam für Liste und Zählabfrage. */
    String UNGEPRUEFT_FILTER = "WHERE " + IM_EINGANG + " "
            + "AND ((:bar = true AND " + BAR + ") "
            + "  OR (:bar = false AND NOT " + BAR + " "
            + "    AND ((:kassenbon = true AND " + KASSENBON + ") OR (:kassenbon = false AND NOT " + KASSENBON + ")))) "
            + SUCHE;

    /**
     * Bedingungen von {@link #findeKassenbons}: jeder geprüfte Beleg, der weder bar ist noch als Lieferanten-Dokument
     * oder Doppel in den Rechnungen steht. So bleibt jeder auffindbar, auch alte ohne Lieferant.
     */
    String KASSENBON_FILTER = "WHERE b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT "
            + "AND NOT " + BAR + " "
            + "AND ((b.dokumentTyp IS NOT NULL "
            + "    AND b.dokumentTyp = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.BELEG) "
            + "  OR (NOT EXISTS (SELECT kd.id FROM LieferantDokument kd WHERE kd.beleg = b) AND NOT " + DOPPEL + ")) "
            + SUCHE;

    /**
     * Bedingungen von {@link #findeOhneKostenzuordnung}. Doppel fehlen: Ihre Kosten stehen am vorhandenen Dokument.
     * Ungeprüfte Rechnungen ebenso: Ihre Kosten bekommt erst das Dokument, das beim Prüfen entsteht.
     */
    String BELEGKOSTEN_FILTER = "WHERE " + KOSTENRELEVANT + OHNE_ZUORDNUNG
            + "AND NOT " + UNGEPRUEFTE_RECHNUNG + " AND NOT " + DOPPEL
            + "AND (:muster IS NULL "
            + "     OR lower(b.belegNummer) LIKE :muster ESCAPE '\\' "
            + "     OR lower(b.beschreibung) LIKE :muster ESCAPE '\\' "
            + "     OR lower(b.originalDateiname) LIKE :muster ESCAPE '\\') ";

    /**
     * Alte Belege mit Lieferant, die noch weder zugeordnet noch in der Bestellkette sind, blockweise nach ID. Belege,
     * die gerade ausgelesen werden, fehlen: Die ordnet das Auslesen selbst ein. Kassenbons und ungeprüfte Rechnungen
     * kommen nicht in die Kette und fehlen deshalb auch.
     */
    @Query("SELECT b.id FROM Beleg b LEFT JOIN b.sachkonto sk WHERE " + KOSTENRELEVANT + OHNE_ZUORDNUNG
            + "AND b.lieferant IS NOT NULL AND NOT " + KASSENBON + " AND NOT " + UNGEPRUEFTE_RECHNUNG
            + " AND b.kiAnalyseStatus NOT IN (org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus.PENDING, "
            + "  org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus.LAEUFT) "
            + "AND b.id > :nachId AND b.id <= :bisId ORDER BY b.id")
    List<Long> findIdsMitLieferantOhneDokument(@Param("nachId") long nachId, @Param("bisId") long bisId,
                                               Pageable block);

    /**
     * Beleg zum Ändern, mit Schreibsperre bis zum Ende der Transaktion. Jeder Weg, der daraus ein Lieferanten-Dokument
     * anlegt oder es wieder herausnimmt (Prüf-Fenster, Handy, KI, Nachlauf, Storno), lädt zuerst hierüber und erst
     * danach alles andere. So entstehen weder zwei Dokumente zu einem Beleg noch eine gegenseitige Blockade.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Beleg b WHERE b.id = :id")
    Optional<Beleg> findByIdZumAendern(@Param("id") Long id);

    /**
     * Letzter Ausweg, wenn sich das Ergebnis der KI nicht speichern ließ: setzt nur den Status, am Versionszähler
     * vorbei, damit kein Mensch deshalb einen Konflikt bekommt. Fertig gelesene Belege bleiben, wie sie sind.
     */
    @Modifying
    @Query("UPDATE Beleg b SET b.kiAnalyseStatus = org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus.FAILED, "
            + "b.kiFehlerText = :grund WHERE b.id = :id "
            + "AND b.kiAnalyseStatus IN (org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus.PENDING, "
            + "  org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus.LAEUFT)")
    int beendeOffenesLesen(@Param("id") Long id, @Param("grund") String grund);

    /**
     * Geprüfte Kassenbons des Lieferanten mit dieser Nummer. Sie haben kein Lieferanten-Dokument, sind aber schon
     * gebucht; ob es dasselbe Papier ist, entscheidet {@code service/beleg/DoppelSuche}.
     *
     * @param nummer kleingeschrieben, ohne Leerzeichen am Rand, höchstens 50 Zeichen
     */
    @Query("SELECT b FROM Beleg b LEFT JOIN FETCH b.sachkonto WHERE b.lieferant.id = :lieferantId "
            + "AND b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT "
            + "AND b.dokumentTyp = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.BELEG "
            + "AND lower(substring(trim(b.belegNummer), 1, 50)) = :nummer")
    List<Beleg> findeGepruefteKassenbons(@Param("lieferantId") Long lieferantId, @Param("nummer") String nummer);

    @Query("SELECT COALESCE(MAX(b.id), 0) FROM Beleg b")
    long findeHoechsteId();

    // ===================== Dokumente scannen am Handy (service/scan) =====================

    /** Eigene Scans, neueste zuerst; ohne vom Büro verworfene, Stornos und weggetippte nicht angenommene. */
    @Query("SELECT b FROM Beleg b LEFT JOIN FETCH b.lieferant "
            + "WHERE b.uploadedBy.id = :mitarbeiterId "
            + "  AND b.quelle = org.example.kalkulationsprogramm.domain.BelegQuelle.SCAN "
            + "  AND b.stornoFuerBelegId IS NULL "
            + "  AND (b.status <> org.example.kalkulationsprogramm.domain.BelegStatus.VERWORFEN "
            + "    OR b.scanAblehnung = org.example.kalkulationsprogramm.domain.ScanAblehnung.OFFEN) "
            + "ORDER BY b.uploadDatum DESC, b.id DESC")
    Slice<Beleg> findeEigeneScans(@Param("mitarbeiterId") Long mitarbeiterId, Pageable seite);

    /** Dieselbe Datei desselben Mitarbeiters, neueste zuerst. Vom Büro verworfene darf er neu scannen. */
    @Query("SELECT b FROM Beleg b WHERE b.uploadedBy.id = :mitarbeiterId AND b.dateiHash = :hash "
            + "  AND b.quelle = org.example.kalkulationsprogramm.domain.BelegQuelle.SCAN "
            + "  AND b.stornoFuerBelegId IS NULL "
            + "  AND (b.status <> org.example.kalkulationsprogramm.domain.BelegStatus.VERWORFEN "
            + "    OR b.scanAblehnung IS NOT NULL) "
            + "ORDER BY b.id DESC")
    List<Beleg> findeEigeneMitHash(@Param("mitarbeiterId") Long mitarbeiterId, @Param("hash") String hash, Limit limit);

    long countByUploadedBy_IdAndScanAblehnung(Long mitarbeiterId, ScanAblehnung scanAblehnung);

    @Query("SELECT b FROM Beleg b WHERE b.status = :status AND b.belegKategorie IN :kategorien ORDER BY b.belegDatum DESC NULLS LAST, b.uploadDatum DESC")
    List<Beleg> findValidierteByKategorien(@Param("status") BelegStatus status,
                                           @Param("kategorien") List<BelegKategorie> kategorien);

    /**
     * Summe brutto über alle validierten Belege einer Kategorie, optional gefiltert
     * nach Belegdatum. Wird für den Kassen-Saldo verwendet.
     */
    @Query("SELECT COALESCE(SUM(b.betragBrutto), 0) FROM Beleg b " +
           "WHERE b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT " +
           "  AND b.belegKategorie = :kategorie " +
           "  AND (CAST(:von AS LocalDate) IS NULL OR b.belegDatum >= :von) " +
           "  AND (CAST(:bis AS LocalDate) IS NULL OR b.belegDatum <= :bis)")
    BigDecimal summeBruttoByKategorie(@Param("kategorie") BelegKategorie kategorie,
                                      @Param("von") LocalDate von,
                                      @Param("bis") LocalDate bis);

    long countByKiAnalyseStatus(org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus status);

    /**
     * Liefert alle validierten Belege im angegebenen Datumsbereich, die einer
     * Fixkosten-Kostenstelle zugeordnet sind. Wird vom Verrechnungslohn-Rechner
     * verwendet, um Belege wie Telefonrechnungen, Strom oder Bueromaterial in
     * den Gemeinkosten-Topf einzurechnen. Kostenstelle wird per JOIN FETCH
     * mitgeladen, damit der Service ohne LazyInitializationException auf
     * istFixkosten/bezeichnung zugreifen kann.
     *
     * Belege, zu denen ein {@code LieferantDokument} existiert, sind
     * ausgenommen: die laufen bereits ueber {@code LieferantDokumentProjektAnteil}
     * in die Gemeinkosten und wuerden sonst doppelt zaehlen (gescannter Beleg
     * + Lieferantenrechnung derselben Ausgabe). Gleiche Bedingung wie in
     * {@code KostenstellenBuchungSql} (Buchungen einer Kostenstelle).
     */
    @Query("SELECT b FROM Beleg b JOIN FETCH b.kostenstelle ks LEFT JOIN b.sachkonto sk " +
           "WHERE b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT " +
           "  AND (b.istUmbuchung = false OR b.istUmbuchung IS NULL) " +
           "  AND b.belegKategorie NOT IN (org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_EINNAHME, " +
           "    org.example.kalkulationsprogramm.domain.BelegKategorie.PRIVATEINLAGE, org.example.kalkulationsprogramm.domain.BelegKategorie.PRIVATENTNAHME) " +
           "  AND (b.belegKategorie <> org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_AUSGABE OR sk.id IS NULL OR sk.nummer <> '4120') " +
           "  AND ks.istFixkosten = true " +
           "  AND b.belegDatum BETWEEN :von AND :bis " +
           "  AND b.betragBrutto IS NOT NULL " +
           "  AND NOT EXISTS (SELECT d.id FROM LieferantDokument d WHERE d.beleg = b "
           + "    AND d.typ <> org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN)")
    List<Beleg> findValidierteFixkostenBelegeImZeitraum(@Param("von") LocalDate von,
                                                       @Param("bis") LocalDate bis);

    /**
     * Die letzten kontierten Belege desselben Lieferanten für das KI-Werkzeug „aehnliche_belege“. Die Kostenstelle
     * steht am Lieferanten-Dokument des Belegs, bei älteren direkt am Beleg.
     */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.AehnlicherBeleg(b.id, b.belegDatum, "
           + "  b.beschreibung, b.betragBrutto, COALESCE(ks.id, dks.id), COALESCE(ks.bezeichnung, dks.bezeichnung), "
           + "  sk.id, sk.bezeichnung) "
           + "FROM Beleg b LEFT JOIN b.kostenstelle ks LEFT JOIN b.sachkonto sk "
           + "LEFT JOIN LieferantDokument d ON d.beleg = b "
           + "LEFT JOIN LieferantDokumentProjektAnteil a ON a.dokument = d AND a.kostenstelle IS NOT NULL "
           + "LEFT JOIN a.kostenstelle dks "
           + "WHERE b.lieferant.id = :lieferantId AND b.id <> :ausgenommenId "
           + "  AND (ks.id IS NOT NULL OR dks.id IS NOT NULL) "
           + "ORDER BY b.belegDatum DESC NULLS LAST, b.id DESC")
    List<AehnlicherBeleg> findAehnlicheBelegeByLieferant(@Param("lieferantId") Long lieferantId,
                                                         @Param("ausgenommenId") Long ausgenommenId,
                                                         Pageable pageable);

    @Query("SELECT b FROM Beleg b LEFT JOIN FETCH b.sachkonto "
           + "WHERE b.lieferant.id = :lieferantId "
           + "  AND b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT "
           + "  AND b.id <> :ausgenommenId "
           + "ORDER BY b.belegDatum DESC NULLS LAST, b.id DESC")
    List<Beleg> findLetzteGepruefteByLieferant(@Param("lieferantId") Long lieferantId,
                                             @Param("ausgenommenId") Long ausgenommenId,
                                             org.springframework.data.domain.Pageable pageable);

    /**
     * Liefert validierte Belege im Datumsbereich (chronologisch) fuer den
     * Steuerberater-Beleg-Export (Issue #58). Lieferant + Sachkonto werden per
     * LEFT JOIN FETCH mitgeladen, damit der Service die Anzeigedaten ohne
     * LazyInitializationException ablesen kann. Positionen werden bewusst NICHT
     * mit geJOINt — die laed der Service nur fuer TEILWEISE-Belege per
     * Folge-Query nach (vermeidet Kartesisches Produkt mit n*m Zeilen).
     */
    @Query("SELECT b FROM Beleg b " +
           "LEFT JOIN FETCH b.lieferant " +
           "LEFT JOIN FETCH b.sachkonto " +
           "WHERE b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT " +
           "  AND (CAST(:von AS LocalDate) IS NULL OR b.belegDatum >= :von) " +
           "  AND (CAST(:bis AS LocalDate) IS NULL OR b.belegDatum <= :bis) " +
           "ORDER BY b.belegDatum ASC NULLS FIRST, b.id ASC")
    List<Beleg> findValidierteImZeitraumFuerExport(@Param("von") LocalDate von,
                                                   @Param("bis") LocalDate bis);

    // ===================== Festschreibung / Monatsabschluss =====================

    /**
     * Alle noch nicht festgeschriebenen, geprueften Belege eines Monats --
     * genau die Menge, die ein Monatsabschluss festschreibt. Aufsteigend nach
     * Datum, damit die laufenden Nummern in der Reihenfolge vergeben werden,
     * in der die Bewegungen tatsaechlich stattgefunden haben.
     *
     * VERWORFENE bleiben draussen: sie sind buchhalterisch wirkungslos und
     * wuerden nur Nummern verbrauchen.
     *
     * Was nicht bar ist, kommt auch mit aelterem Datum noch dazu: Die Rechnung vom November, die erst nach dessen
     * Abschluss eintrifft, bekommt ihre Nummer mit dem naechsten Monat. Bargeld nicht, siehe
     * {@link #countNichtFestgeschriebenVor}.
     */
    @Query("SELECT b FROM Beleg b " +
           "LEFT JOIN FETCH b.lieferant " +
           "LEFT JOIN FETCH b.sachkonto " +
           "WHERE b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT " +
           "  AND b.festgeschrieben = false " +
           "  AND (b.belegDatum BETWEEN :von AND :bis OR b.belegDatum < :von AND NOT " + BAR + ") " +
           "ORDER BY b.belegDatum ASC NULLS FIRST, b.id ASC")
    List<Beleg> findFestzuschreibendeImZeitraum(@Param("von") LocalDate von,
                                                @Param("bis") LocalDate bis);

    /**
     * Belege eines Monats, die den Abschluss blockieren, weil sie noch nicht
     * geprueft sind. Ein Monat mit ungeprueften Belegen darf nicht
     * abgeschlossen werden -- sonst faellt die Buchung stillschweigend hinten
     * runter und das Kassenbuch hat eine Luecke, die niemand bemerkt.
     * Abgelegte Lieferscheine zählen nicht: Sie stehen nicht unter „Neu“ und werden nie gebucht.
     */
    @Query("SELECT COUNT(b) FROM Beleg b LEFT JOIN b.lieferant l " +
           "WHERE " + IM_EINGANG +
           "  AND b.belegDatum BETWEEN :von AND :bis")
    long countUngeprueftImZeitraum(@Param("von") LocalDate von, @Param("bis") LocalDate bis);

    /** Wie {@link #countUngeprueftImZeitraum}, nur Bargeld: Die warten in der Kasse, der Rest unter „Belege“. */
    @Query("SELECT COUNT(b) FROM Beleg b LEFT JOIN b.lieferant l " +
           "WHERE " + IM_EINGANG + " AND " + BAR +
           "  AND b.belegDatum BETWEEN :von AND :bis")
    long countUngeprueftBarImZeitraum(@Param("von") LocalDate von, @Param("bis") LocalDate bis);

    /** Belege {@link #OHNE_DATUM}; sie halten jeden Abschluss auf. Zu finden über {@link #findeOhneDatum}. */
    @Query("SELECT COUNT(b) FROM Beleg b LEFT JOIN b.lieferant l WHERE " + OHNE_DATUM)
    long countOhneBelegdatum();

    /** Wie {@link #countOhneBelegdatum}, nur Bargeld. */
    @Query("SELECT COUNT(b) FROM Beleg b LEFT JOIN b.lieferant l WHERE " + OHNE_DATUM + " AND " + BAR)
    long countOhneBelegdatumBar();

    /**
     * Geprueft, aber nicht festgeschrieben und aelter als der Abschluss-
     * zeitraum -- also zwischen die Stuehle gefallen.
     *
     * <p>Der Abschluss beginnt beim Tag nach dem letzten Abschluss. Bargeld
     * mit noch aelterem Datum wuerde von keinem kuenftigen Abschluss mehr
     * erfasst: nie nummeriert, nie festgeschrieben, dauerhaft frei aenderbar.
     * Deshalb blockiert es den Abschluss, statt still liegen zu bleiben.
     * Alles andere nimmt {@link #findFestzuschreibendeImZeitraum} mit.</p>
     */
    @Query("SELECT COUNT(b) FROM Beleg b " +
           "WHERE b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT " +
           "  AND b.festgeschrieben = false " +
           "  AND b.belegDatum IS NOT NULL " +
           "  AND b.belegDatum < :grenze AND " + BAR)
    long countNichtFestgeschriebenVor(@Param("grenze") LocalDate grenze);

    /**
     * Alle festgeschriebenen und geprueften Belege eines Monats, nach
     * laufender Nummer sortiert -- die Reihenfolge, in der sie im
     * Steuerberater-Paket erscheinen.
     */
    @Query("SELECT b FROM Beleg b " +
           "LEFT JOIN FETCH b.lieferant " +
           "LEFT JOIN FETCH b.sachkonto " +
           "WHERE b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT " +
           "  AND b.belegDatum BETWEEN :von AND :bis " +
           "ORDER BY b.laufendeNummer ASC NULLS FIRST, b.belegDatum ASC NULLS FIRST, b.id ASC")
    List<Beleg> findGeprueftImZeitraumNachNummer(@Param("von") LocalDate von,
                                                 @Param("bis") LocalDate bis);

    // ===================== MwSt-Satz als Anteil statt Prozent (Issue #577) =====================

    /** Nicht festgeschriebene Belege, die selbst oder an einer Position einen der Sätze tragen. */
    @Query("SELECT b.id FROM Beleg b "
           + "WHERE b.festgeschrieben = false "
           + "  AND (b.mwstSatz IN :saetze "
           + "    OR EXISTS (SELECT p.id FROM BelegPosition p WHERE p.beleg = b AND p.mwstSatz IN :saetze)) "
           + "ORDER BY b.id")
    List<Long> findIdsOffenerMitMwstSatz(@Param("saetze") Collection<BigDecimal> saetze);

    /** Nicht festgeschriebene Belege mit einem Satz zwischen 0 und 1 (Beleg oder Position), der keiner der Sätze ist. */
    @Query("SELECT b.id FROM Beleg b "
           + "WHERE b.festgeschrieben = false "
           + "  AND ((b.mwstSatz > 0 AND b.mwstSatz < 1 AND b.mwstSatz NOT IN :saetze) "
           + "    OR EXISTS (SELECT p.id FROM BelegPosition p WHERE p.beleg = b "
           + "               AND p.mwstSatz > 0 AND p.mwstSatz < 1 AND p.mwstSatz NOT IN :saetze)) "
           + "ORDER BY b.id")
    List<Long> findIdsOffenerMitUnklaremMwstSatz(@Param("saetze") Collection<BigDecimal> saetze);

    /** Festgeschriebene mit 0,19 statt 19: bleiben so, die Ausgaben rechnen den Satz um. */
    @Query("SELECT COUNT(b) FROM Beleg b WHERE b.festgeschrieben = true AND b.mwstSatz > 0 AND b.mwstSatz < 1")
    long countFestgeschriebeneMitMwstSatzAlsAnteil();

    /** Belege mit direkter, aktiver Kostenstelle je Lieferant ab dem Datum. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.KostenstellenHaeufigkeit(l.id, k.id, "
            + "k.bezeichnung, COUNT(b), MAX(b.belegDatum)) FROM Beleg b JOIN b.kostenstelle k JOIN b.lieferant l "
            + "WHERE l.id IN :lieferantIds AND k.aktiv = true AND b.belegDatum >= :ab "
            + "AND b.status <> org.example.kalkulationsprogramm.domain.BelegStatus.VERWORFEN "
            + "GROUP BY l.id, k.id, k.bezeichnung")
    List<KostenstellenHaeufigkeit> zaehleKostenstellenJeLieferant(
            @Param("lieferantIds") Collection<Long> lieferantIds, @Param("ab") LocalDate ab);
}
