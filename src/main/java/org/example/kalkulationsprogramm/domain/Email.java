package org.example.kalkulationsprogramm.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Transient;
import jakarta.persistence.Table;

import org.example.kalkulationsprogramm.service.einordnung.Einordnung;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungService;
import org.hibernate.annotations.BatchSize;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Zentrale Email-Entity für alle eingehenden und ausgehenden E-Mails.
 * 
 * Ersetzt die alten Tabellen: projekt_email, anfrage_email, lieferant_email
 * 
 * Zuordnung ist exklusiv: Eine Email gehört zu genau EINER Entität (Projekt, Anfrage oder Lieferant).
 */
@Entity
@EntityListeners({EmailSuchtextPflege.class, AnfrageAntwortBeobachter.class})
@Table(name = "email", indexes = {
    @Index(name = "idx_email_message_id", columnList = "messageId", unique = true),
    @Index(name = "idx_email_sender_domain", columnList = "senderDomain"),
    @Index(name = "idx_email_direction", columnList = "direction"),
    @Index(name = "idx_email_zuordnung", columnList = "zuordnungTyp"),
    @Index(name = "idx_email_projekt", columnList = "projekt_id"),
    @Index(name = "idx_email_anfrage", columnList = "anfrage_id"),
    @Index(name = "idx_email_lieferant", columnList = "lieferant_id"),
    @Index(name = "idx_email_processing", columnList = "processingStatus"),
    @Index(name = "idx_email_sent_at", columnList = "sentAt")
})
@Getter
@Setter
@NoArgsConstructor
public class Email {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // ═══════════════════════════════════════════════════════════════
    // IDENTIFIKATION
    // ═══════════════════════════════════════════════════════════════

    /**
     * IMAP Message-ID (eindeutig).
     */
    @Column(length = 512, nullable = false, unique = true)
    private String messageId;

    // ═══════════════════════════════════════════════════════════════
    // ABSENDER / EMPFÄNGER
    // ═══════════════════════════════════════════════════════════════

    @Column(length = 255)
    private String fromAddress;

    /**
     * Anzeigename des Absenders aus dem From-Kopf ({@code "Max Mustermann" <max@example.com>}), bereinigt
     * und gekürzt über {@code service.einordnung.AbsenderAnzeigename} (V467). Fremde Eingabe: nur als Text
     * verwenden. Grundlage der Prüfung auf gefälschte Absendernamen. Bei Mails, die das ERP selbst verschickt,
     * der dabei verwendete Name ({@code null}, wenn ohne Namen verschickt).
     */
    @Column(name = "from_anzeigename", length = 200)
    private String fromAnzeigename;

    /**
     * Extrahierte Domain aus fromAddress (z.B. "wuerth.com").
     */
    @Column(length = 255)
    private String senderDomain;

    @Column(columnDefinition = "TEXT")
    private String recipient;

    @Column(columnDefinition = "TEXT")
    private String cc;

    /**
     * Reply-To Header. Bei Phishing/Spam weicht dies oft von From-Address ab.
     */
    @Column(length = 255)
    private String replyToAddress;

    /**
     * Roh-Header "Authentication-Results" (SPF, DKIM, DMARC).
     * Wird vom SpamFilterService geparst und ist für ML-Modelle als Feature nutzbar.
     */
    @Column(columnDefinition = "TEXT")
    private String authenticationResults;

    // ═══════════════════════════════════════════════════════════════
    // INHALT
    // ═══════════════════════════════════════════════════════════════

    @Column(columnDefinition = "TEXT")
    private String subject;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String body;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String htmlBody;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String rawBody;

    /**
     * Normalisierter Suchtext für die E-Mail-Suche (Aufbau: {@code util.suche.EmailSuchtext}).
     * Gepflegt beim Speichern von {@link EmailSuchtextPflege}; {@code null} heißt „noch nicht
     * berechnet“ – das holt {@code EmailSuchtextNachpflege} im Hintergrund nach.
     */
    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Setter(AccessLevel.PACKAGE)
    private String suchtext;

    /** Stand der Suchtext-Quellen für {@link EmailSuchtextPflege} (nur Referenzen). */
    @Transient
    @Getter(AccessLevel.PACKAGE)
    @Setter(AccessLevel.PACKAGE)
    private Object[] suchQuellenStand;

    // ═══════════════════════════════════════════════════════════════
    // ZEITSTEMPEL
    // ═══════════════════════════════════════════════════════════════

