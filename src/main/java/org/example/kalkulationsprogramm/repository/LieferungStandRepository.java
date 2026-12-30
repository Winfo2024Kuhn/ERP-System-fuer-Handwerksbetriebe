package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Lieferungen aus Sicht des Büros mit ihrem Stand (docs/WARENEINGANG_BUERO.md). Liest nur. Der Stand entsteht allein
 * hier in {@link #RANG}: Liste, Nachweis, Bestellübersicht und Zählung fragen alle dieselbe Regel.
 */
public interface LieferungStandRepository extends Repository<LieferantDokument, Long> {

    String REKLAMATION_OFFEN = "r.status IN (org.example.kalkulationsprogramm.domain.ReklamationStatus.OFFEN, "
            + "org.example.kalkulationsprogramm.domain.ReklamationStatus.IN_BEARBEITUNG)";
    /** Stelle in {@link org.example.kalkulationsprogramm.domain.LieferungStand}; der erste zutreffende Fall gilt. */
    String RANG = "CASE WHEN " + REKLAMATION_OFFEN + " THEN 0 WHEN k.id IS NULL THEN 1 "
            + "WHEN k.ergebnis = org.example.kalkulationsprogramm.domain.WareneingangErgebnis.MANGEL THEN 2 "
            + "WHEN EXISTS (SELECT t.id FROM WareneingangPosition t WHERE t.kontrolle = k AND t.hinweis IN ("
            + "org.example.kalkulationsprogramm.domain.WareneingangHinweis.NOCH_OFFEN, "
            + "org.example.kalkulationsprogramm.domain.WareneingangHinweis.FEHLT_AUF_LIEFERSCHEIN)) THEN 3 ELSE 4 END ";
    String ZEILE = "SELECT new org.example.kalkulationsprogramm.repository.LieferungStandRepository$Zeile("
            + "d.id, l.id, l.lieferantenname, gd.dokumentNummer, gd.dokumentDatum, d.uploadDatum, " + RANG
            + ", k.kontrolliertAm, m.vorname, m.nachname) ";
    String AUS = "FROM LieferantDokument d JOIN d.lieferant l LEFT JOIN d.geschaeftsdaten gd "
            + "LEFT JOIN WareneingangKontrolle k ON k.lieferschein = d LEFT JOIN k.reklamation r "
            + "LEFT JOIN k.mitarbeiter m "
            + "WHERE d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN ";
    String FILTER = "AND (k.id IS NOT NULL OR (:erweitert = true AND d.ausgeblendet = false "
            + "AND (CAST(:seit AS LocalDateTime) IS NULL OR d.uploadDatum >= :seit))) "
            + "AND (:rang < 0 OR " + RANG + " = :rang) "
            + "AND (:alleIds = true OR d.id IN :ids) "
            + "AND (:muster IS NULL OR lower(l.lieferantenname) LIKE :muster ESCAPE '\\' "
            + "OR lower(gd.dokumentNummer) LIKE :muster ESCAPE '\\' "
            + "OR EXISTS (SELECT p.id FROM WareneingangPosition p WHERE p.kontrolle = k "
            + "AND (lower(p.bezeichnung) LIKE :muster ESCAPE '\\' OR lower(p.werkstoff) LIKE :muster ESCAPE '\\' "
            + "OR lower(p.charge) LIKE :muster ESCAPE '\\')) "
            + "OR EXISTS (SELECT q.id FROM LieferantDokumentPosition q WHERE q.geschaeftsdokument = gd "
            + "AND (lower(q.bezeichnung) LIKE :muster ESCAPE '\\' OR lower(q.werkstoff) LIKE :muster ESCAPE '\\' "
            + "OR lower(q.charge) LIKE :muster ESCAPE '\\'))) ";

    record Zeile(Long id, Long lieferantId, String lieferantName, String nummer, LocalDate datum,
                 LocalDateTime eingegangenAm, Integer rang, LocalDateTime kontrolliertAm, String vorname,
                 String nachname) {
    }

    record Stand(Long lieferungId, Integer rang) {
    }

    /**
     * Was zu tun ist zuerst: offene Reklamationen, dann nicht kontrollierte, dann alle anderen; darin neueste zuerst.
     *
     * @param erweitert {@code false} = nur kontrollierte Lieferungen
     * @param seit      nicht kontrollierte frühestens ab diesem Eingang; {@code null} = ohne Grenze
     * @param rang      nur dieser Stand; negativ = alle
     * @param alleIds   {@code false} = nur {@code ids}, die dann nicht leer sein dürfen
     * @param muster    fertiges Muster aus {@code LikeMuster.enthaelt}; {@code null} = alle
     */
    @Query(value = ZEILE + AUS + FILTER + "ORDER BY CASE WHEN " + REKLAMATION_OFFEN
            + " THEN 0 WHEN k.id IS NULL THEN 1 ELSE 2 END, d.uploadDatum DESC, d.id DESC",
            countQuery = "SELECT COUNT(d) " + AUS + FILTER)
    Page<Zeile> finde(@Param("erweitert") boolean erweitert, @Param("seit") LocalDateTime seit,
                      @Param("rang") int rang, @Param("alleIds") boolean alleIds, @Param("ids") Collection<Long> ids,
                      @Param("muster") String muster, Pageable seite);

    /** Leer, wenn es keine Lieferung ist oder das Büro sie ausgeblendet hat, bevor jemand kontrolliert hat. */
    @Query(ZEILE + AUS + "AND d.id = :id AND (k.id IS NOT NULL OR d.ausgeblendet = false)")
    Optional<Zeile> finde(@Param("id") Long id);

    @Query("SELECT COUNT(d) " + AUS + "AND " + REKLAMATION_OFFEN)
    long zaehleOffeneReklamationen();

    /** Andere Dokumente als Lieferscheine fehlen in der Antwort. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.LieferungStandRepository$Stand(d.id, " + RANG + ") "
            + AUS + "AND d.id IN :ids")
    List<Stand> staende(@Param("ids") Collection<Long> ids);
}
