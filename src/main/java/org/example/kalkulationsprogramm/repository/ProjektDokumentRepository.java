package org.example.kalkulationsprogramm.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.example.kalkulationsprogramm.domain.ProjektDokument;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.util.Rechnungsnummern;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjektDokumentRepository extends JpaRepository<ProjektDokument, Long> {
  List<ProjektDokument> findByProjektId(Long projektId);

  /**
   * Serialisiert Zahlungen derselben Rechnung bis zum Commit der Buchung.
   * Der konkrete Untertyp lädt die bezahlte Rechnungszeile über einen INNER JOIN.
   * Beim polymorphen Basis-Lookup mit LEFT JOIN kann die Childzeile trotz
   * Lock-Wartezeit noch den alten Zahlungsstatus liefern (H2-Regressionstest).
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT g FROM ProjektGeschaeftsdokument g WHERE g.id = :id")
  Optional<ProjektGeschaeftsdokument> findGeschaeftsdokumentByIdForUpdate(@Param("id") Long id);

  @Query("SELECT g FROM ProjektGeschaeftsdokument g")
  List<ProjektGeschaeftsdokument> findAllGeschaeftsdokumente();

  /** Geschäftsdokumente (Rechnungen, Mahnungen …) dieser Projekte – für die Aufbewahrungsfrist. */
  @Query("SELECT g FROM ProjektGeschaeftsdokument g WHERE g.projekt.id IN :projektIds")
  List<ProjektGeschaeftsdokument> findGeschaeftsdokumenteByProjektIdIn(@Param("projektIds") List<Long> projektIds);

  @Query("""
      SELECT g FROM ProjektGeschaeftsdokument g
      WHERE g.bezahlt = false
        AND (
              LOWER(g.geschaeftsdokumentart) LIKE '%rechnung%'
           OR LOWER(g.geschaeftsdokumentart) LIKE '%mahn%'
           OR LOWER(g.geschaeftsdokumentart) LIKE '%erinnerung%'
        )
      """)
  List<ProjektGeschaeftsdokument> findOffeneGeschaeftsdokumente();

  /**
   * Bezahlte Kundenrechnungen ab {@code seit} (Offene Posten, „Bezahlte anzeigen“).
   * Ohne Mahnungen und ohne stornierte Rechnungen – die gelten bei der Stornierung
   * als bezahlt und dürfen nicht wieder geöffnet werden.
   */
  @Query("""
      SELECT g FROM ProjektGeschaeftsdokument g
      WHERE g.bezahlt = true
        AND LOWER(g.geschaeftsdokumentart) LIKE '%rechnung%'
        AND g.rechnungsdatum >= :seit
        AND NOT EXISTS (
              SELECT a.id FROM AusgangsGeschaeftsDokument a
              WHERE a.dokumentNummer = g.dokumentid AND a.storniert = true
        )
      ORDER BY g.rechnungsdatum DESC NULLS LAST
      """)
  List<ProjektGeschaeftsdokument> findBezahlteRechnungenSeit(@Param("seit") java.time.LocalDate seit);

  /** Wurde die Rechnung mit dieser Nummer storniert? */
  @Query("""
      SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END FROM AusgangsGeschaeftsDokument a
      WHERE a.dokumentNummer = :dokumentNummer AND a.storniert = true
      """)
  boolean istStorniert(@Param("dokumentNummer") String dokumentNummer);

  /**
   * Wie {@link #findOffeneGeschaeftsdokumente()}, aber mit JOIN FETCH auf
   * alle Beziehungen, die der taegliche Auto-Mahn-Lauf braucht (mahnungen,
   * projekt, kunde). Der Scheduler-Thread arbeitet ohne Transaktion und ohne
   * Open-Session-in-View auf detached Entities — ohne die Fetches fliegt beim
   * ersten Zugriff auf {@code g.mahnungen} eine LazyInitializationException
   * und es wird nie eine Mahnung erzeugt.
   */
  @Query("""
      SELECT DISTINCT g FROM ProjektGeschaeftsdokument g
      LEFT JOIN FETCH g.mahnungen
      LEFT JOIN FETCH g.projekt p
      LEFT JOIN FETCH p.kundenId
      WHERE g.bezahlt = false
        AND (
              LOWER(g.geschaeftsdokumentart) LIKE '%rechnung%'
           OR LOWER(g.geschaeftsdokumentart) LIKE '%mahn%'
           OR LOWER(g.geschaeftsdokumentart) LIKE '%erinnerung%'
        )
      """)
  List<ProjektGeschaeftsdokument> findOffeneGeschaeftsdokumenteFuerMahnlauf();

  @Query("SELECT g FROM ProjektGeschaeftsdokument g WHERE g.projekt.id = :projektId AND g.geschaeftsdokumentart = 'Rechnung'")
  List<ProjektGeschaeftsdokument> findRechnungenByProjektId(@Param("projektId") Long projektId);

  /**
   * Liefert alle Mahn-Dokumente eines Projekts (Zahlungserinnerung, 1./2. Mahnung).
   * Mahnungen leben weiterhin ausschließlich in {@code ProjektGeschaeftsdokument},
   * werden aber im AusgangsGeschaeftsDokument-Tab als virtuelle Children der
   * zugehörigen Rechnung sichtbar gemacht.
   */
  @Query("""
      SELECT g FROM ProjektGeschaeftsdokument g
      WHERE g.projekt.id = :projektId
        AND g.mahnstufe IS NOT NULL
      """)
  List<ProjektGeschaeftsdokument> findMahnungenByProjektId(@Param("projektId") Long projektId);

  @Query("select g.projekt.id, g.dokumentid from ProjektGeschaeftsdokument g where g.projekt.id in :ids")
  List<Object[]> findDokumentIdsByProjektIds(List<Long> ids);

  /**
   * Liefert für eine Liste von Projekt-IDs ein Mapping
   * [ProjektGeschaeftsdokument.id, Projekt.id], damit der DokumentFreigabeService
   * den jüngsten Freigabe-Status pro Projekt finden kann.
   */
  @Query("SELECT g.id, g.projekt.id FROM ProjektGeschaeftsdokument g WHERE g.projekt.id IN :projektIds")
  List<Object[]> findGeschaeftsdokumentIdMappingByProjektIds(@Param("projektIds") List<Long> projektIds);

  /**
   * Ist die Rechnungsnummer schon erfasst, egal ob mit oder ohne Typ-Kürzel und in welcher
   * Groß-/Kleinschreibung? {@code schreibweisen} immer aus {@code util.Rechnungsnummern.schreibweisen}
   * (klein geschrieben). Verhindert, dass „2025/03/00012“ neben „RE-2025/03/00012“ ein
   * zweites Mal angelegt wird (Issue #503). Leere Liste oder {@code null} (leere Nummer) ergibt
   * {@code false}, ohne die Datenbank zu fragen – ein leeres {@code IN ()} lehnt PostgreSQL ab.
   */
  default boolean existsRechnungsnummer(java.util.Collection<String> schreibweisen) {
    return schreibweisen != null && !schreibweisen.isEmpty()
        && existsRechnungsnummerInSchreibweisen(schreibweisen);
  }

  /**
   * Hat die eigene Rechnung {@code nummer} schon einen Offenen Posten? Der Betrieb wählt Kürzel frei
   * oder lässt sie weg, „2026/12/00007“ und „TR-2026/12/00007“ können darum zwei Forderungen sein und
   * dürfen sich nie verdrängen (Issue #519). Deshalb zählt:
   * <ul>
   *   <li>die exakt gleiche Nummer immer,</li>
   *   <li>dieselbe Nummer in anderer Groß-/Kleinschreibung nur, wenn dahinter kein eigenes Dokument steht,</li>
   *   <li>dieselbe Zahl ohne oder mit anderem Kürzel (von Hand erfasst, Issue #503) nur, wenn außerdem
   *       keine andere eigene Rechnung diese Zahl trägt – sonst ist offen, zu welcher der Eintrag gehört.</li>
   * </ul>
   *
   * @param schreibweisen aus {@code util.Rechnungsnummern.schreibweisen} zu derselben Nummer
   */
  default boolean istEigeneRechnungSchonErfasst(String nummer, java.util.Collection<String> schreibweisen) {
    return nummer != null && schreibweisen != null && !schreibweisen.isEmpty()
        && existsEigeneRechnungInSchreibweisen(nummer, schreibweisen, Rechnungsnummern.ohneTypKuerzel(nummer),
            Rechnungsnummern.mitGleicherZahl(nummer));
  }

  /** Nur über {@link #istEigeneRechnungSchonErfasst(String, java.util.Collection)} aufrufen (Leer-Prüfung). */
  @Query("""
      SELECT CASE WHEN COUNT(g) > 0 THEN true ELSE false END FROM ProjektGeschaeftsdokument g
      WHERE g.dokumentid = :nummer
         OR (LOWER(g.dokumentid) IN :schreibweisen
             AND NOT EXISTS (SELECT 1 FROM AusgangsGeschaeftsDokument d WHERE d.dokumentNummer = g.dokumentid)
             AND (LOWER(g.dokumentid) = LOWER(:nummer)
                  OR NOT EXISTS (SELECT 1 FROM AusgangsGeschaeftsDokument a
                      WHERE a.dokumentNummer <> :nummer
                        AND a.typ IN (
                              org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.RECHNUNG,
                              org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG,
                              org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG,
                              org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG)
                        AND (a.nummerBasis = :zahl OR LOWER(a.dokumentNummer) IN :gleicheZahl))))
      """)
  boolean existsEigeneRechnungInSchreibweisen(@Param("nummer") String nummer,
      @Param("schreibweisen") java.util.Collection<String> schreibweisen, @Param("zahl") String zahl,
      @Param("gleicheZahl") java.util.Collection<String> gleicheZahl);

  /** Nur über {@link #existsRechnungsnummer(java.util.Collection)} aufrufen (Leer-Prüfung). */
  @Query("SELECT CASE WHEN COUNT(g) > 0 THEN true ELSE false END FROM ProjektGeschaeftsdokument g "
      + "WHERE LOWER(g.dokumentid) IN :schreibweisen")
  boolean existsRechnungsnummerInSchreibweisen(@Param("schreibweisen") java.util.Collection<String> schreibweisen);

  /**
   * Offene-Posten-Eintraege zu einer Dokumentnummer. Der Eintrag traegt eine eigene
   * Kopie des Bruttobetrags, die bei einer Betragskorrektur am Ausgangsdokument
   * nachgezogen werden muss.
   */
  @Query("SELECT g FROM ProjektGeschaeftsdokument g WHERE g.dokumentid = :dokumentid")
  List<ProjektGeschaeftsdokument> findGeschaeftsdokumenteByDokumentid(@Param("dokumentid") String dokumentid);

  @Query("SELECT g FROM ProjektGeschaeftsdokument g WHERE g.dokumentid IN :nummern ORDER BY g.id")
  List<ProjektGeschaeftsdokument> findGeschaeftsdokumenteByDokumentidIn(@Param("nummern") List<String> nummern);

  /**
   * Prüft ob es noch unbezahlte Rechnungen für ein Projekt gibt.
   *
   * <p>Mahnungen, die an einer Rechnung hängen, zählen nicht extra: Sie wiederholen
   * nur deren Forderung und haben im Offene-Posten-Center keinen eigenen
   * Bezahlt-Haken. Ist die Rechnung abgehakt, ist auch ihre Mahnung erledigt.</p>
   */
  @Query("""
      SELECT CASE WHEN COUNT(g) > 0 THEN true ELSE false END
      FROM ProjektGeschaeftsdokument g
      WHERE g.projekt.id = :projektId
        AND g.bezahlt = false
        AND g.referenzDokument IS NULL
        AND (
              LOWER(g.geschaeftsdokumentart) LIKE '%rechnung%'
           OR LOWER(g.geschaeftsdokumentart) LIKE '%mahn%'
           OR LOWER(g.geschaeftsdokumentart) LIKE '%erinnerung%'
        )
      """)
  boolean existsOffenePostenByProjektId(@Param("projektId") Long projektId);

  /**
   * Summe der Brutto-Beträge aller als bezahlt markierten Rechnungen eines Projekts
   * (Mahnungen/Zahlungserinnerungen ausgenommen). Dient der Prüfung, ob die komplette
   * Auftragssumme beglichen wurde, bevor ein Projekt als abgeschlossen gilt – ein
   * bezahlter Abschlag allein reicht nicht.
   */
  @Query("""
      SELECT COALESCE(SUM(g.bruttoBetrag), 0)
      FROM ProjektGeschaeftsdokument g
      WHERE g.projekt.id = :projektId
        AND g.bezahlt = true
        AND g.mahnstufe IS NULL
        AND LOWER(g.geschaeftsdokumentart) LIKE '%rechnung%'
      """)
  java.math.BigDecimal sumBezahlteRechnungenByProjektId(@Param("projektId") Long projektId);

  /**
   * Alle Rechnungen eines Projekts, die in den Auftragspreis einfließen dürfen –
   * unabhängig davon, ob sie im Programm erzeugt oder von Hand nacherfasst wurden.
   * Mahnungen und Zahlungserinnerungen sind ausgenommen, weil sie denselben Betrag
   * nur wiederholen.
   */
  @Query("""
      SELECT g FROM ProjektGeschaeftsdokument g
      WHERE g.projekt.id = :projektId
        AND g.mahnstufe IS NULL
        AND LOWER(g.geschaeftsdokumentart) LIKE '%rechnung%'
      """)
  List<ProjektGeschaeftsdokument> findRechnungenFuerPreisberechnung(@Param("projektId") Long projektId);

  /**
   * Alle derzeit nicht bezahlten Kundenrechnungen in einer Abfrage (Erfolgsanalyse): ohne
   * Mahnungen (sie wiederholen nur die Forderung) und ohne stornierte Rechnungen; je Rechnung
   * zählt der Betrag abzüglich Gutschriften, nie unter 0.
   */
  @Query("""
      SELECT new org.example.kalkulationsprogramm.dto.erfolgsanalyse.OffeneKundenrechnungenDto(
               COUNT(g),
               COALESCE(SUM(CASE WHEN COALESCE(g.bruttoBetrag, 0) - COALESCE(g.gutgeschrieben, 0) > 0
                                 THEN COALESCE(g.bruttoBetrag, 0) - COALESCE(g.gutgeschrieben, 0)
                                 ELSE 0 END), 0))
      FROM ProjektGeschaeftsdokument g
      WHERE g.bezahlt = false
        AND g.mahnstufe IS NULL
        AND LOWER(g.geschaeftsdokumentart) LIKE '%rechnung%'
        AND NOT EXISTS (
              SELECT a.id FROM AusgangsGeschaeftsDokument a
              WHERE a.dokumentNummer = g.dokumentid AND a.storniert = true
        )
      """)
  org.example.kalkulationsprogramm.dto.erfolgsanalyse.OffeneKundenrechnungenDto offeneKundenrechnungen();

  Optional<ProjektDokument> findByGespeicherterDateiname(String gespeicherterDateiname);

  Optional<ProjektDokument> findByGespeicherterDateinameIgnoreCase(String gespeicherterDateiname);

  /** Gibt es überhaupt ein Dokument? Hört beim ersten Treffer auf. */
  boolean existsByIdIsNotNull();

  Optional<ProjektDokument> findByOriginalDateinameIgnoreCase(String originalDateiname);
}