    private LocalDateTime sentAt;

    /**
     * Wann wurde die E-Mail im EmailCenter erstmals angesehen?
     * Für "Neue Mails" Kennzeichnung.
     */
    private LocalDateTime firstViewedAt;
    
    /**
     * Zeitstempel der Löschung (Papierkorb).
     * Wenn gesetzt, ist die Email im Papierkorb. Setzen und leeren nur über
     * {@link EinordnungService#loesche(Email)} bzw. {@link EinordnungService#stelleWiederHer(Email)}
     * ({@code EinordnungSchreibstellenTest}).
     */
    private LocalDateTime deletedAt;

    // ═══════════════════════════════════════════════════════════════
    // IMAP-METADATEN
    // ═══════════════════════════════════════════════════════════════

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EmailDirection direction;

    /**
     * IMAP-Ordner aus dem die E-Mail stammt.
     */
    @Column(length = 255)
    private String imapFolder;

    /**
     * IMAP UID für direkten Zugriff.
     */
    private Long imapUid;

    @Column(nullable = false)
    private boolean isRead = false;

    @Column(nullable = false)
    private boolean isStarred = false;

    // ═══════════════════════════════════════════════════════════════
    // ZUSTELLUNG (nur fuer direction == OUT relevant)
    // ═══════════════════════════════════════════════════════════════

    /**
     * Ergebnis der Zustellung, gesetzt aus eingehenden Unzustellbarkeits-
     * Meldungen. Siehe {@link ZustellStatus} — {@code OFFEN} heisst "kein
     * Fehler bekannt", nicht "angekommen".
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ZustellStatus zustellStatus = ZustellStatus.OFFEN;

    /**
     * Klartext-Grund der Ablehnung, z.B. "550 5.1.1 unknown user".
     * Wird im E-Mail-Center und in der Kundenakte angezeigt.
     */
    @Column(length = 500)
    private String zustellFehler;

    /** Zeitpunkt, zu dem der Rueckläufer ausgewertet wurde. */
    private LocalDateTime zustellGeprueftAm;

    /**
     * Markiert diese Ausgangsmail als unzustellbar. Der Grund wird auf die
     * Spaltenlaenge gekuerzt, damit ein ungewoehnlich langer DSN-Text den
     * Speichervorgang nicht scheitern laesst.
     */
    public void markiereUnzustellbar(String grund)
    {
        this.zustellStatus = ZustellStatus.UNZUSTELLBAR;
        this.zustellFehler = grund == null || grund.length() <= 500
                ? grund
                : grund.substring(0, 500);
        this.zustellGeprueftAm = LocalDateTime.now();
    }

