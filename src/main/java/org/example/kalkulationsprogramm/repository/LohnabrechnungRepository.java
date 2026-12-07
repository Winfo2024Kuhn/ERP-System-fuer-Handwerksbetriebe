package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface LohnabrechnungRepository extends JpaRepository<Lohnabrechnung, Long> {

    /**
     * Findet alle Lohnabrechnungen eines Mitarbeiters, sortiert nach Jahr und Monat absteigend.
     */
    List<Lohnabrechnung> findByMitarbeiterIdOrderByJahrDescMonatDesc(Long mitarbeiterId);

    /**
     * Liste „Lohnabrechnungen im System“: ein Jahr, wahlweise nur ein Monat und/oder ein Steuerberater
     * ({@code null} = alle). Monat absteigend, dann Name; seitenweise in der Datenbank.
     */
    @Query(value = "SELECT l FROM Lohnabrechnung l JOIN FETCH l.mitarbeiter m LEFT JOIN FETCH l.steuerberater s "
            + "WHERE l.jahr = :jahr AND (:monat IS NULL OR l.monat = :monat) "
            + "AND (:steuerberaterId IS NULL OR s.id = :steuerberaterId) "
            + "ORDER BY l.monat DESC, m.nachname ASC, m.vorname ASC, l.id DESC",
            countQuery = "SELECT COUNT(l) FROM Lohnabrechnung l LEFT JOIN l.steuerberater s "
            + "WHERE l.jahr = :jahr AND (:monat IS NULL OR l.monat = :monat) "
            + "AND (:steuerberaterId IS NULL OR s.id = :steuerberaterId)")
    Page<Lohnabrechnung> suche(@Param("jahr") Integer jahr, @Param("monat") Integer monat,
            @Param("steuerberaterId") Long steuerberaterId, Pageable seite);

    /**
     * Findet Lohnabrechnung für Mitarbeiter in einem bestimmten Monat/Jahr.
     */
    Optional<Lohnabrechnung> findByMitarbeiterIdAndJahrAndMonat(
            Long mitarbeiterId, Integer jahr, Integer monat);

    /**
     * Alle Lohnabrechnungen eines Mitarbeiters im Monat, die jüngste zuerst. Für das Nachtragen von
     * Hand: Alte Daten können Dubletten enthalten (kein eindeutiger Index), dann wirft
     * {@link #findByMitarbeiterIdAndJahrAndMonat} statt eine zu liefern.
     */
    List<Lohnabrechnung> findByMitarbeiterIdAndJahrAndMonatOrderByIdDesc(
            Long mitarbeiterId, Integer jahr, Integer monat);

    /**
     * Zählt Lohnabrechnungen pro Jahr.
     */
    @Query("SELECT l.jahr, COUNT(l) FROM Lohnabrechnung l GROUP BY l.jahr ORDER BY l.jahr DESC")
    List<Object[]> countByJahrGrouped();

    /**
     * Findet alle verfügbaren Jahre.
     */
    @Query("SELECT DISTINCT l.jahr FROM Lohnabrechnung l ORDER BY l.jahr DESC")
    List<Integer> findDistinctJahre();

    /**
     * Findet Lohnabrechnungen anhand der Quell-Email.
     */
    List<Lohnabrechnung> findBySourceEmailId(Long emailId);

    boolean existsBySourceEmailIdAndOriginalDateiname(Long emailId, String originalDateiname);

    /**
     * Summiert den Bruttolohn aller Lohnabrechnungen eines Mitarbeiters in einem Jahr.
     * Liefert 0 wenn keine Abrechnungen existieren.
     */
    @Query("SELECT COALESCE(SUM(l.bruttolohn), 0) FROM Lohnabrechnung l " +
            "WHERE l.mitarbeiter.id = :mitarbeiterId AND l.jahr = :jahr")
    BigDecimal sumBruttolohnByMitarbeiterIdAndJahr(
            @Param("mitarbeiterId") Long mitarbeiterId,
            @Param("jahr") Integer jahr);

    /**
     * Je Mitarbeiter eines Jahres: [mitarbeiterId (Long), Summe Brutto (BigDecimal), Anzahl
     * verschiedener Monate mit Abrechnung (Long)] – eine Abfrage für alle (Stundensatz-Rechner,
     * Hochrechnung im laufenden Jahr).
     */
    @Query("SELECT l.mitarbeiter.id, COALESCE(SUM(l.bruttolohn), 0), COUNT(DISTINCT l.monat) " +
            "FROM Lohnabrechnung l WHERE l.jahr = :jahr GROUP BY l.mitarbeiter.id")
    List<Object[]> summeUndMonateJeMitarbeiter(@Param("jahr") Integer jahr);

    /**
     * Summe Brutto je Monat eines Jahres, gruppiert nach dem, wovon der Arbeitgeberanteil
     * Sozialversicherung abhängt (Beschäftigungsart, Zusatzbeitrag der Krankenkasse). Nur
     * Abrechnungen mit Bruttolohn. Eine Abfrage für die ganze Erfolgsanalyse eines Jahres.
     */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.LohnsummeJeMonat("
            + "l.monat, m.beschaeftigungsart, k.zusatzbeitragProzent, SUM(l.bruttolohn)) "
            + "FROM Lohnabrechnung l JOIN l.mitarbeiter m LEFT JOIN m.krankenkasse k "
            + "WHERE l.jahr = :jahr AND l.bruttolohn IS NOT NULL "
            + "GROUP BY l.monat, m.beschaeftigungsart, k.zusatzbeitragProzent")
    List<LohnsummeJeMonat> summeBruttoJeMonatUndSvGruppe(@Param("jahr") Integer jahr);

    /**
     * Je Mitarbeiter die Monate eines Jahres, für die es eine Abrechnung mit Bruttolohn gibt
     * (ohne Doppelte). Eine Abfrage für die Lückenprüfung der Erfolgsanalyse.
     */
    @Query("SELECT DISTINCT new org.example.kalkulationsprogramm.repository.MitarbeiterMonat("
            + "l.mitarbeiter.id, l.monat) FROM Lohnabrechnung l "
            + "WHERE l.jahr = :jahr AND l.bruttolohn IS NOT NULL")
    List<MitarbeiterMonat> mitarbeiterMonateMitBrutto(@Param("jahr") Integer jahr);

    /**
     * Zaehlt Lohnabrechnungen eines Mitarbeiters fuer ein Jahr (max. 12).
     */
    long countByMitarbeiterIdAndJahr(Long mitarbeiterId, Integer jahr);

    /**
     * Welche dieser Mitarbeiter haben im Monat schon eine Abrechnung mit Bruttolohn? Eine Abfrage für
     * die ganze Sammel-PDF (Hinweis „schon vorhanden“, 409 beim Ablegen).
     */
    @Query("SELECT DISTINCT l.mitarbeiter.id FROM Lohnabrechnung l WHERE l.jahr = :jahr AND l.monat = :monat "
            + "AND l.bruttolohn IS NOT NULL AND l.mitarbeiter.id IN :mitarbeiterIds")
    List<Long> mitarbeiterIdsMitBrutto(@Param("jahr") Integer jahr, @Param("monat") Integer monat,
            @Param("mitarbeiterIds") Collection<Long> mitarbeiterIds);

    /**
     * Summe Bruttolohn je Jahr für diese Jahre – eine Aggregat-Abfrage für eine ganze Seite der Übersicht
     * „Unfallversicherung“. Jahre ohne Abrechnung fehlen im Ergebnis.
     */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.LohnsummeJeJahr(l.jahr, SUM(l.bruttolohn)) "
            + "FROM Lohnabrechnung l WHERE l.jahr IN :jahre AND l.bruttolohn IS NOT NULL GROUP BY l.jahr")
    List<LohnsummeJeJahr> bruttoSummeJeJahr(@Param("jahre") List<Integer> jahre);
}
