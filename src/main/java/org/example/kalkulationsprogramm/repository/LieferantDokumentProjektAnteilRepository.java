package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.time.LocalDate;
import java.util.List;

public interface LieferantDokumentProjektAnteilRepository extends JpaRepository<LieferantDokumentProjektAnteil, Long> {

    /**
     * Anteile auf Fixkosten-Kostenstellen, die im Jahr zählen – gleiche Regel wie
     * {@link LieferantDokumentProjektAnteil#isStreckungAktivFuerJahr(int)}: ohne Startjahr in jedem
     * Jahr, ohne Streckung nur im Startjahr, gestreckt vom Startjahr an so viele Jahre wie
     * {@code streckungJahre}. Kostenstelle und Dokument (Gutschriften zählen negativ) kommen gleich mit, keine
     * Abfrage je Anteil.
     */
    @Query("SELECT pa FROM LieferantDokumentProjektAnteil pa "
            + "JOIN FETCH pa.kostenstelle ks "
            + "JOIN FETCH pa.dokument d "
            + "LEFT JOIN FETCH d.geschaeftsdaten "
            + "WHERE ks.istFixkosten = true "
            + "AND (pa.streckungStartJahr IS NULL "
            + "  OR ((pa.streckungJahre IS NULL OR pa.streckungJahre <= 1) AND pa.streckungStartJahr = :jahr) "
            + "  OR (pa.streckungJahre > 1 AND :jahr >= pa.streckungStartJahr "
            + "      AND :jahr < pa.streckungStartJahr + pa.streckungJahre))")
    List<LieferantDokumentProjektAnteil> findAktiveFixkostenAnteileImJahr(@Param("jahr") int jahr);

    /** Welche dieser Dokumente sind einem Projekt oder einer Kostenstelle zugeordnet? */
    @Query("SELECT DISTINCT pa.dokument.id FROM LieferantDokumentProjektAnteil pa WHERE pa.dokument.id IN :dokumentIds")
    List<Long> findZugeordneteDokumentIds(@Param("dokumentIds") Collection<Long> dokumentIds);

    /** Projekte vieler Dokumente, nur mit dem Namen. Kostenstellen fehlen. */
    @Query("SELECT d.id AS dokumentId, p.id AS projektId, p.bauvorhaben AS bauvorhaben "
            + "FROM LieferantDokumentProjektAnteil pa JOIN pa.dokument d JOIN pa.projekt p "
            + "WHERE d.id IN :dokumentIds ORDER BY pa.id")
    List<DokumentProjekt> findeProjekte(@Param("dokumentIds") Collection<Long> dokumentIds);

    interface DokumentProjekt {
        Long getDokumentId();

        Long getProjektId();

        String getBauvorhaben();
    }

    /** Nicht ausgeblendete Rechnungen, die ganz oder teilweise auf dieses Projekt gehen. */
    @Query("SELECT DISTINCT d.id FROM LieferantDokumentProjektAnteil pa JOIN pa.dokument d "
            + "WHERE pa.projekt.id = :projektId AND d.ausgeblendet = false "
            + "AND d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG")
    List<Long> findeRechnungIds(@Param("projektId") Long projektId);

    /**
     * Findet alle Projekt-Anteile für ein bestimmtes Dokument.
     */
    List<LieferantDokumentProjektAnteil> findByDokumentId(Long dokumentId);

    /**
     * Findet alle Projekt-Anteile für ein bestimmtes Dokument mit eager-loaded Projekt/Kostenstelle/User.
     */
    @Query("SELECT pa FROM LieferantDokumentProjektAnteil pa " +
            "LEFT JOIN FETCH pa.projekt " +
            "LEFT JOIN FETCH pa.kostenstelle " +
            "LEFT JOIN FETCH pa.zugeordnetVon " +
            "WHERE pa.dokument.id = :dokumentId")
    List<LieferantDokumentProjektAnteil> findByDokumentIdEager(@Param("dokumentId") Long dokumentId);

    /** Anteile vieler Dokumente auf einmal, mit Projekt samt Kunde und Kostenstelle, in fester Reihenfolge. */
    @Query("SELECT pa FROM LieferantDokumentProjektAnteil pa "
            + "LEFT JOIN FETCH pa.projekt pr LEFT JOIN FETCH pr.kundenId "
            + "LEFT JOIN FETCH pa.kostenstelle "
            + "WHERE pa.dokument.id IN :dokumentIds ORDER BY pa.id")
    List<LieferantDokumentProjektAnteil> findeZuDokumenten(@Param("dokumentIds") Collection<Long> dokumentIds);

    /**
     * Findet alle Dokument-Anteile für ein Projekt mit eager-loaded Dokument + Geschäftsdaten + Lieferant,
     * nach ID sortiert (bei doppelter Zuordnung zählt die letzte).
     */
    @Query("SELECT pa FROM LieferantDokumentProjektAnteil pa " +
            "LEFT JOIN FETCH pa.dokument d " +
            "LEFT JOIN FETCH d.geschaeftsdaten " +
            "LEFT JOIN FETCH d.lieferant " +
            "LEFT JOIN FETCH d.attachment a " +
            "LEFT JOIN FETCH a.email " +
            "LEFT JOIN FETCH pa.zugeordnetVon " +
            "WHERE pa.projekt.id = :projektId ORDER BY pa.id ASC")
    List<LieferantDokumentProjektAnteil> findByProjektIdEager(@Param("projektId") Long projektId);

    /**
     * Was die Nachkalkulation aus den Lieferantendokumenten braucht, für viele Projekte auf einmal. Nach ID
     * sortiert, damit bei doppelter Zuordnung immer dieselbe zählt.
     */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.LieferantenanteilZeile(pa.projekt.id, d.id, "
            + "pa.prozent, pa.berechneterBetrag, gd.betragNetto, d.typ) "
            + "FROM LieferantDokumentProjektAnteil pa JOIN pa.dokument d LEFT JOIN d.geschaeftsdaten gd "
            + "WHERE pa.projekt.id IN :ids ORDER BY pa.id ASC")
    List<LieferantenanteilZeile> findLieferantenanteileJeProjekt(@Param("ids") Collection<Long> ids);

    /** Zuordnungen je Lieferant und aktiver Kostenstelle an Dokumenten ab dem Datum. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.KostenstellenHaeufigkeit(l.id, k.id, "
            + "k.bezeichnung, COUNT(pa), MAX(g.dokumentDatum)) FROM LieferantDokumentProjektAnteil pa "
            + "JOIN pa.kostenstelle k JOIN pa.dokument d JOIN d.lieferant l JOIN d.geschaeftsdaten g "
            + "WHERE l.id IN :lieferantIds AND k.aktiv = true AND g.dokumentDatum >= :ab "
            + "GROUP BY l.id, k.id, k.bezeichnung")
    List<KostenstellenHaeufigkeit> zaehleKostenstellenJeLieferant(
            @Param("lieferantIds") Collection<Long> lieferantIds, @Param("ab") LocalDate ab);
}