    // ═══════════════════════════════════════════════════════════════
    // ZUORDNUNG (exklusiv: nur 1 darf gesetzt sein!)
    // ═══════════════════════════════════════════════════════════════

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EmailZuordnungTyp zuordnungTyp = EmailZuordnungTyp.KEINE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "projekt_id")
    private Projekt projekt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "anfrage_id")
    private Anfrage anfrage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lieferant_id")
    private Lieferanten lieferant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "steuerberater_id")
    private SteuerberaterKontakt steuerberater;

    // ═══════════════════════════════════════════════════════════════
    // QUEUE-STATUS
    // ═══════════════════════════════════════════════════════════════

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EmailProcessingStatus processingStatus = EmailProcessingStatus.DONE;

    private LocalDateTime processedAt;

    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    // ═══════════════════════════════════════════════════════════════
    // EINORDNUNG (Posteingang / Newsletter / Spam)
    // ═══════════════════════════════════════════════════════════════

    /**
     * Ablage der Mail samt Herkunft der Entscheidung. Ändern darf sie nur der Kern
     * {@link EinordnungService} (deshalb kein Setter); lesen über {@link #getEinordnung()},
     * {@link #isSpam()} und {@link #isNewsletter()}.
     */
    @Embedded
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private Einordnung einordnung = new Einordnung();

    // ═══════════════════════════════════════════════════════════════
    // ANFRAGEN-ERKENNUNG (Inquiry Detection)
    // ═══════════════════════════════════════════════════════════════

    /**
     * Anfrage-Score von 0-100. Höhere Werte = wahrscheinlicher eine echte Anfrage.
     */
    @Column
    private Integer inquiryScore;

    /**
     * Ist dies eine qualifizierte Anfrage (Score >= Threshold)?
     */
    @Column(nullable = false)
    private boolean isPotentialInquiry = false;

    // ═══════════════════════════════════════════════════════════════
    // EINGANGSBESTÄTIGUNG
    // ═══════════════════════════════════════════════════════════════

    /**
     * Vom ERP selbst verschickte Eingangsbestätigung einer Webseiten-Anfrage.
     * Sie sperrt das Löschen der Anfrage nicht (Issue #272).
     */
    @Column(name = "automatische_bestaetigung", nullable = false)
    private boolean automatischeBestaetigung = false;

    // ═══════════════════════════════════════════════════════════════
    // ATTACHMENTS (1:n)
    // ═══════════════════════════════════════════════════════════════

    /** {@code @BatchSize}: Listen und Suchtreffer laden die Anhänge gebündelt statt pro Mail. */
    @OneToMany(mappedBy = "email", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 100)
    private List<EmailAttachment> attachments = new ArrayList<>();

    // ═══════════════════════════════════════════════════════════════
    // POSTFÄCHER (n:m über EmailPostfachZuordnung)
    // ═══════════════════════════════════════════════════════════════

    /**
     * Postfächer, in denen diese Mail liegt. Eine Mail an info@ und max@ wird nur
     * einmal gespeichert, steht aber in beiden. Ausgehende Mails haben genau das
     * Postfach, aus dem sie verschickt wurden.
     *
     * <p>{@code @BatchSize}: Listen laden die Zuordnungen gebündelt statt pro Mail.</p>
     */
    @OneToMany(mappedBy = "email", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 100)
    private List<EmailPostfachZuordnung> postfachZuordnungen = new ArrayList<>();

    // ═══════════════════════════════════════════════════════════════
    // ANTWORT / WEITERLEITUNG VERKNÜPFUNG
    // ═══════════════════════════════════════════════════════════════

    /**
     * Referenz zur Original-Email, falls dies eine Antwort oder Weiterleitung ist.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_email_id")
    private Email parentEmail;

    /**
     * Antworten auf diese Email.
     */
    @OneToMany(mappedBy = "parentEmail")
    @BatchSize(size = 100)
    private List<Email> replies = new ArrayList<>();

    // ═══════════════════════════════════════════════════════════════
    // HILFSMETHODEN
    // ═══════════════════════════════════════════════════════════════

    /**
     * Einordnung der Mail. Nach dem Laden ist sie leer, wenn die Mail noch nicht eingeordnet wurde
     * (Hibernate setzt eine eingebettete Klasse ohne Werte auf {@code null}).
     */
    public Einordnung getEinordnung() {
        if (einordnung == null) {
            einordnung = new Einordnung();
        }
        return einordnung;
    }

    /** Liegt die Mail im Spam? */
    public boolean isSpam() {
        return getEinordnung().getKategorie() == EinordnungKategorie.SPAM;
    }

    /** Liegt die Mail bei den Newslettern? */
    public boolean isNewsletter() {
        return getEinordnung().getKategorie() == EinordnungKategorie.NEWSLETTER;
    }

    /**
     * Extrahiert und setzt die senderDomain aus fromAddress.
     */
    public void extractSenderDomain() {
        if (fromAddress != null && fromAddress.contains("@")) {
            this.senderDomain = fromAddress.substring(fromAddress.lastIndexOf("@") + 1).toLowerCase();
        }
    }

    /**
     * Legt die Mail zusätzlich in ein Postfach. Liegt sie dort schon, passiert nichts.
     *
     * @return {@code true}, wenn die Zuordnung neu ist
     */
    public boolean ordnePostfachZu(EmailAbsender postfach, String imapOrdner, Long imapUid) {
        if (postfach == null) {
            return false;
        }
        boolean vorhanden = postfachZuordnungen.stream()
                .anyMatch(z -> z.getPostfach() != null && istGleichesPostfach(z.getPostfach(), postfach));
        if (vorhanden) {
            return false;
        }
        EmailPostfachZuordnung zuordnung = new EmailPostfachZuordnung();
        zuordnung.setEmail(this);
        zuordnung.setPostfach(postfach);
        zuordnung.setImapOrdner(imapOrdner);
        zuordnung.setImapUid(imapUid);
        postfachZuordnungen.add(zuordnung);
        return true;
    }

    private static boolean istGleichesPostfach(EmailAbsender a, EmailAbsender b) {
        if (a == b) {
            return true;
        }
        return a.getId() != null && a.getId().equals(b.getId());
    }

    /**
     * Fügt ein Attachment hinzu und setzt die Rückbeziehung.
     */
    public void addAttachment(EmailAttachment attachment) {
        attachments.add(attachment);
        attachment.setEmail(this);
    }

    /**
     * Ordnet diese Email einem Projekt zu.
     */
    public void assignToProjekt(Projekt projekt) {
        this.zuordnungTyp = EmailZuordnungTyp.PROJEKT;
        this.projekt = projekt;
        this.anfrage = null;
        // Ein vorhandener Lieferanten-Verweis bleibt bestehen: Wer der Schriftpartner
        // ist, ändert sich durch das Umhängen auf einen anderen Vorgang nicht.
        // Siehe verknuepfeLieferantZusaetzlich(...).
    }

    /**
     * Ordnet diese Email einem Anfrage zu.
     */
    public void assignToAnfrage(Anfrage anfrage) {
        this.zuordnungTyp = EmailZuordnungTyp.ANFRAGE;
        this.anfrage = anfrage;
        this.projekt = null;
        // Lieferanten-Verweis bleibt bestehen – siehe assignToProjekt(...).
    }

    /**
     * Ordnet diese Email einem Lieferanten zu.
     */
    public void assignToLieferant(Lieferanten lieferant) {
        this.zuordnungTyp = EmailZuordnungTyp.LIEFERANT;
        this.lieferant = lieferant;
        this.projekt = null;
        this.anfrage = null;
        this.steuerberater = null;
    }

    /**
     * Hängt die Email zusätzlich an einen Lieferanten.
     *
     * <p>Hintergrund: Schreiben wir aus einem Projekt oder einer Anfrage heraus an
     * einen Lieferanten, gehört die Mail fachlich weiter zum Vorgang – sie soll aber
     * auch auf der Lieferanten-Karte auftauchen. In diesem Fall bleibt
     * {@link #zuordnungTyp} auf PROJEKT bzw. ANFRAGE und nur der Lieferanten-Verweis
     * kommt dazu. Gibt es keinen Vorgang, wird der Lieferant zur regulären Zuordnung.
     *
     * <p>Der Verweis überlebt ein späteres {@link #assignToProjekt(Projekt)} /
     * {@link #assignToAnfrage(Anfrage)}: Wer der Schriftpartner ist, ändert sich durch
     * das Umhängen auf einen anderen Vorgang nicht – die Mail bleibt deshalb auf der
     * Lieferanten-Karte sichtbar. Erst {@link #clearAssignment()},
     * {@link #assignToLieferant(Lieferanten)} oder
     * {@link #assignToSteuerberater(SteuerberaterKontakt)} setzen ihn zurück.
     */
    public void verknuepfeLieferantZusaetzlich(Lieferanten lieferant) {
        if (zuordnungTyp == EmailZuordnungTyp.STEUERBERATER) {
            // Steuerberater-Post gehört nicht zu einem Lieferanten – nicht überschreiben.
            return;
        }
        if (zuordnungTyp == EmailZuordnungTyp.PROJEKT || zuordnungTyp == EmailZuordnungTyp.ANFRAGE) {
            this.lieferant = lieferant;
        } else {
            assignToLieferant(lieferant);
        }
    }

    /**
     * Ordnet diese Email einem Steuerberater zu (für BWA-Importe).
     */
    public void assignToSteuerberater(SteuerberaterKontakt steuerberater) {
        this.zuordnungTyp = EmailZuordnungTyp.STEUERBERATER;
        this.steuerberater = steuerberater;
        this.projekt = null;
        this.anfrage = null;
        this.lieferant = null;
    }

    /**
     * Entfernt die Zuordnung (setzt zurück auf KEINE).
     */
    public void clearAssignment() {
        this.zuordnungTyp = EmailZuordnungTyp.KEINE;
        this.projekt = null;
        this.anfrage = null;
        this.lieferant = null;
        this.steuerberater = null;
    }

    @PrePersist
    protected void onCreate() {
        extractSenderDomain();
        if (processingStatus == null) {
            processingStatus = EmailProcessingStatus.DONE;
        }
        if (zuordnungTyp == null) {
            zuordnungTyp = EmailZuordnungTyp.KEINE;
        }
    }
}
