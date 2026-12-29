package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LieferantenRepository extends JpaRepository<Lieferanten, Long>, JpaSpecificationExecutor<Lieferanten> {

    List<Lieferanten> findAllByLieferantennameIgnoreCaseOrderByIdAsc(String lieferantenname);

    /**
     * Lieferant zu einem Namen, ohne Gross-/Kleinschreibung - "würth" findet "Würth".
     *
     * <p>MySQL vergleicht ueber die Kollation ohnehin so, und sein Unique-Index laesst
     * keine zweite Schreibweise zu. PostgreSQL unterscheidet beides; dort koennen
     * "Würth" und "WÜRTH" nebeneinander stehen. Dann gewinnt die exakte Schreibweise,
     * sonst der aelteste Eintrag - statt eines Fehlers wegen mehrerer Treffer.
     */
    default Optional<Lieferanten> findByLieferantennameIgnoreCase(String lieferantenname) {
        if (lieferantenname == null) {
            return Optional.empty();
        }
        List<Lieferanten> treffer = findAllByLieferantennameIgnoreCaseOrderByIdAsc(lieferantenname.trim());
        return treffer.stream()
                .filter(l -> lieferantenname.trim().equals(l.getLieferantenname()))
                .findFirst()
                .or(() -> treffer.stream().findFirst());
    }

    @Query("select distinct l from Lieferanten l join l.artikelpreise ap join ap.artikel a")
    List<Lieferanten> findAllWithArtikel();

    /**
     * Alle Lieferanten samt Adressen – nur für den {@code LieferantEmailResolver}. Welcher Lieferant
     * hinter einer Adresse oder Domain steckt, entscheidet allein er (Lieferanten- und
     * Ansprechpartner-Adressen, Freemail-Regel); keine eigenen Adress-/Domain-Abfragen daneben.
     */
    @EntityGraph(attributePaths = "kundenEmails")
    @Query("select l from Lieferanten l")
    List<Lieferanten> findAllWithEmails();

    /** Namen aller aktiven Lieferanten für die Vorschläge beim Scannen; ohne Angabe gilt ein Lieferant als aktiv. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.LieferantName(l.id, l.lieferantenname, l.aliasName) "
            + "FROM Lieferanten l WHERE COALESCE(l.istAktiv, true) = true")
    List<LieferantName> findNamenAktiver();

    List<Lieferanten> findByIstAktivTrueOrderByLieferantennameAsc();

    /**
     * Freitextsuche ueber offiziellen Namen, zweiten Namen (Alias) und E-Mail-Adressen.
     */
    @Query("select distinct l from Lieferanten l left join l.kundenEmails e where lower(l.lieferantenname) like lower(concat('%', :query, '%')) or lower(coalesce(l.aliasName, '')) like lower(concat('%', :query, '%')) or lower(e) like lower(concat('%', :query, '%'))")
    List<Lieferanten> searchByNameOrEmail(@Param("query") String query);

    /** Lieferanten, denen selbst oder über einen Ansprechpartner eine der Adressen (kleingeschrieben) gehört. */
    @Query("SELECT l FROM Lieferanten l WHERE l.id IN (SELECT m.id FROM Lieferanten m JOIN m.kundenEmails e WHERE LOWER(e) IN :adressen) "
            + "OR l.id IN (SELECT a.lieferant.id FROM LieferantAnsprechpartner a WHERE LOWER(a.email) IN :adressen) ORDER BY l.id ASC")
    List<Lieferanten> findeZuAdressen(@Param("adressen") java.util.Collection<String> adressen);

    /**
     * E-Mail-Adressen mehrerer Lieferanten in einer Abfrage (Handy-Liste, kein Nachladen je Lieferant):
     * je Zeile {@code [lieferantId, email]}, nach Lieferant und je Lieferant in gespeicherter Reihenfolge
     * (erste = Haupt-E-Mail).
     */
    @Query("SELECT l.id, e FROM Lieferanten l JOIN l.kundenEmails e WHERE l.id IN :ids ORDER BY l.id ASC, INDEX(e) ASC")
    List<Object[]> findeEmailsFuerLieferanten(@Param("ids") java.util.Collection<Long> ids);

    /**
     * Schlanke Zeilen für das Rufnummern-Verzeichnis der Telefon-Zuordnung:
     * [id, lieferantenname, ort, telefon, mobiltelefon].
     */
    @Query("SELECT l.id, l.lieferantenname, l.ort, l.telefon, l.mobiltelefon FROM Lieferanten l "
            + "WHERE (l.telefon IS NOT NULL AND l.telefon <> '') OR (l.mobiltelefon IS NOT NULL AND l.mobiltelefon <> '')")
    List<Object[]> findeTelefonverzeichnis();

    /**
     * Aktive Lieferanten (ohne Angabe gilt als aktiv) für das FRITZ!Box-Telefonbuch, nur mit Nummer.
     * Je Zeile {@code [id, lieferantenname, telefon, mobiltelefon]}.
     */
    @Query("SELECT l.id, l.lieferantenname, l.telefon, l.mobiltelefon FROM Lieferanten l "
            + "WHERE (l.istAktiv IS NULL OR l.istAktiv = true) "
            + "AND ((l.telefon IS NOT NULL AND l.telefon <> '') OR (l.mobiltelefon IS NOT NULL AND l.mobiltelefon <> ''))")
    List<Object[]> findeFuerTelefonbuch();
}
