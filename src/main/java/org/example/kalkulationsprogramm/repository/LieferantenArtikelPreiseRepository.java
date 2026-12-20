package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.LieferantenArtikelPreise;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Zugriff auf die Preishistorie.
 *
 * <p>Die Tabelle enthaelt seit Migration V338 auch vergangene Preisstaende. Alle
 * Methoden, die "den Preis" meinen, filtern deshalb auf {@code aktuell = true}.
 * Fuer die Verlaufsanzeige stehen die {@code ...Verlauf}-Methoden bereit.
 */
public interface LieferantenArtikelPreiseRepository
        extends JpaRepository<LieferantenArtikelPreise, Long>,
        JpaSpecificationExecutor<LieferantenArtikelPreise> {

    /** Der derzeit gueltige Preis eines Lieferanten fuer einen Artikel. */
    Optional<LieferantenArtikelPreise> findByArtikel_IdAndLieferant_IdAndAktuellTrue(Long artikelId, Long lieferantId);

    /**
     * Die aktuellen Stände eines Artikels bei einem Lieferanten mit Zeilensperre ({@code SELECT … FOR UPDATE}),
     * jüngster (höchste ID) zuerst – robust gegen Altdaten mit mehreren aktuellen Ständen. Für das Zuordnen
     * neuer Artikelnummern: Zwei gleichzeitige Klicks warten aufeinander (höchstens {@link #SPERRE_WARTEN_MS} ms),
     * statt zwei aktuelle Stände zu schreiben.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = SPERRE_WARTEN_MS))
    @Query("SELECT p FROM LieferantenArtikelPreise p WHERE p.artikel.id = :artikelId "
            + "AND p.lieferant.id = :lieferantId AND p.aktuell = true ORDER BY p.id DESC")
    List<LieferantenArtikelPreise> sperreAktuelle(@Param("artikelId") Long artikelId,
            @Param("lieferantId") Long lieferantId);

    /** Höchstens so lange (ms) wartet {@link #sperreAktuelle} auf gesperrte Preiszeilen. */
    String SPERRE_WARTEN_MS = "5000";

    /** Der derzeit gueltige Eintrag zu einer Lieferanten-Artikelnummer. */
    Optional<LieferantenArtikelPreise> findByExterneArtikelnummerIgnoreCaseAndLieferant_IdAndAktuellTrue(
            String externeArtikelnummer, Long lieferantId);

    /**
     * Die derzeit gueltigen Eintraege zu mehreren Lieferanten-Artikelnummern in
     * einem Rutsch - fuer die Preisuebernahme aus einer Rechnung mit vielen
     * Positionen, die sonst eine Anfrage je Position braeuchte.
     *
     * <p>Spring Data unterstuetzt {@code IgnoreCase} nicht zusammen mit {@code In},
     * deshalb hier {@code UPPER(...)} im JPQL statt einer abgeleiteten
     * Methodensignatur. Der Aufrufer muss {@code externeArtikelnummern} bereits in
     * Grossschreibung uebergeben.
     *
     * <p><b>Setzt ASCII-Artikelnummern voraus.</b> Der Abgleich stellt das
     * {@code UPPER()} der Datenbank gegen ein {@code toUpperCase()} in Java, und
     * die beiden sind sich nur bei ASCII einig: Java macht aus "ß" die zwei
     * Zeichen "SS", die Datenbank laesst es stehen. Eine Artikelnummer mit Umlaut oder
     * Eszett wuerde deshalb nicht gefunden. In den bisher gesehenen
     * Lieferantenkatalogen kommen nur Ziffern, Buchstaben, Punkt und Bindestrich
     * vor; taucht je etwas anderes auf, muss der Abgleich auf beiden Seiten
     * dieselbe Normalisierung verwenden.
     */
    @Query("""
            SELECT p FROM LieferantenArtikelPreise p
            WHERE p.lieferant.id = :lieferantId AND p.aktuell = true
            AND UPPER(p.externeArtikelnummer) IN :externeArtikelnummern
            """)
    List<LieferantenArtikelPreise> findByLieferant_IdAndAktuellTrueAndExterneArtikelnummerIn(
            @Param("lieferantId") Long lieferantId,
            @Param("externeArtikelnummern") Collection<String> externeArtikelnummern);

    /** Alle derzeit gueltigen Preise eines Artikels, guenstigster zuerst. */
    @Query("""
            SELECT p FROM LieferantenArtikelPreise p
            LEFT JOIN FETCH p.lieferant
            WHERE p.artikel.id = :artikelId AND p.aktuell = true AND p.preis IS NOT NULL
            ORDER BY p.preis ASC
            """)
    List<LieferantenArtikelPreise> findeAktuellePreise(@Param("artikelId") Long artikelId);

    /** Vollstaendiger Preisverlauf eines Artikels, juengster Stand zuerst. */
    @Query("""
            SELECT p FROM LieferantenArtikelPreise p
            LEFT JOIN FETCH p.lieferant
            WHERE p.artikel.id = :artikelId AND p.preis IS NOT NULL
            ORDER BY p.preisAenderungsdatum DESC NULLS LAST, p.id DESC
            """)
    List<LieferantenArtikelPreise> findeVerlauf(@Param("artikelId") Long artikelId);

    /**
     * Setzt bisherige Preisstaende eines Lieferanten auf "nicht mehr aktuell".
     * Wird aufgerufen, bevor ein neuer Stand geschrieben wird, damit immer genau
     * ein Eintrag je Artikel und Lieferant als aktuell gilt.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE LieferantenArtikelPreise p SET p.aktuell = false
            WHERE p.artikel.id = :artikelId AND p.lieferant.id = :lieferantId AND p.aktuell = true
            """)
    int markiereBisherigeAlsVeraltet(@Param("artikelId") Long artikelId, @Param("lieferantId") Long lieferantId);

    /** Anzahl verschiedener Artikel, für die es von diesem Lieferanten Preise gibt. */
    @Query("SELECT COUNT(DISTINCT p.artikel.id) FROM LieferantenArtikelPreise p WHERE p.lieferant.id = :lieferantId")
    long zaehleArtikelVonLieferant(@Param("lieferantId") Long lieferantId);

    /**
     * Aktuelle Preisstände eines Lieferanten samt Artikel und Werkstoff, jüngster zuerst – die Kandidaten
     * für Vorschläge zu neuen Artikelnummern ({@code service/preisuebernahme/ArtikelVorschlaege}).
     * Begrenzt über {@code seite}, damit ein großer Katalog nicht ganz geladen wird.
     */
    @Query("""
            SELECT p FROM LieferantenArtikelPreise p
            JOIN FETCH p.artikel a
            LEFT JOIN FETCH a.werkstoff
            WHERE p.lieferant.id = :lieferantId AND p.aktuell = true
            ORDER BY p.preisAenderungsdatum DESC NULLS LAST, p.id DESC
            """)
    List<LieferantenArtikelPreise> findeAktuelleMitArtikel(@Param("lieferantId") Long lieferantId, Pageable seite);
}
