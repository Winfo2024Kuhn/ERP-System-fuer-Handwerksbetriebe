package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Projekt;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjektRepository extends JpaRepository<Projekt, Long>, JpaSpecificationExecutor<Projekt> {

        /**
         * Alle offenen Projekte mit Kunde in einer Abfrage – für die Projektliste der
         * Zeiterfassungs-App, die das Handy für die Arbeit ohne Netz komplett speichert.
         */
        @Query("SELECT p FROM Projekt p LEFT JOIN FETCH p.kundenId WHERE p.abgeschlossen = false ORDER BY p.id DESC")
        List<Projekt> findOffeneMitKunde();
        @Query("SELECT COUNT(p) FROM Projekt p JOIN p.projektProduktkategorien pk WHERE pk.produktkategorie.id = :kategorieId")
        long countByProduktkategorieId(@Param("kategorieId") Long produktkategorieId);

        @Query("SELECT pk.produktkategorie.id, COUNT(DISTINCT p.id) FROM Projekt p JOIN p.projektProduktkategorien pk GROUP BY pk.produktkategorie.id")
        List<Object[]> getProjectCountsGroupedByKategorie();

        @Query("SELECT pk.produktkategorie.id, p.id FROM Projekt p JOIN p.projektProduktkategorien pk")
        List<Object[]> getKategorieProjektPairs();

        @Query("SELECT p FROM Projekt p JOIN p.projektProduktkategorien pk WHERE pk.produktkategorie.id = :kategorieId")
        List<Projekt> findByProduktkategorieId(@Param("kategorieId") Long produktkategorieId);

        @Query("SELECT p FROM Projekt p JOIN p.projektProduktkategorien pk WHERE pk.produktkategorie.id = :kategorieId AND p.abschlussdatum BETWEEN :start AND :end")
        List<Projekt> findByProduktkategorieIdAndAbschlussdatumBetween(@Param("kategorieId") Long kategorieId,
                        @Param("start") LocalDate start, @Param("end") LocalDate end);

        @Query("""
                        SELECT DISTINCT p FROM Projekt p
                        LEFT JOIN p.kundenId k
                        LEFT JOIN k.kundenEmails e
                        LEFT JOIN p.kundenEmails pe
                        WHERE LOWER(p.bauvorhaben) LIKE LOWER(CONCAT('%', :query, '%'))
                           OR LOWER(k.name) LIKE LOWER(CONCAT('%', :query, '%'))
                           OR LOWER(k.kundennummer) LIKE LOWER(CONCAT('%', :query, '%'))
                           OR """ + AnsprechpartnerJpql.TRIFFT_QUERY + """
                           OR LOWER(k.telefon) LIKE LOWER(CONCAT('%', :query, '%'))
                           OR LOWER(k.mobiltelefon) LIKE LOWER(CONCAT('%', :query, '%'))
                           OR LOWER(k.ort) LIKE LOWER(CONCAT('%', :query, '%'))
                           OR LOWER(e) LIKE LOWER(CONCAT('%', :query, '%'))
                           OR LOWER(pe) LIKE LOWER(CONCAT('%', :query, '%'))
                        """)
        List<Projekt> searchByBauvorhabenOrKundeOrEmail(@Param("query") String query);

        @Query("SELECT DISTINCT p FROM Projekt p LEFT JOIN FETCH p.zeitbuchungen JOIN p.projektProduktkategorien pk WHERE pk.produktkategorie.id IN :kategorieIds AND p.abgeschlossen = true")
        List<Projekt> findByProduktkategorieIds(@Param("kategorieIds") List<Long> kategorieIds);

        @Query("SELECT DISTINCT p FROM Projekt p LEFT JOIN FETCH p.zeitbuchungen JOIN p.projektProduktkategorien pk WHERE pk.produktkategorie.id IN :kategorieIds AND p.abgeschlossen = true AND p.abschlussdatum BETWEEN :start AND :end")
        List<Projekt> findByProduktkategorieIdsAndAbschlussdatumBetween(@Param("kategorieIds") List<Long> kategorieIds,
                        @Param("start") LocalDate start, @Param("end") LocalDate end);

        List<Projekt> findAll(Specification<Projekt> spec, Sort sort);

        @EntityGraph(attributePaths = "zeitbuchungen")
        Optional<Projekt> findWithZeitenInProjektById(Long id);
        // Hier können später benutzerdefinierte Abfragen hinzugefügt werden,
        // z.B. um Projekte nach einer Produktkategorie zu finden.

        @Query("SELECT p.id as id, k.id as kundenIdValue, k.kundenEmails as kundenEmails FROM Projekt p LEFT JOIN p.kundenId k")
        List<IdEmailOnly> findIdsAndKundenEmails();

        @Query("SELECT DISTINCT p FROM Projekt p LEFT JOIN FETCH p.kundenId k LEFT JOIN FETCH k.kundenEmails")
        List<Projekt> findAllWithKundenEmails();

        List<Projekt> findByKundenId_Id(Long kundenId);

        /** Schlanke Zeile fürs Anruf-Fenster – ohne die EAGER-Felder des ganzen Projekts. */
        interface AnrufUeberblickZeile {
                Long getId();
                String getBauvorhaben();
                String getAuftragsnummer();
                String getOrt();
                boolean isAbgeschlossen();
        }

        /** Projekte eines Kunden fürs Anruf-Fenster: offene zuerst, dann die neuesten. */
        @Query("SELECT p.id AS id, p.bauvorhaben AS bauvorhaben, p.auftragsnummer AS auftragsnummer, p.ort AS ort, "
                        + "p.abgeschlossen AS abgeschlossen FROM Projekt p WHERE p.kundenId.id = :kundeId "
                        + "ORDER BY p.abgeschlossen ASC, p.anlegedatum DESC NULLS LAST, p.id DESC")
        List<AnrufUeberblickZeile> findAnrufUeberblick(@Param("kundeId") Long kundeId, Pageable seite);

        long countByKundenId_Id(Long kundenId);

        @Query("""
                SELECT CASE WHEN COUNT(vorherigesProjekt) > 0 THEN true ELSE false END
                FROM Projekt vorherigesProjekt
                WHERE vorherigesProjekt.kundenId.id = :kundenId
                  AND (vorherigesProjekt.anlegedatum < :anlegedatum
                    OR (vorherigesProjekt.anlegedatum = :anlegedatum AND vorherigesProjekt.id < :projektId))
                """)
        boolean existsVorherigesProjektFuerKunde(@Param("kundenId") Long kundenId,
                                                 @Param("anlegedatum") LocalDate anlegedatum,
                                                 @Param("projektId") Long projektId);

        /**
         * Wie {@link #existsVorherigesProjektFuerKunde}, aber für eine ganze Liste auf
         * einmal: liefert die IDs der übergebenen Projekte, für deren Kunden es ein
         * früheres Projekt gibt (= Folgeauftrag). Spart eine Abfrage pro Zeile in der
         * Projektliste.
         */
        @Query("""
                SELECT p.id
                FROM Projekt p
                WHERE p.id IN :projektIds
                  AND EXISTS (
                        SELECT 1 FROM Projekt vorherigesProjekt
                        WHERE vorherigesProjekt.kundenId.id = p.kundenId.id
                          AND (vorherigesProjekt.anlegedatum < p.anlegedatum
                            OR (vorherigesProjekt.anlegedatum = p.anlegedatum
                                AND vorherigesProjekt.id < p.id))
                  )
                """)
        List<Long> findIdsMitVorherigemProjektFuerKunde(@Param("projektIds") List<Long> projektIds);

        @Query("SELECT p FROM Projekt p LEFT JOIN FETCH p.kundenId WHERE p.abgeschlossen = false ORDER BY p.anlegedatum DESC")
        List<Projekt> findByAbgeschlossenFalseOrderByAnlegedatumDesc();

        /**
         * IDs aller Projekte, bei denen noch kein Auftragspreis hinterlegt ist.
         * Dient dem einmaligen Nachtragen der Preise aus den Dokumenten – Projekte
         * mit vorhandenem Preis bleiben unangetastet.
         */
        @Query("SELECT p.id FROM Projekt p WHERE p.bruttoPreis IS NULL OR p.bruttoPreis = 0")
        List<Long> findIdsOhneBruttoPreis();

        long countByAnlegedatumBetween(LocalDate start, LocalDate ende);

        /** Alle Jahre, in denen Projekte angelegt wurden – für den Jahresfilter der Projektsuche. */
        @Query("""
                        SELECT DISTINCT YEAR(p.anlegedatum)
                        FROM Projekt p
                        WHERE p.anlegedatum IS NOT NULL
                        ORDER BY YEAR(p.anlegedatum) DESC
                        """)
        List<Integer> findDistinctAnlegedatumJahre();

        interface IdEmailOnly {
                Long getId();

                Long getKundenIdValue();

                List<String> getKundenEmails();
        }

        /**
         * Findet die höchste Auftragsnummer, die mit einem bestimmten Präfix beginnt.
         * Beispiel: Präfix "2024/12/" findet alle Auftragsnummern wie "2024/12/00001",
         * "2024/12/00002" etc.
         */
        @Query("SELECT p.auftragsnummer FROM Projekt p WHERE p.auftragsnummer LIKE CONCAT(:prefix, '%') ORDER BY p.auftragsnummer DESC")
        List<String> findAuftragsnummernByPrefix(@Param("prefix") String prefix);

        /**
         * Liefert alle Auftragsnummern eines bestimmten Kunden, deren Präfix dem Jahres-Präfix
         * entspricht (z.B. "2026/"). Wird für die kundenspezifische Auftragsnummern-Vergabe
         * bei Anfrage→Projekt-Konvertierung verwendet.
         *
         * <p>Absteigend sortiert, damit die Slot-Ermittlung deterministisch ist: hat ein Kunde
         * im selben Jahr mehrere Nummern (z.B. durch eine manuell abweichend vergebene Nummer),
         * gewinnt immer die höchste — ohne {@code ORDER BY} wäre die Reihenfolge DB-abhängig
         * und der Kunden-Slot damit zufällig.
         *
         * <p>Die Sortierung ist lexikografisch. Das liefert nur deshalb dieselbe Reihenfolge wie
         * eine numerische Sortierung, weil alle Auftragsnummern gleich lang und mit Nullen
         * aufgefüllt sind ({@code YYYY/MM/NNNCC}).
         */
        @Query("SELECT p.auftragsnummer FROM Projekt p WHERE p.kundenId.id = :kundeId AND p.auftragsnummer LIKE CONCAT(:jahrPrefix, '%') ORDER BY p.auftragsnummer DESC")
        List<String> findAuftragsnummernByKundeAndYearPrefix(@Param("kundeId") Long kundeId,
                        @Param("jahrPrefix") String jahrPrefix);

        /**
         * Liefert alle Auftragsnummern eines Jahres (Präfix z.B. "2026/").
         * Wird benötigt, um beim Anlegen eines neuen Kunden-Slots im Jahr den
         * nächsten freien NNN-Wert zu bestimmen.
         */
        @Query("SELECT p.auftragsnummer FROM Projekt p WHERE p.auftragsnummer LIKE CONCAT(:jahrPrefix, '%')")
        List<String> findAuftragsnummernByYearPrefix(@Param("jahrPrefix") String jahrPrefix);

        /**
         * Prüft ob eine Auftragsnummer bereits existiert.
         */
        boolean existsByAuftragsnummer(String auftragsnummer);

        /**
         * Prüft ob eine Auftragsnummer bereits von einem anderen Projekt verwendet
         * wird.
         */
        @Query("SELECT COUNT(p) > 0 FROM Projekt p WHERE p.auftragsnummer = :auftragsnummer AND p.id != :projektId")
        boolean existsByAuftragsnummerAndIdNot(@Param("auftragsnummer") String auftragsnummer,
                        @Param("projektId") Long projektId);

        Optional<Projekt> findByBauvorhaben(String bauvorhaben);

        /**
         * Findet Projekte, deren Adresse (projekt_kunden_emails), Kunde (kunden_emails) oder Ansprechpartner des
         * Kunden (kunde_ansprechpartner) genau diese E-Mail hat.
         */
        @NativeQuery("""
                        SELECT DISTINCT p.* FROM projekt p
                        LEFT JOIN kunde k ON p.kunden_id = k.id
                        WHERE EXISTS (SELECT 1 FROM kunden_emails ke WHERE ke.kunden_id = k.id AND lower(ke.email) = lower(:email))
                           OR EXISTS (SELECT 1 FROM kunde_ansprechpartner ka WHERE ka.kunde_id = k.id AND lower(ka.email) = lower(:email))
                           OR EXISTS (SELECT 1 FROM projekt_kunden_emails pke WHERE pke.projekt_id = p.id AND lower(pke.email) = lower(:email))
                        """)
        List<Projekt> findByKundenEmail(@Param("email") String email);

        /**
         * Schlanke Projektion für schnelle Dropdown-Suche.
         * Lädt nur id, bauvorhaben, auftragsnummer und kunde - keine E-Mails oder Kilogramm.
         */
        interface ProjektSimple {
                Long getId();
                String getBauvorhaben();
                String getAuftragsnummer();
                String getKunde();
                boolean isAbgeschlossen();
        }

        /**
         * Schnelle Projektsuche für Dropdowns. Gibt nur die wichtigsten Felder zurück.
         */
        @Query("""
                        SELECT p.id as id, p.bauvorhaben as bauvorhaben, p.auftragsnummer as auftragsnummer, k.name as kunde, p.abgeschlossen as abgeschlossen
                        FROM Projekt p LEFT JOIN p.kundenId k
                        WHERE (:query IS NULL OR :query = ''
                           OR LOWER(p.bauvorhaben) LIKE LOWER(CONCAT('%', :query, '%'))
                           OR LOWER(k.name) LIKE LOWER(CONCAT('%', :query, '%'))
                           OR LOWER(k.kundennummer) LIKE LOWER(CONCAT('%', :query, '%'))
                           OR """ + AnsprechpartnerJpql.TRIFFT_QUERY + """
                           OR LOWER(p.auftragsnummer) LIKE LOWER(CONCAT('%', :query, '%')))
                        ORDER BY p.anlegedatum DESC
                        """)
        List<ProjektSimple> findSimpleByQuery(@Param("query") String query,
                        org.springframework.data.domain.Pageable pageable);
}
