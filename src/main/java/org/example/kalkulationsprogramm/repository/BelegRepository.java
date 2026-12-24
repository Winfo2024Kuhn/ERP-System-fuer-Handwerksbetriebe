package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface BelegRepository extends JpaRepository<Beleg, Long> {

    /** Gibt es im Zeitraum einen Beleg dieser Kategorie auf dem Sachkonto (z. B. Lohn aus der Kasse)? */
    boolean existsByBelegKategorieAndSachkonto_NummerAndBelegDatumBetween(BelegKategorie kategorie, String sachkontoNummer,
            LocalDate von, LocalDate bis);

    List<Beleg> findByStatusOrderByUploadDatumDesc(BelegStatus status);

    /**
     * Eine Seite der Liste „Belege &amp; Kasse“ ({@code service/beleg/BelegListe}), neueste Uploads zuerst,
     * bei gleicher Zeit nach ID (stabil über Seiten). Schalter je Ansicht: {@code nurNeue} (Eingang),
     * {@code ohneVerworfene} (Alle).
     * {@code muster} ist {@code null} (keine Suche) oder ein {@code LikeMuster.enthaelt}-Muster in
     * Kleinbuchstaben; gesucht wird in Belegnummer, Beschreibung, Lieferantenname, KI-Lieferant und
     * Dateiname. Alle FETCH-Joins sind To-one, deshalb schneidet die Datenbank die Seite; die
     * Zählabfrage kommt ohne FETCH aus. Sortierung steht hier, das {@link Pageable} bleibt unsortiert.
     */
    @Query(value = "SELECT b FROM Beleg b "
            + "LEFT JOIN FETCH b.lieferant l "
            + "LEFT JOIN FETCH b.sachkonto "
            + "LEFT JOIN FETCH b.kostenstelle "
            + "LEFT JOIN FETCH b.uploadedBy "
            + "LEFT JOIN FETCH b.validiertVon "
            + LISTEN_FILTER
            + "ORDER BY b.uploadDatum DESC, b.id DESC",
            countQuery = "SELECT count(b) FROM Beleg b LEFT JOIN b.lieferant l " + LISTEN_FILTER)
    Page<Beleg> findeListe(@Param("nurNeue") boolean nurNeue,
                           @Param("ohneVerworfene") boolean ohneVerworfene,
                           @Param("muster") String muster,
                           Pageable seite);

    /** Bedingungen von {@link #findeListe}, gemeinsam für Liste und Zählabfrage. */
    String LISTEN_FILTER = "WHERE (:nurNeue = false OR b.status = org.example.kalkulationsprogramm.domain.BelegStatus.NEU) "
            + "AND (:ohneVerworfene = false OR b.status <> org.example.kalkulationsprogramm.domain.BelegStatus.VERWORFEN) "
            + "AND (:muster IS NULL "
            + "     OR lower(b.belegNummer) LIKE :muster ESCAPE '\\' "
            + "     OR lower(b.beschreibung) LIKE :muster ESCAPE '\\' "
            + "     OR lower(l.lieferantenname) LIKE :muster ESCAPE '\\' "
            + "     OR lower(b.kiVorgeschlagenerLieferant) LIKE :muster ESCAPE '\\' "
            + "     OR lower(b.originalDateiname) LIKE :muster ESCAPE '\\') ";

    /** Zähler für Reiter (z. B. „Eingang“ = {@code NEU}). */
    long countByStatus(BelegStatus status);

    @Query("SELECT b FROM Beleg b "
           + "LEFT JOIN FETCH b.lieferant "
           + "LEFT JOIN FETCH b.kostenstelle "
           + "LEFT JOIN b.sachkonto sk "
           + "WHERE b.status <> org.example.kalkulationsprogramm.domain.BelegStatus.VERWORFEN "
           + "  AND (b.istUmbuchung = false OR b.istUmbuchung IS NULL) "
           + "  AND b.belegKategorie NOT IN (org.example.kalkulationsprogramm.domain.BelegKategorie.PRIVATEINLAGE, org.example.kalkulationsprogramm.domain.BelegKategorie.PRIVATENTNAHME) "
           + "  AND (b.belegKategorie <> org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_AUSGABE OR sk.id IS NULL OR sk.nummer <> '4120') "
           + "  AND b.kostenstelle IS NULL "
           + "  AND NOT EXISTS (SELECT a.id FROM BelegKostenstellenAnteil a WHERE a.beleg = b) "
           + "  AND NOT EXISTS (SELECT d.id FROM LieferantDokument d WHERE d.beleg = b "
           + "    AND d.typ <> org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN) "
           + "ORDER BY b.belegDatum DESC NULLS LAST, b.uploadDatum DESC")
    List<Beleg> findNichtEmailImportierteOhneKostenstellenZuordnung();

    /**
     * Liefert die zuletzt vom angegebenen Mitarbeiter hochgeladenen Belege.
     * Wird vom Mobile-Endpoint {@code GET /api/buchhaltung/mobile/belege}
     * verwendet, damit der Buchhalter am Handy nach App-Wechsel/Reload seine
     * frisch gescannten Belege wiederfindet — Limit auf 20, weil die Liste
     * nur den Wiederfindungs-Use-Case bedient (Validierung passiert am PC).
     */
    List<Beleg> findTop20ByUploadedByOrderByUploadDatumDesc(Mitarbeiter uploadedBy);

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
           "  AND b.belegKategorie NOT IN (org.example.kalkulationsprogramm.domain.BelegKategorie.PRIVATEINLAGE, org.example.kalkulationsprogramm.domain.BelegKategorie.PRIVATENTNAHME) " +
           "  AND (b.belegKategorie <> org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_AUSGABE OR sk.id IS NULL OR sk.nummer <> '4120') " +
           "  AND ks.istFixkosten = true " +
           "  AND b.belegDatum BETWEEN :von AND :bis " +
           "  AND b.betragBrutto IS NOT NULL " +
           "  AND NOT EXISTS (SELECT d.id FROM LieferantDokument d WHERE d.beleg = b "
           + "    AND d.typ <> org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN)")
    List<Beleg> findValidierteFixkostenBelegeImZeitraum(@Param("von") LocalDate von,
                                                       @Param("bis") LocalDate bis);

    /**
     * Liefert die letzten Belege desselben Lieferanten, die schon eine
     * Kostenstellen-Zuordnung haben — vom KI-Agent als "aehnliche_belege"-Tool
     * verwendet, um aus historischen Zuordnungen zu lernen.
     */
    @Query("SELECT b FROM Beleg b LEFT JOIN FETCH b.kostenstelle LEFT JOIN FETCH b.sachkonto " +
           "WHERE b.lieferant.id = :lieferantId " +
           "  AND b.kostenstelle IS NOT NULL " +
           "ORDER BY b.belegDatum DESC NULLS LAST, b.id DESC")
    List<Beleg> findAehnlicheBelegeByLieferant(@Param("lieferantId") Long lieferantId,
                                               org.springframework.data.domain.Pageable pageable);

    @Query("SELECT b FROM Beleg b LEFT JOIN FETCH b.sachkonto LEFT JOIN FETCH b.kostenstelle "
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
     */
    @Query("SELECT b FROM Beleg b " +
           "LEFT JOIN FETCH b.lieferant " +
           "LEFT JOIN FETCH b.sachkonto " +
           "WHERE b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT " +
           "  AND b.festgeschrieben = false " +
           "  AND b.belegDatum BETWEEN :von AND :bis " +
           "ORDER BY b.belegDatum ASC NULLS FIRST, b.id ASC")
    List<Beleg> findFestzuschreibendeImZeitraum(@Param("von") LocalDate von,
                                                @Param("bis") LocalDate bis);

    /**
     * Belege eines Monats, die den Abschluss blockieren, weil sie noch nicht
     * geprueft sind. Ein Monat mit ungeprueften Belegen darf nicht
     * abgeschlossen werden -- sonst faellt die Buchung stillschweigend hinten
     * runter und das Kassenbuch hat eine Luecke, die niemand bemerkt.
     */
    @Query("SELECT COUNT(b) FROM Beleg b " +
           "WHERE b.status = org.example.kalkulationsprogramm.domain.BelegStatus.NEU " +
           "  AND b.belegDatum BETWEEN :von AND :bis")
    long countUngeprueftImZeitraum(@Param("von") LocalDate von, @Param("bis") LocalDate bis);

    /**
     * Belege ohne Belegdatum. Die haengen in keinem Monat und wuerden von
     * jedem Abschluss uebersehen -- der Buchhalter muss sie zuerst datieren.
     */
    @Query("SELECT COUNT(b) FROM Beleg b " +
           "WHERE b.belegDatum IS NULL " +
           "  AND b.status <> org.example.kalkulationsprogramm.domain.BelegStatus.VERWORFEN")
    long countOhneBelegdatum();

    /**
     * Geprueft, aber nicht festgeschrieben und aelter als der Abschluss-
     * zeitraum -- also zwischen die Stuehle gefallen.
     *
     * <p>Der Abschluss beginnt beim Tag nach dem letzten Abschluss. Ein Beleg
     * mit noch aelterem Datum wuerde von keinem kuenftigen Abschluss mehr
     * erfasst: nie nummeriert, nie festgeschrieben, dauerhaft frei aenderbar.
     * Deshalb blockiert er den Abschluss, statt still liegen zu bleiben.</p>
     */
    @Query("SELECT COUNT(b) FROM Beleg b " +
           "WHERE b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT " +
           "  AND b.festgeschrieben = false " +
           "  AND b.belegDatum IS NOT NULL " +
           "  AND b.belegDatum < :grenze")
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
}
