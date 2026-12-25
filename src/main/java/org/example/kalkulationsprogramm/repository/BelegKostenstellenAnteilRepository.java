package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface BelegKostenstellenAnteilRepository extends JpaRepository<BelegKostenstellenAnteil, Long> {

    @Query("SELECT a FROM BelegKostenstellenAnteil a WHERE a.beleg.id = :belegId ORDER BY a.id ASC")
    List<BelegKostenstellenAnteil> findByBelegId(@Param("belegId") Long belegId);

    @Query("SELECT a FROM BelegKostenstellenAnteil a JOIN FETCH a.beleg LEFT JOIN FETCH a.kostenstelle WHERE a.beleg.id IN :belegIds ORDER BY a.id ASC")
    List<BelegKostenstellenAnteil> findByBelegIds(@Param("belegIds") List<Long> belegIds);

    @Modifying
    @Query("DELETE FROM BelegKostenstellenAnteil a WHERE a.beleg.id = :belegId")
    void deleteByBelegId(@Param("belegId") Long belegId);

    /**
     * Je Beleg die Summe der bereits auf Kostenstellen aufgeteilten Betraege
     * (ohne Streckung, also der volle zugeordnete Betrag).
     *
     * Der Verrechnungslohn-Rechner braucht das, um einen Beleg nicht doppelt zu
     * zaehlen: die PC-Oberflaeche laesst eine direkte {@code Beleg.kostenstelle}
     * UND Anteile gleichzeitig zu. Gezaehlt wird ueber die direkte Kostenstelle
     * nur noch der Rest, der nicht aufgeteilt ist -- bei einer Aufteilung von
     * z.B. 60 % bleiben so die restlichen 40 % erhalten, statt ersatzlos zu
     * verschwinden.
     *
     * Nur Belege mit Belegdatum im Zeitraum – mehr braucht der Rechner nicht, und die Tabelle wächst.
     *
     * @return Zeilen mit [0] = Beleg-ID (Long), [1] = Summe (BigDecimal, kann null sein)
     */
    @Query("SELECT a.beleg.id, SUM(a.berechneterBetrag) FROM BelegKostenstellenAnteil a "
            + "WHERE a.beleg.belegDatum BETWEEN :von AND :bis "
            + "GROUP BY a.beleg.id")
    List<Object[]> summiereAufgeteilteBetraegeProBelegImZeitraum(@Param("von") LocalDate von,
                                                                 @Param("bis") LocalDate bis);

    /**
     * Alle Anteile auf einer bestimmten Kostenstelle, deren Streckungs-Zeitraum
     * das gegebene Jahr enthaelt. Wird vom Verrechnungslohn-Rechner verwendet,
     * um auch gestreckte Bar-Belege in die Gemeinkosten einzubeziehen.
     */
    @Query("SELECT a FROM BelegKostenstellenAnteil a "
            + "WHERE a.kostenstelle.id = :kostenstelleId "
            + "AND (a.streckungStartJahr IS NULL OR a.streckungStartJahr <= :jahr) "
            + "AND (a.streckungStartJahr IS NULL OR a.streckungJahre IS NULL "
            + "     OR a.streckungJahre <= 1 OR :jahr < a.streckungStartJahr + a.streckungJahre)")
    List<BelegKostenstellenAnteil> findAktiveByKostenstelleUndJahr(
            @Param("kostenstelleId") Long kostenstelleId,
            @Param("jahr") int jahr);

    /**
     * Alle Anteile, die im gegebenen Jahr in den Gemeinkostentopf einfliessen:
     * Beleg muss VALIDIERT sein, Kostenstelle muss als Fixkosten markiert sein,
     * und der Streckungs-Zeitraum muss das Jahr abdecken. Wird vom
     * Verrechnungslohn-Rechner verwendet — ersetzt findAll() + Java-Filter,
     * das mit wachsender Beleg-Tabelle nicht skaliert.
     *
     * <p>Semantik exakt wie {@link BelegKostenstellenAnteil#isStreckungAktivFuerJahr(int)}:</p>
     * <ul>
     *   <li>Nicht gestreckt (streckungJahre &le; 1): matched <strong>nur</strong> wenn
     *       {@code streckungStartJahr == :jahr} oder {@code streckungStartJahr IS NULL}
     *       (NULL = "kein konkretes Jahr gesetzt" = unbeschraenkt, Altdaten-Fall).</li>
     *   <li>Gestreckt (streckungJahre &gt; 1): matched fuer Jahre im Intervall
     *       {@code [startJahr, startJahr+jahre)}.</li>
     * </ul>
     * <p>Wichtig: ohne den Year-Match wuerde ein 2024er Bar-Beleg auch in 2025
     * und 2026 wieder in den Gemeinkostentopf einfliessen — Verrechnungslohn-
     * Verfaelschung.</p>
     */
    @Query("SELECT a FROM BelegKostenstellenAnteil a "
            + "JOIN FETCH a.kostenstelle ks "
            + "JOIN FETCH a.beleg b "
            + "LEFT JOIN b.sachkonto sk "
            + "WHERE b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT "
            + "AND (b.istUmbuchung = false OR b.istUmbuchung IS NULL) "
            + "AND b.belegKategorie NOT IN (org.example.kalkulationsprogramm.domain.BelegKategorie.PRIVATEINLAGE, org.example.kalkulationsprogramm.domain.BelegKategorie.PRIVATENTNAHME) "
            + "AND (b.belegKategorie <> org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_AUSGABE OR sk.id IS NULL OR sk.nummer <> '4120') "
            + "AND ks.istFixkosten = true "
            // Gleicher Ausschluss wie in BelegRepository#findValidierteFixkostenBelegeImZeitraum:
            // Belege mit Lieferanten-Dokument laufen schon ueber
            // LieferantDokumentProjektAnteil in die Gemeinkosten.
            + "AND NOT EXISTS (SELECT d.id FROM LieferantDokument d WHERE d.beleg = b "
           + "    AND d.typ <> org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN) "
            + "AND ("
            + "  ((a.streckungJahre IS NULL OR a.streckungJahre <= 1) "
            + "   AND (a.streckungStartJahr IS NULL OR a.streckungStartJahr = :jahr))"
            + "  OR "
            + "  (a.streckungJahre > 1 AND a.streckungStartJahr IS NOT NULL "
            + "   AND :jahr >= a.streckungStartJahr "
            + "   AND :jahr < a.streckungStartJahr + a.streckungJahre)"
            + ")")
    List<BelegKostenstellenAnteil> findAktiveFixkostenAnteileImJahr(@Param("jahr") int jahr);

    /** Aufgeteilte Belege je Lieferant und aktiver Kostenstelle ab dem Datum. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.KostenstellenHaeufigkeit(l.id, k.id, "
            + "k.bezeichnung, COUNT(a), MAX(b.belegDatum)) FROM BelegKostenstellenAnteil a "
            + "JOIN a.kostenstelle k JOIN a.beleg b JOIN b.lieferant l "
            + "WHERE l.id IN :lieferantIds AND k.aktiv = true AND b.belegDatum >= :ab "
            + "AND b.status <> org.example.kalkulationsprogramm.domain.BelegStatus.VERWORFEN "
            + "GROUP BY l.id, k.id, k.bezeichnung")
    List<KostenstellenHaeufigkeit> zaehleKostenstellenJeLieferant(
            @Param("lieferantIds") Collection<Long> lieferantIds, @Param("ab") LocalDate ab);
}
