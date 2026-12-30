package org.example.kalkulationsprogramm.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailProcessingStatus;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface EmailRepository extends JpaRepository<Email, Long> {

  // ═══════════════════════════════════════════════════════════════
  // SUCHE
  // ═══════════════════════════════════════════════════════════════

  Optional<Email> findByMessageId(String messageId);

  boolean existsByMessageId(String messageId);

  List<Email> findByDirection(EmailDirection direction);

  List<Email> findByDirectionOrderBySentAtDesc(EmailDirection direction);

  List<Email> findBySenderDomain(String senderDomain);

  List<Email> findByFromAddressIgnoreCase(String fromAddress);

  // ═══════════════════════════════════════════════════════════════
  // ZUORDNUNG
  // ═══════════════════════════════════════════════════════════════

  @Query("SELECT DISTINCT e FROM Email e LEFT JOIN FETCH e.attachments WHERE e.projekt = :projekt ORDER BY e.sentAt DESC")
  List<Email> findByProjektOrderBySentAtDesc(@Param("projekt") Projekt projekt);

  List<Email> findByAnfrageOrderBySentAtDesc(Anfrage anfrage);

  // ID-based methods for better performance/flexibility
  List<Email> findByLieferantIdOrderBySentAtDesc(Long lieferantId);

  /**
   * Findet alle Emails eines Lieferanten mit vorgeladenen Attachments.
   * Wichtig für asynchrone Kontexte (z.B. EmailBackfillEventListener) um
   * LazyInitializationException zu vermeiden.
   */
  @Query("SELECT DISTINCT e FROM Email e LEFT JOIN FETCH e.attachments WHERE e.lieferant.id = :lieferantId ORDER BY e.sentAt DESC")
  List<Email> findByLieferantIdWithAttachments(@Param("lieferantId") Long lieferantId);

  long countByLieferantId(Long lieferantId);

  Optional<Email> findFirstByLieferantIdOrderBySentAtDesc(Long lieferantId);

  List<Email> findByZuordnungTypOrderBySentAtDesc(EmailZuordnungTyp typ);

  /**
   * Findet alle unzugeordneten Emails von BEKANNTEN Kunden
   * (deren Absender-Adresse EXAKT in kunden_emails, kunde_ansprechpartner, anfrage_kunden_emails oder
   * projekt_kunden_emails vorkommt, als nackte Adresse oder als „Name &lt;adresse&gt;“).
   * Filtert Newsletter-Mails heraus.
   * Zusätzlich: Email-Sendedatum muss innerhalb von ±1 Monat zum Anlegedatum oder
   * Abschlussdatum
   * eines passenden Projekts oder Anfrages liegen (Karenzzeit).
   * Die Bedingung steht in {@link EmailOrdnerSql#NICHT_ZUGEORDNET} – die Suche im Ordner nutzt dieselbe.
   * Dort steht auch, warum die Abfrage zuerst nach bekannten Absendern filtert.
   */
  @NativeQuery("SELECT DISTINCT e.* FROM email e WHERE " + EmailOrdnerSql.NICHT_ZUGEORDNET
      + " ORDER BY e.sent_at DESC")
  List<Email> findUnassigned();

  // ═══════════════════════════════════════════════════════════════
  // QUEUE
  // ═══════════════════════════════════════════════════════════════

  List<Email> findByProcessingStatus(EmailProcessingStatus status);

  @Query(value = """
      SELECT e FROM Email e
      WHERE e.processingStatus = 'QUEUED'
      ORDER BY e.id ASC
      """)
  List<Email> findQueuedEmails();

  // ═══════════════════════════════════════════════════════════════
  // STATISTIKEN
  // ═══════════════════════════════════════════════════════════════

  long countByZuordnungTyp(EmailZuordnungTyp typ);

  long countByProcessingStatus(EmailProcessingStatus status);

  @Query("SELECT COUNT(e) FROM Email e WHERE e.firstViewedAt IS NULL")
  long countUnread();

  // ═══════════════════════════════════════════════════════════════
  // DOMAIN-BASIERTE SUCHE (für Lieferanten-Backfill)
  // ═══════════════════════════════════════════════════════════════

  /**
   * Findet unzugeordnete Emails von einer bestimmten Domain.
   * Prüft sowohl senderDomain als auch extrahiert Domain aus fromAddress als
   * Fallback. Spam bleibt außen vor (sonst würde er zur Lieferantenpost samt Anhängen).
   */
  @NativeQuery("""
      SELECT * FROM email e
      WHERE e.zuordnung_typ = 'KEINE'
        AND e.direction = 'IN'
        AND e.deleted_at IS NULL
        AND e.einordnung_kategorie IS DISTINCT FROM 'SPAM'
        AND (
          LOWER(e.sender_domain) = LOWER(:domain)
          OR (e.sender_domain IS NULL AND LOWER(e.from_address) LIKE LOWER(CONCAT('%@', :domain)))
        )
      ORDER BY e.sent_at DESC
      """)
  List<Email> findUnassignedByDomain(@Param("domain") String domain);

  /** Unzugeordnete Mails von oder an diese Adresse (Backfill bei neuem Kontakt), ohne Spam. */
  @Query("""
      SELECT e FROM Email e
      WHERE (LOWER(e.fromAddress) LIKE LOWER(CONCAT('%', :address, '%'))
          OR LOWER(e.recipient) LIKE LOWER(CONCAT('%', :address, '%')))
        AND e.zuordnungTyp = 'KEINE'
        AND (e.einordnung.kategorie IS NULL OR e.einordnung.kategorie <> 'SPAM')
      ORDER BY e.sentAt DESC
      """)
  List<Email> findUnassignedByAddress(@Param("address") String address);

  // ═══════════════════════════════════════════════════════════════
  // ANFRAGEN-Ordner (Score-basiert)
  // ═══════════════════════════════════════════════════════════════

  /**
   * Findet Emails die als potenzielle Anfragen markiert wurden (nach
   * Score-Analyse).
   * Nur nicht-zugeordnete, nicht-spam, nicht-gelöschte eingehende Emails.
   */
  @NativeQuery("""
      SELECT * FROM email e
      WHERE e.is_potential_inquiry = true
        AND e.einordnung_kategorie IS DISTINCT FROM 'SPAM'
        AND e.deleted_at IS NULL
        AND e.direction = 'IN'
        AND e.zuordnung_typ = 'KEINE'
        AND e.projekt_id IS NULL
        AND e.anfrage_id IS NULL
        AND e.lieferant_id IS NULL
      ORDER BY e.sent_at DESC
      """)
  List<Email> findPotentialInquiries();

  /**
   * Findet Emails die noch nicht auf Anfrage-Score analysiert wurden.
   * Für rückwirkende Analyse.
   */
  @Query("""
      SELECT e FROM Email e
      WHERE e.inquiryScore IS NULL
        AND e.deletedAt IS NULL
        AND e.direction = org.example.kalkulationsprogramm.domain.EmailDirection.IN
        AND e.projekt IS NULL
        AND e.anfrage IS NULL
        AND e.lieferant IS NULL
      ORDER BY e.sentAt DESC
      """)
  List<Email> findUnanalyzedForInquiry();

  /**
   * Findet Emails die als Anfrage markiert sind und von einer bestimmten Domain
   * stammen.
   * Wird verwendet um Anfragen-Flag zu entfernen wenn Lieferant angelegt wird.
   */
  @NativeQuery("""
      SELECT * FROM email e
      WHERE e.is_potential_inquiry = true
        AND (
          LOWER(e.sender_domain) = LOWER(:domain)
          OR (e.sender_domain IS NULL AND LOWER(e.from_address) LIKE LOWER(CONCAT('%@', :domain)))
        )
      """)
  List<Email> findInquiriesByDomain(@Param("domain") String domain);

  /**
   * Unzugeordnete eingehende Mails, deren Absender EXAKT diese Adresse ist – als reine
   * Adresse oder mit Anzeigename ({@code "Max Mustermann <max@gmx.de>"}). Nie über die
   * Domain. Für den Lieferanten-Backfill bei Freemail-Adressen (gmail.com, gmx.de, …):
   * Dort sagt die Domain nichts über den Absender aus, siehe {@code FreemailDomains}. Ohne Spam.
   */
  default List<Email> findUnassignedEingangVonAdresse(String address) {
    String adresse = normalisiereAdresse(address);
    return findUnassignedEingangVonAdresse(adresse, mitAnzeigename(adresse));
  }

  @Query("""
      SELECT e FROM Email e
      WHERE e.zuordnungTyp = 'KEINE'
        AND e.direction = 'IN'
        AND e.deletedAt IS NULL
        AND (e.einordnung.kategorie IS NULL OR e.einordnung.kategorie <> 'SPAM')
        AND (LOWER(TRIM(e.fromAddress)) = :adresse
          OR LOWER(TRIM(e.fromAddress)) LIKE :mitAnzeigename ESCAPE '!')
      ORDER BY e.sentAt DESC NULLS LAST
      """)
  List<Email> findUnassignedEingangVonAdresse(@Param("adresse") String adresse,
      @Param("mitAnzeigename") String mitAnzeigename);

  /**
   * Als mögliche Anfrage markierte Mails, deren Absender EXAKT diese Adresse ist (auch mit
   * Anzeigename). Gegenstück zu {@link #findInquiriesByDomain} für Freemail-Adressen.
   */
  default List<Email> findInquiriesVonAdresse(String address) {
    String adresse = normalisiereAdresse(address);
    return findInquiriesVonAdresse(adresse, mitAnzeigename(adresse));
  }

  @Query("""
      SELECT e FROM Email e
      WHERE e.isPotentialInquiry = true
        AND (LOWER(TRIM(e.fromAddress)) = :adresse
          OR LOWER(TRIM(e.fromAddress)) LIKE :mitAnzeigename ESCAPE '!')
      """)
  List<Email> findInquiriesVonAdresse(@Param("adresse") String adresse,
      @Param("mitAnzeigename") String mitAnzeigename);

  /**
   * Ordnet eine Mail dem Lieferanten zu – aber nur, wenn sie in diesem Moment noch frei ist (gleiche
   * Bedingungen wie {@link #findUnassignedEingangVonAdresse}: unzugeordnet, eingehend, nicht im
   * Papierkorb, kein Spam) – und nimmt ihr den Anfrage-Verdacht. Gezieltes UPDATE statt
   * {@code saveAndFlush} einer früher geladenen Mail: Was der Nutzer inzwischen geändert hat (gelesen,
   * Stern, Papierkorb, andere Zuordnung), bleibt erhalten. Für lange Hintergrund-Läufe
   * ({@code LieferantMailRueckwirkung}), in denen zwischen Laden und Zuordnen KI-Analysen laufen.
   *
   * @return 1, wenn diese Mail jetzt zugeordnet wurde; 0, wenn sie inzwischen nicht mehr frei war
   */
  @Transactional
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("""
      UPDATE Email e
      SET e.lieferant = :lieferant,
          e.zuordnungTyp = :lieferantTyp,
          e.projekt = null,
          e.anfrage = null,
          e.steuerberater = null,
          e.isPotentialInquiry = false,
          e.inquiryScore = 0
      WHERE e.id = :id
        AND e.zuordnungTyp = :frei
        AND e.direction = 'IN'
        AND e.deletedAt IS NULL
        AND (e.einordnung.kategorie IS NULL OR e.einordnung.kategorie <> 'SPAM')
      """)
  int ordneLieferantZuWennFrei(@Param("id") Long id, @Param("lieferant") Lieferanten lieferant,
      @Param("lieferantTyp") EmailZuordnungTyp lieferantTyp, @Param("frei") EmailZuordnungTyp frei);

  /** Siehe {@link #ordneLieferantZuWennFrei(Long, Lieferanten, EmailZuordnungTyp, EmailZuordnungTyp)}. */
  default int ordneLieferantZuWennFrei(Long id, Lieferanten lieferant) {
    return ordneLieferantZuWennFrei(id, lieferant, EmailZuordnungTyp.LIEFERANT, EmailZuordnungTyp.KEINE);
  }

  /**
   * Nimmt diesen Mails den Anfrage-Verdacht – gezieltes UPDATE nur dieser zwei Spalten, damit
   * zwischenzeitliche Änderungen des Nutzers nicht überschrieben werden. Nur mit nicht leerer Liste
   * aufrufen.
   *
   * @return Anzahl der Mails, die den Verdacht verloren haben
   */
  @Transactional
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("""
      UPDATE Email e
      SET e.isPotentialInquiry = false, e.inquiryScore = 0
      WHERE e.id IN :ids AND e.isPotentialInquiry = true
      """)
  int entferneAnfrageVerdacht(@Param("ids") Collection<Long> ids);

  private static String normalisiereAdresse(String address) {
    return address == null ? "" : address.trim().toLowerCase(java.util.Locale.ROOT);
  }

  /**
   * LIKE-Muster für {@code "Name <adresse>"}. Platzhalter in der Adresse ({@code _}, {@code %})
   * werden maskiert – sonst träfe {@code max_m@gmx.de} auch {@code maxXm@gmx.de}.
   */
  private static String mitAnzeigename(String adresse) {
    String maskiert = adresse.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    return "%<" + maskiert + ">";
  }

  // ═══════════════════════════════════════════════════════════════
  // THREAD/PARENT BACKFILL
  // ═══════════════════════════════════════════════════════════════

  /**
   * Findet alle Emails ohne parent, sortiert nach Datum (älteste zuerst für
   * korrektes Threading).
   */
  @Query("SELECT e FROM Email e WHERE e.parentEmail IS NULL ORDER BY e.sentAt ASC")
  List<Email> findEmailsWithoutParent();

  /**
   * Sucht eine Email anhand von Message-IDs aus In-Reply-To / References.
   */
  @Query("SELECT e FROM Email e WHERE e.messageId IN :messageIds ORDER BY e.sentAt DESC")
  List<Email> findByMessageIdIn(@Param("messageIds") java.util.Collection<String> messageIds);

  /**
   * Liefert kürzlich vor {@code before} eingegangene Mails (sentAt DESC) als
   * Kandidaten für Subject-basiertes Threading beim Live-Import.
   * <p>Pagination via {@link Pageable} begrenzt den Lookback, damit der
   * Fallback pro importierter Mail O(LIMIT) bleibt und nicht über die gesamte
   * Mailbox scannt.
   */
  @Query("SELECT e FROM Email e WHERE e.sentAt IS NOT NULL AND e.sentAt < :before"
          + " AND e.subject IS NOT NULL ORDER BY e.sentAt DESC, e.id DESC")
  List<Email> findRecentBefore(@Param("before") LocalDateTime before, Pageable pageable);

  /**
   * Alle Absender-Adressen gesendeter Mails – das sind unsere eigenen Adressen inkl.
   * Aliasse. Grundlage für die Teilnehmer-Prüfung beim Betreff-Threading.
   */
  @Query("SELECT DISTINCT LOWER(e.fromAddress) FROM Email e WHERE e.direction = :direction"
          + " AND e.fromAddress IS NOT NULL")
  List<String> findDistinctFromAddressesByDirection(@Param("direction") EmailDirection direction);

  long countByDirection(EmailDirection direction);

  long countByDirectionAndZuordnungTypIsNull(EmailDirection direction);

  // Ordner Spam, Newsletter und Papierkorb (mit 30-Tage-Frist): FristOrdnerAbfragen

  /**
   * Noch nicht eingeordnete Mails (Bewertung beim Import gescheitert oder Ausgangsmail aus dem ERP)
   * für den Nachlauf der Einordnung: IDs aufsteigend nach {@code nachId}.
   */
  @Query("SELECT e.id FROM Email e WHERE e.einordnung.kategorie IS NULL AND e.id > :nachId ORDER BY e.id ASC")
  List<Long> findIdsOhneEinordnung(@Param("nachId") long nachId, Pageable seite);

  /**
   * Automatisch als Spam oder als „Vielleicht Spam“ (Posteingang mit Verdacht) einsortierte Mails
   * eines Absenders (Adresse klein geschrieben), IDs aufsteigend nach {@code nachId}: Kandidaten, wenn
   * der Absender als Kontakt eingetragen wird.
   */
  @Query("SELECT e.id FROM Email e WHERE e.einordnung.quelle = 'AUTOMATISCH' "
      + "AND (e.einordnung.kategorie = 'SPAM' "
      + "OR (e.einordnung.kategorie = 'POSTEINGANG' AND e.einordnung.verdacht IS NOT NULL)) "
      + "AND LOWER(e.fromAddress) = :adresse AND e.id > :nachId ORDER BY e.id ASC")
  List<Long> findIdsAutomatischerSpamVon(@Param("adresse") String adresse, @Param("nachId") long nachId,
      Pageable seite);

  /**
   * Lädt eine Mail für die Nachläufe der Einordnung mit Zeilensperre ({@code SELECT … FOR UPDATE}).
   * So überschreibt ein Nachlauf keine Entscheidung von Hand, die gerade parallel gespeichert wird:
   * Der Nachlauf wartet auf deren Commit (höchstens {@link #SPERRE_WARTEN_MS} ms) und sieht danach
   * die Quelle HAND bzw. SCHUTZ.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = SPERRE_WARTEN_MS))
  @Query("SELECT e FROM Email e WHERE e.id = :id")
  Optional<Email> findByIdZumEinordnen(@Param("id") Long id);

  /**
   * Lädt eine Seite Mails für den Kontaktschutz mit Zeilensperre, nach ID sortiert (feste
   * Sperr-Reihenfolge gegen Deadlocks mit Sammelaktionen). So überschreibt der Schutz kein
   * gleichzeitiges „Als Spam markieren“ von Hand.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = SPERRE_WARTEN_MS))
  @Query("SELECT e FROM Email e WHERE e.id IN :ids ORDER BY e.id")
  List<Email> findAllByIdZumEinordnen(@Param("ids") java.util.Collection<Long> ids);

  /** Höchstens so lange (ms) warten die Einordnungs-Läufe auf eine gesperrte Mail. */
  String SPERRE_WARTEN_MS = "5000";

  /**
   * JPQL-Bedingung (Alias {@code e}) für einen offenen „Vielleicht Spam“: Posteingang, eingehend,
   * nicht gelöscht, keinem Vorgang zugeordnet, keine mögliche Anfrage. Gemeinsam für Liste, Glocke
   * und Spam-Auswertung; dieselbe Regel in Java: {@code SpamVerdachtGrund.offen(Email)}.
   */
  String OFFENER_VERDACHT = "e.einordnung.verdacht IS NOT NULL "
      + "AND e.direction = 'IN' "
      + "AND e.zuordnungTyp = 'KEINE' "
      + "AND e.deletedAt IS NULL "
      + "AND e.einordnung.kategorie = 'POSTEINGANG' "
      + "AND e.isPotentialInquiry = false "
      + "AND e.projekt IS NULL "
      + "AND e.anfrage IS NULL "
      + "AND e.lieferant IS NULL "
      + "AND e.steuerberater IS NULL";

  /**
   * Posteingangs-Mails, die vor {@code cutoff} kamen, unauffällig im Posteingang liegen und noch
   * kein Urteil haben: Kandidaten für das stille Urteil „kein Spam“ (2 Monate im Posteingang).
   * IDs aufsteigend nach {@code nachId}.
   */
  @Query("SELECT e.id FROM Email e "
      + "WHERE e.direction = 'IN' AND e.zuordnungTyp = 'KEINE' AND e.deletedAt IS NULL "
      + "AND e.einordnung.kategorie = 'POSTEINGANG' AND e.einordnung.verdacht IS NULL "
      + "AND e.sentAt < :cutoff AND e.id > :nachId "
      + "AND e.projekt IS NULL AND e.anfrage IS NULL AND e.lieferant IS NULL "
      + "AND NOT EXISTS (SELECT 1 FROM SpamUrteil u WHERE u.email = e) "
      + "ORDER BY e.id ASC")
  List<Long> findIdsPosteingangOhneUrteilVor(@Param("cutoff") LocalDateTime cutoff, @Param("nachId") long nachId,
      Pageable seite);

  // ═══════════════════════════════════════════════════════════════
  // FILTERED FOLDER QUERIES (Inbox without assignments etc.)
  // ═══════════════════════════════════════════════════════════════

  /**
   * Finds emails for "Posteingang" (filtered):
   * INBOUND, No Assignment, Not Deleted, Not Spam, Not Newsletter.
   * EXCLUDES emails that appear in "Anfragen" (isPotentialInquiry=true).
   * Note: "Nicht zugeordnet" emails (known customers) still appear here
   * because they are a subset, not a separate folder.
   */
  @Query("SELECT e FROM Email e " +
      "WHERE e.direction = 'IN' " +
      "AND e.zuordnungTyp = 'KEINE' " +
      "AND e.deletedAt IS NULL " +
      "AND (e.einordnung.kategorie IS NULL OR e.einordnung.kategorie = 'POSTEINGANG') " +
      "AND e.isPotentialInquiry = false " +
      "AND e.projekt IS NULL " +
      "AND e.anfrage IS NULL " +
      "AND e.lieferant IS NULL " +
      "ORDER BY e.sentAt DESC")
  List<Email> findInboxFiltered();

  /**
   * Posteingang wie {@link #findInboxFiltered()}, aber nur „Vielleicht Spam“ (Verdacht gesetzt). Nutzt
   * den Teilindex {@code idx_email_spam_verdacht} (V467); es sind wenige Zeilen.
   */
  @Query("SELECT e FROM Email e WHERE " + OFFENER_VERDACHT + " ORDER BY e.sentAt DESC")
  List<Email> findInboxMitVerdacht();

  /** Für die Spam-Auswertung: von der Prüfung selbst (Regeln oder KI) in den Spam gelegt seit {@code ab}. */
  @Query("SELECT COUNT(e) FROM Email e WHERE e.einordnung.kategorie = 'SPAM' "
      + "AND e.einordnung.quelle = 'AUTOMATISCH' AND e.einordnung.eingeordnetAm >= :ab")
  long zaehleAutomatischSpamAb(@Param("ab") LocalDateTime ab);

  /**
   * Für die Spam-Auswertung: jetzt offene „Vielleicht Spam“ (alle Postfächer), dieselben Bedingungen
   * wie {@link #findInboxMitVerdacht()}.
   */
  @Query("SELECT COUNT(e) FROM Email e WHERE " + OFFENER_VERDACHT)
  long zaehleVielleichtSpamOffen();

  // ═══════════════════════════════════════════════════════════════
  // NEW FOLDERS: PROJECT, OFFER, SUPPLIER
  // ═══════════════════════════════════════════════════════════════

  // Nur eingehende Mails. Gesendete Mails gehören in den "Gesendet"-Ordner –
  // sonst würde ein Klick auf eine OUT-Mail in Projekte/Anfragen/Lieferanten
  // den aktiven Ordner auf "sent" umschalten (siehe EmailOrdner.von).
  @Query("SELECT e FROM Email e WHERE e.zuordnungTyp = 'PROJEKT' AND e.direction = 'IN' AND e.deletedAt IS NULL ORDER BY e.sentAt DESC")
  List<Email> findProjectEmails();

  @Query("SELECT e FROM Email e WHERE e.zuordnungTyp = 'ANFRAGE' AND e.direction = 'IN' AND e.deletedAt IS NULL ORDER BY e.sentAt DESC")
  List<Email> findAnfrageEmails();

  @Query("SELECT e FROM Email e WHERE e.zuordnungTyp = 'LIEFERANT' AND e.direction = 'IN' AND e.deletedAt IS NULL ORDER BY e.sentAt DESC")
  List<Email> findLieferantEmails();

  /**
   * Grobe Vorauswahl fuer den Steuerberater-Ordner. Die exakte Domain-Pruefung
   * erfolgt im Controller, damit z.B. {@code kanzlei.de.example.org} nicht als
   * Treffer fuer {@code kanzlei.de} gilt. Spam gehört nicht dazu.
   */
  @Query("SELECT e FROM Email e WHERE e.deletedAt IS NULL "
      + "AND (e.einordnung.kategorie IS NULL OR e.einordnung.kategorie <> 'SPAM') AND (" +
      "LOWER(COALESCE(e.fromAddress, '')) LIKE LOWER(CONCAT('%', :domainFragment, '%')) OR " +
      "LOWER(COALESCE(e.recipient, '')) LIKE LOWER(CONCAT('%', :domainFragment, '%')) OR " +
      "LOWER(COALESCE(e.cc, '')) LIKE LOWER(CONCAT('%', :domainFragment, '%'))) " +
      "ORDER BY e.sentAt DESC")
  List<Email> findTaxAdvisorCandidates(@Param("domainFragment") String domainFragment);

  // ═══════════════════════════════════════════════════════════════
  // STARRED / MARKIERT
  // ═══════════════════════════════════════════════════════════════

  @Query("SELECT e FROM Email e WHERE e.isStarred = true AND e.deletedAt IS NULL ORDER BY e.sentAt DESC")
  List<Email> findStarred();
}
