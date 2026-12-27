package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnfrageRepository extends JpaRepository<Anfrage, Long> {

     /**
      * JPQL-Bedingung „Anfrage {@code a} wartet noch auf eine Antwort“: nicht in ein Projekt umgewandelt, nicht
      * abgeschlossen, und weder eine eigene E-Mail (die automatische Eingangsbestätigung und unzustellbare Mails
      * zählen nicht) noch ein verschicktes Dokument ging an den Kunden. Eine Quelle für die Glocke
      * ({@link #findUnbeantworteteFunnelAnfragen}) und das automatische Erledigen der Rückmelde-Termine
      * ({@code KalenderEintragRepository.erledigeBeantworteteFristen}).
      *
      * <p>Nur Konstante: wird ausschließlich mit festen JPQL-Texten verkettet, nie mit Eingaben.
      */
     String UNBEANTWORTET = """
               a.projekt IS NULL
                 AND a.abgeschlossen = false
                 AND NOT EXISTS (
                     SELECT 1 FROM Email e
                     WHERE e.anfrage = a
                       AND e.direction = org.example.kalkulationsprogramm.domain.EmailDirection.OUT
                       AND e.automatischeBestaetigung = false
                       AND e.zustellStatus <> org.example.kalkulationsprogramm.domain.ZustellStatus.UNZUSTELLBAR)
                 AND NOT EXISTS (
                     SELECT 1 FROM AusgangsGeschaeftsDokument d
                     WHERE d.anfrage = a
                       AND d.versandDatum IS NOT NULL)
               """;

     /** Schlanke Zeile fürs Anruf-Fenster – ohne die EAGER-Felder der ganzen Anfrage. */
     interface AnrufUeberblickZeile {
          Long getId();
          String getBauvorhaben();
          String getProjektOrt();
          boolean isAbgeschlossen();
     }

     /** Anfragen eines Kunden fürs Anruf-Fenster: offene zuerst, dann die neuesten. */
     @Query("SELECT a.id AS id, a.bauvorhaben AS bauvorhaben, a.projektOrt AS projektOrt, a.abgeschlossen AS abgeschlossen "
               + "FROM Anfrage a WHERE a.kunde.id = :kundeId "
               + "ORDER BY a.abgeschlossen ASC, a.anlegedatum DESC NULLS LAST, a.id DESC")
     List<AnrufUeberblickZeile> findAnrufUeberblick(@Param("kundeId") Long kundeId, Pageable seite);

     @Query("SELECT COUNT(a) FROM Anfrage a WHERE a.kunde.id = :kundeId")
     long countByKundeId(@Param("kundeId") Long kundeId);

     @Query("SELECT DISTINCT a FROM Anfrage a LEFT JOIN FETCH a.kunde k LEFT JOIN FETCH k.kundenEmails WHERE a.projekt.id IN :ids")
     List<Anfrage> findByProjektIdIn(List<Long> ids);

     @Query("SELECT DISTINCT a FROM Anfrage a LEFT JOIN FETCH a.kunde k LEFT JOIN FETCH k.kundenEmails WHERE a.kunde.id = :kundeId")
     List<Anfrage> findByKundeId(@org.springframework.data.repository.query.Param("kundeId") Long kundeId);

     @Query("SELECT DISTINCT a FROM Anfrage a LEFT JOIN FETCH a.kunde k LEFT JOIN FETCH k.kundenEmails WHERE LOWER(k.kundennummer) = LOWER(:kundennummer)")
     List<Anfrage> findByKunde_KundennummerIgnoreCase(@org.springframework.data.repository.query.Param("kundennummer") String kundennummer);

     @Query("select a.projekt.id, g.dokumentid from Anfrage a join a.dokumente g where a.projekt.id in :ids and g.geschaeftsdokumentart = 'Anfrage'")
     List<Object[]> findDokumentIdsByProjektIds(List<Long> ids);

     @Query("SELECT DISTINCT a FROM Anfrage a LEFT JOIN FETCH a.kunde k LEFT JOIN FETCH k.kundenEmails")
     List<Anfrage> findAllWithKundenEmails();

     @Query("""
               SELECT DISTINCT a FROM Anfrage a
               LEFT JOIN FETCH a.kunde k
               LEFT JOIN k.kundenEmails e
               WHERE (
                      :kundenname IS NULL OR
                      LOWER(k.name) LIKE CONCAT('%', LOWER(:kundenname), '%') OR
                      LOWER(k.kundennummer) LIKE CONCAT('%', LOWER(:kundenname), '%') OR
                      """ + AnsprechpartnerJpql.TRIFFT_KUNDENNAME + """
                      OR
                      LOWER(k.telefon) LIKE CONCAT('%', LOWER(:kundenname), '%') OR
                      LOWER(k.mobiltelefon) LIKE CONCAT('%', LOWER(:kundenname), '%') OR
                      LOWER(k.ort) LIKE CONCAT('%', LOWER(:kundenname), '%') OR
                      LOWER(e) LIKE CONCAT('%', LOWER(:kundenname), '%')
                 )
                 AND (
                      :bauvorhaben IS NULL OR
                      LOWER(a.bauvorhaben) LIKE CONCAT('%', LOWER(:bauvorhaben), '%')
                 )
                 AND (CAST(:startDate AS LocalDate) IS NULL OR a.anlegedatum >= :startDate)
                 AND (CAST(:endDate AS LocalDate) IS NULL OR a.anlegedatum <= :endDate)
                 AND (
                      :anfragesnummer IS NULL OR EXISTS (
                          SELECT d FROM AusgangsGeschaeftsDokument d
                          WHERE d.anfrage = a
                            AND d.typ = 'ANFRAGE'
                            AND LOWER(d.dokumentNummer) LIKE LOWER(CONCAT('%', :anfragesnummer, '%'))
                      )
                 )
               """)
     List<Anfrage> search(String kundenname,
               String bauvorhaben,
               java.time.LocalDate startDate,
               java.time.LocalDate endDate,
               String anfragesnummer);

     long countByAnlegedatumBetween(LocalDate startDatum, LocalDate endDatum);

     @Query("""
               SELECT DISTINCT YEAR(a.anlegedatum)
               FROM Anfrage a
               WHERE a.anlegedatum IS NOT NULL
               ORDER BY YEAR(a.anlegedatum) DESC
               """)
     List<Integer> findDistinctAnlegedatumJahre();

     /**
      * Findet Anfragen, deren Adresse (anfrage_kunden_emails), Kunde (kunden_emails) oder Ansprechpartner des
      * Kunden (kunde_ansprechpartner) genau diese E-Mail hat.
      */
     @NativeQuery("""
               SELECT DISTINCT a.* FROM anfrage a
               LEFT JOIN kunde k ON a.kunde_id = k.id
               WHERE EXISTS (SELECT 1 FROM anfrage_kunden_emails ake WHERE ake.anfrage_id = a.id AND lower(ake.email) = lower(:email))
                  OR EXISTS (SELECT 1 FROM kunden_emails ke WHERE ke.kunden_id = k.id AND lower(ke.email) = lower(:email))
                  OR EXISTS (SELECT 1 FROM kunde_ansprechpartner ka WHERE ka.kunde_id = k.id AND lower(ka.email) = lower(:email))
               """)
     List<Anfrage> findByKundenEmail(@org.springframework.data.repository.query.Param("email") String email);

     /**
      * Findet alle Anfragen aus dem Webseiten-Funnel (Notiz vom System-Mitarbeiter mit dem
      * gegebenen Login-Token), die noch auf eine Antwort warten: nicht in ein Projekt
      * umgewandelt, nicht abgeschlossen, und es ging weder eine eigene E-Mail (die
      * automatische Eingangsbestätigung zählt nicht) noch ein Dokument an den Kunden raus.
      * Eine als unzustellbar zurückgekommene Mail ist keine Antwort – der Kunde hat sie nie
      * bekommen. Eine verschickte Mail im Papierkorb zählt dagegen weiter: Sie ging ja raus.
      * Sortiert nach Anfrage-Anlagezeit absteigend, damit in der Glocke die neueste
      * Anfrage zuerst erscheint.
      */
     @Query("""
               SELECT DISTINCT a FROM Anfrage a
               LEFT JOIN FETCH a.kunde k
               JOIN a.notizen n
               JOIN n.mitarbeiter m
               WHERE m.systemKennung = :kennung
               """ + " AND " + UNBEANTWORTET + """
               ORDER BY a.createdAt DESC
               """)
     List<Anfrage> findUnbeantworteteFunnelAnfragen(@org.springframework.data.repository.query.Param("kennung") String systemKennung);

     /**
      * IDs aller Anfragen, die über den Webseiten-Funnel hereingekommen sind –
      * unabhängig davon, ob sie noch offen sind. Erkennungsmerkmal ist wie bei
      * {@link #findUnbeantworteteFunnelAnfragen} die Notiz des System-Mitarbeiters.
      */
     @Query("""
               SELECT DISTINCT a.id FROM Anfrage a
               JOIN a.notizen n
               JOIN n.mitarbeiter m
               WHERE m.systemKennung = :kennung
               """)
     List<Long> findFunnelAnfrageIds(@org.springframework.data.repository.query.Param("kennung") String systemKennung);

     @Query("""
               SELECT DISTINCT a FROM Anfrage a
               LEFT JOIN FETCH a.kunde k
               LEFT JOIN k.kundenEmails e
               LEFT JOIN a.kundenEmails ae
               WHERE LOWER(a.bauvorhaben) LIKE LOWER(CONCAT('%', :query, '%'))
                  OR LOWER(a.anfragenummer) LIKE LOWER(CONCAT('%', :query, '%'))
                  OR LOWER(k.name) LIKE LOWER(CONCAT('%', :query, '%'))
                  OR LOWER(k.kundennummer) LIKE LOWER(CONCAT('%', :query, '%'))
                  OR """ + AnsprechpartnerJpql.TRIFFT_QUERY + """
                  OR LOWER(k.telefon) LIKE LOWER(CONCAT('%', :query, '%'))
                  OR LOWER(k.mobiltelefon) LIKE LOWER(CONCAT('%', :query, '%'))
                  OR LOWER(k.ort) LIKE LOWER(CONCAT('%', :query, '%'))
                  OR LOWER(e) LIKE LOWER(CONCAT('%', :query, '%'))
                  OR LOWER(ae) LIKE LOWER(CONCAT('%', :query, '%'))
               """)
     List<Anfrage> searchByBauvorhabenOrKundeOrEmail(
               @org.springframework.data.repository.query.Param("query") String query);

     boolean existsByAnfragenummer(String anfragenummer);
}
