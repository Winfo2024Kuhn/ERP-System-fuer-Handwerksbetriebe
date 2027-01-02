package org.example.kalkulationsprogramm.service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.locks.ReentrantLock;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailProcessingStatus;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungService;
import org.example.kalkulationsprogramm.service.einordnung.ImportHinweise;
import org.example.kalkulationsprogramm.service.mail.PostfachZugang;
import org.example.kalkulationsprogramm.service.mail.PostfachZugangService;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sun.mail.imap.IMAPFolder;

import jakarta.mail.FetchProfile;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.UIDFolder;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

/**
 * Abruf der Postfächer über IMAP in die Email-Tabelle: Schleife über Postfächer und Ordner, je
 * Mail eine eigene Transaktion ({@link #importMessage}), Zuordnung (Steuerberater, automatisch),
 * danach genau einmal die Einordnung (Posteingang/Newsletter/Spam über {@link EinordnungService}) und
 * die Abwesenheitsnotiz. Teilaufgaben liegen in eigenen Klassen: die neue Mail aus der
 * Nachricht baut {@link EmailAusNachricht}, eine schon bekannte Mail in einem weiteren Postfach
 * ergänzt {@link EmailPostfachErgaenzung} (beide ohne eigene Transaktion), Verlauf und geerbte
 * Zuordnung in {@link EmailThreadZuordnung}, Text und Kopfzeilen in {@link EmailNachrichtLeser},
 * Anhänge in {@link EmailAnhangSpeicher}, Fehler-Einordnung in {@link ImapAbrufFehler}. Nachläufe
 * über alte Mails stehen in {@link EmailNachlaeufe}. Auf dem Server löscht der Import nie etwas.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailImportService {

    @Value("${email.features.enabled:true}")
    private boolean emailFeaturesEnabled;

    private final EmailRepository emailRepository;
    private final EmailAutoAssignmentService emailAutoAssignmentService;
    private final EmailAttachmentProcessingService emailAttachmentProcessingService;
    private final EinordnungService einordnungService;
    private final SteuerberaterEmailProcessingService steuerberaterEmailProcessingService;
    private final SystemSettingsService systemSettingsService;
    private final OutOfOfficeResponder outOfOfficeResponder;
    private final BounceErkennungService bounceErkennungService;
    private final org.example.kalkulationsprogramm.repository.SeenSenderDomainRepository seenSenderDomainRepository;
    private final PostfachZugangService postfachZugangService;
    private final PostfachService postfachService;
    private final EmailAbsenderRepository emailAbsenderRepository;
    private final EmailThreadZuordnung emailThreadZuordnung;
    private final EmailAnhangSpeicher emailAnhangSpeicher;
    private final EmailAusNachricht emailAusNachricht;
    private final EmailPostfachErgaenzung emailPostfachErgaenzung;

    // Self-Injection für transactional proxy: importMessage muss durch den
    // Spring-Proxy laufen, damit @Transactional pro Mail eine eigene
    // Mini-Transaktion startet (nicht eine Riesen-Transaktion über alle Mails).
    @Setter(onMethod_ = { @Autowired, @Lazy })
    private EmailImportService self;

    private final EmailImportFehlversuche fehlversuche = new EmailImportFehlversuche();

    /** Nie zwei Abrufe gleichzeitig: Sie würden dieselben neuen Mails doppelt anlegen wollen. */
    private final ReentrantLock abrufSperre = new ReentrantLock();

    /** Ergebnis eines Laufs über alle Postfächer; {@code neueMails} zählt Eingang und Gesendet. */
    public record Abruf(int postfaecher, int mitFehler, int neueMails) {
    }

    /** Ergebnis eines Ordners oder Postfachs; {@code fehler} ist der erste Fehler oder {@code null}. */
    record Teilergebnis(int neueMails, Exception fehler) {

        Teilergebnis plus(Teilergebnis weiteres) {
            return new Teilergebnis(neueMails + weiteres.neueMails, fehler != null ? fehler : weiteres.fehler);
        }
    }

    /**
     * Schaltet abgelaufene Abwesenheitspläne (endAt < heute) automatisch aus.
     * Läuft einmal pro Stunde, damit der "active=true"-Status nicht über
     * das eingestellte Enddatum hinaus stehen bleibt.
     */
    @Scheduled(fixedDelay = 3_600_000L, initialDelay = 60_000L)
    public void deactivateExpiredOutOfOffice() {
        if (!emailFeaturesEnabled) {
            return;
        }
        try {
            outOfOfficeResponder.deactivateExpiredSchedules();
        } catch (Exception e) {
            log.warn("[OOO] Auto-Deaktivierung abgelaufener Pläne fehlgeschlagen: {}", e.getMessage());
        }
    }

    /**
     * Importiert alle neuen E-Mails aus IMAP.
     * Wird alle 60 Sekunden automatisch ausgeführt; setzt aus, solange schon ein Abruf läuft
     * (z. B. über „E-Mails abrufen“, {@code PostfachAbruf}).
     */
    @Scheduled(fixedDelay = 60_000, initialDelay = 10_000)
    public void importNewEmails() {
        try {
            int imported = triggerImport();
            if (imported > 0) {
                log.info("[EmailImport] {} neue E-Mails importiert", imported);
            }
        } catch (Exception e) {
            log.error("[EmailImport] Fehler beim Import: {}", e.getMessage());
        }
    }

    /** Wie {@link #rufeAb()}, liefert nur die Zahl neuer Mails. */
    public int doImport() {
        return rufeAb().neueMails();
    }

    /**
     * Ruft alle Postfächer ab. Läuft schon ein Abruf, wartet dieser hier, bis er fertig ist.
     * Bewusst NICHT @Transactional: jede Mail bekommt via importMessage()
     * (über self-Proxy) eine eigene Mini-Transaktion. Sonst würde der gesamte
     * Import (alle Ordner, alle Mails, alle KI-Calls) in einer einzigen
     * minutenlangen Transaktion laufen und Connections blockieren.
     */
    public Abruf rufeAb() {
        abrufSperre.lock();
        try {
            return rufeAllePostfaecherAb();
        } finally {
            abrufSperre.unlock();
        }
    }

    private Abruf rufeAllePostfaecherAb() {
        List<PostfachZugang> zugaenge = abrufZugaenge();
        if (zugaenge.isEmpty()) {
            log.debug("[EmailImport] Kein Postfach mit Zugang eingerichtet (Einstellungen → E-Mail → Postfächer)");
            return new Abruf(0, 0, 0);
        }
        int totalImported = 0;
        int mitFehler = 0;
        // Nacheinander und jedes Postfach für sich: ein falsches Passwort bei max@
        // darf den Abruf von info@ nicht aufhalten.
        for (PostfachZugang zugang : zugaenge) {
            Teilergebnis ergebnis = importierePostfach(zugang);
            totalImported += ergebnis.neueMails();
            if (ergebnis.fehler() == null) {
                postfachService.merkeAbruf(zugang.postfachId(), null);
            } else {
                mitFehler++;
                log.error("[EmailImport] Abruf von Postfach {} fehlgeschlagen: {}", zugang.postfachId(),
                        ergebnis.fehler().getMessage());
                postfachService.merkeAbruf(zugang.postfachId(), ImapAbrufFehler.abrufFehlerText(ergebnis.fehler()));
            }
        }
        return new Abruf(zugaenge.size(), mitFehler, totalImported);
    }

    /**
     * Abrufbare Postfächer. Ist noch keins eingerichtet (z. B. Schlüssel für
     * Mailzugänge fehlt), gilt wie bisher das Konto aus den System-Einstellungen.
     */
    List<PostfachZugang> abrufZugaenge() {
        List<PostfachZugang> postfaecher = postfachZugangService.abrufbarePostfaecher();
        if (!postfaecher.isEmpty()) {
            return postfaecher;
        }
        if (!systemSettingsService.isImapConfigured()) {
            return List.of();
        }
        SystemSettingsService.ImapZugang alt = systemSettingsService.getStandardImapZugang();
        return List.of(new PostfachZugang(null, alt.username(), null, alt.username(), alt.password(),
                null, PostfachZugang.STANDARD_SMTP_PORT, alt.host(), alt.port(), true));
    }

    /** Verbundener Mail-Speicher des Postfachs; der Aufrufer schließt ihn. */
    Store verbinde(PostfachZugang zugang) throws MessagingException {
        Properties props = new Properties();
        props.put("mail.store.protocol", "imaps");
        props.put("mail.mime.address.strict", "false");
        props.put("mail.imaps.ssl.enable", "true");
        props.put("mail.imaps.connectiontimeout", "15000");
        props.put("mail.imaps.timeout", "30000");

        Store store = Session.getInstance(props).getStore("imaps");
        store.connect(zugang.imapHost(), zugang.imapPort(), zugang.benutzername(), zugang.passwort());
        log.debug("[EmailImport] IMAP-Verbindung zu Postfach {} hergestellt", zugang.postfachId());
        return store;
    }

    /** Ruft ein Postfach ab: Eingang und Gesendet. Ein Fehler in einem Ordner hält die übrigen nicht auf. */
    private Teilergebnis importierePostfach(PostfachZugang zugang) {
        Teilergebnis ergebnis = new Teilergebnis(0, null);
        try (Store store = verbinde(zugang)) {
            for (String folderName : EmailImapOrdner.eingang(zugang.hauptpostfach())) {
                ergebnis = ergebnis.plus(
                        importFromFolder(store, folderName, EmailDirection.IN, zugang.postfachId()));
            }
            for (String folderName : EmailImapOrdner.gesendet(zugang.hauptpostfach())) {
                ergebnis = ergebnis.plus(
                        importFromFolder(store, folderName, EmailDirection.OUT, zugang.postfachId()));
            }
        } catch (MessagingException | RuntimeException e) {
            ergebnis = ergebnis.plus(new Teilergebnis(0, e));
        }
        return ergebnis;
    }

    /**
     * Importiert E-Mails aus einem einzelnen IMAP-Ordner. Fehlt der Ordner oder enthält er nur
     * Unterordner, ist das kein Fehler, eine einzelne kaputte Mail auch nicht.
     */
    Teilergebnis importFromFolder(Store store, String folderName, EmailDirection direction, Long postfachId) {
        try {
            Folder genericFolder = store.getFolder(folderName);
            if (!(genericFolder instanceof IMAPFolder folder) || !folder.exists()
                    || (folder.getType() & Folder.HOLDS_MESSAGES) == 0) {
                return new Teilergebnis(0, null);
            }

            folder.open(Folder.READ_ONLY);
            try {
                Message[] messages = folder.getMessages();

                // Envelope und Flags vorladen (Performance)
                FetchProfile fp = new FetchProfile();
                fp.add(FetchProfile.Item.ENVELOPE);
                fp.add(FetchProfile.Item.FLAGS);
                // UIDs in einem Rutsch, sonst kostet jedes getUID() einen eigenen Roundtrip
                fp.add(UIDFolder.FetchProfileItem.UID);
                folder.fetch(messages, fp);

                long uidValidity = uidValidityOderNull(folder);
                int imported = 0;
                Exception abbruch = null;
                for (Message msg : messages) {
                    long uid = uidOderMinusEins(folder, msg);
                    String schluessel = uid < 0 ? null
                            : EmailImportFehlversuche.schluessel(postfachId, folderName, uidValidity, uid);
                    if (schluessel != null && fehlversuche.ueberspringen(schluessel)) {
                        continue;
                    }
                    try {
                        // Über self-Proxy aufrufen, damit @Transactional auf
                        // importMessage greift (eigene Tx pro Mail).
                        if (self.importMessage(msg, folder, direction, postfachId)) {
                            imported++;
                            // Erst NACH dem Commit der Import-Transaktion,
                            // sonst sperren sich beide gegenseitig.
                            pruefeRuecklaeufer(msg, direction);
                        }
                        if (schluessel != null) {
                            fehlversuche.erfolgreich(schluessel);
                        }
                    } catch (Exception e) {
                        // Bewusst ohne Betreff und Absender (DSGVO) – UID und Ordner reichen,
                        // um die Nachricht auf dem Server wiederzufinden.
                        if (ImapAbrufFehler.isFolderOrStoreClosed(e, folder)) {
                            log.warn("[EmailImport] Verbindung oder Ordner '{}' wurde getrennt/geschlossen "
                                    + "(bei UID {}: {}). Breche weiteren Import in diesem Ordner ab.",
                                    folderName, uid, ImapAbrufFehler.fehlerKurz(e));
                            abbruch = e;
                            break;
                        }
                        // Vorübergehende Störungen (Datenbank kurz weg) zählen nicht – sonst
                        // wäre nach einem Ausfall jede Mail bis zum Neustart gesperrt.
                        int versuche = schluessel != null && !ImapAbrufFehler.istVoruebergehend(e)
                                ? fehlversuche.fehlgeschlagen(schluessel) : 0;
                        if (versuche >= EmailImportFehlversuche.MAX_VERSUCHE) {
                            log.error("[EmailImport] Nachricht UID {} in Ordner '{}' (Postfach {}) ließ sich {}-mal "
                                    + "nicht importieren und wird bis zum nächsten Neustart übersprungen: {}",
                                    uid, folderName, postfachId, versuche, ImapAbrufFehler.fehlerKurz(e));
                        } else {
                            log.warn("[EmailImport] Fehler beim Verarbeiten der Nachricht UID {} in Ordner '{}' "
                                    + "(Postfach {}): {}", uid, folderName, postfachId, ImapAbrufFehler.fehlerKurz(e));
                        }
                    }
                }

                if (imported > 0) {
                    log.info("[EmailImport] Ordner {}: {} E-Mails importiert", folderName, imported);
                }
                return new Teilergebnis(imported, abbruch);

            } finally {
                try {
                    folder.close(false);
                } catch (MessagingException | RuntimeException ignored) {
                }
            }

        } catch (MessagingException | RuntimeException e) {
            log.warn("[EmailImport] Ordner '{}' nicht verfügbar: {}", folderName, e.getMessage());
            return new Teilergebnis(0, e);
        }
    }

    private static long uidOderMinusEins(IMAPFolder folder, Message msg) {
        try {
            return folder.getUID(msg);
        } catch (MessagingException | RuntimeException e) {
            return -1;
        }
    }

    private static long uidValidityOderNull(IMAPFolder folder) {
        try {
            return folder.getUIDValidity();
        } catch (MessagingException | RuntimeException e) {
            return 0;
        }
    }

    /**
     * Wertet eine gerade importierte Eingangsmail als moegliche
     * Unzustellbarkeits-Meldung aus und markiert die betroffene Ausgangsmail.
     * Ohne diesen Schritt bliebe im ERP "versendet" stehen, obwohl beim
     * Empfaenger nie etwas ankam — der Rueckläufer selbst landet nur als
     * weitere Mail im Posteingang und faellt im Alltag durch.
     *
     * <p><strong>Warum erst hier und nicht in {@link #importMessage}:</strong>
     * Der Bounce-Service laeuft in {@code REQUIRES_NEW}, also in einer eigenen
     * Datenbank-Transaktion. Aus der noch offenen Import-Transaktion heraus
     * aufgerufen, blockieren sich beide gegenseitig: Der Rueckläufer ist ueber
     * {@code parent_email_id} mit genau der Ausgangsmail verknuepft, die er als
     * unzustellbar markieren soll. Deren noch nicht committeter INSERT haelt
     * wegen des Fremdschluessels eine Lesesperre auf der Ausgangsmail, waehrend
     * das UPDATE der inneren Transaktion darauf eine Schreibsperre braucht.
     * InnoDB erkennt darin keinen Deadlock — die aeussere Transaktion wartet
     * nicht auf eine Sperre, sondern auf diesen Anwendungscode — und laeuft
     * stattdessen nach {@code innodb_lock_wait_timeout} (Standard: 50 s) in
     * "Lock wait timeout exceeded". Der Import scheitert, wird zurueckgerollt
     * und beim naechsten Lauf erneut versucht: eine Endlosschleife, in der der
     * Rueckläufer nie ankommt und jeder Durchlauf 50 Sekunden blockiert. Nach
     * dem Commit sind die Sperren frei.
     *
     * <p>Fehler werden hier geschluckt: Der Service faengt seine eigenen
     * Ausnahmen zwar ab, der Commit seiner Transaktion passiert aber erst
     * hinter der Methode am Spring-Proxy — ein Fehler von dort wuerde sonst
     * den Import der uebrigen Mails abbrechen.
     */
    private void pruefeRuecklaeufer(Message msg, EmailDirection direction) {
        if (direction != EmailDirection.IN) {
            return;
        }
        try {
            bounceErkennungService.verarbeiteRuecklaeufer(msg);
        } catch (Exception e) {
            log.warn("[EmailImport] Rueckläufer-Pruefung fehlgeschlagen: {} – {}",
                    e.getClass().getSimpleName(), e.getMessage());
        }
    }

    /**
     * Importiert eine einzelne E-Mail.
     * Gibt true zurück wenn neu importiert, false wenn bereits vorhanden.
     */
    @Transactional
    public boolean importMessage(Message msg, IMAPFolder folder, EmailDirection direction)
            throws MessagingException, IOException {
        return importMessage(msg, folder, direction, null);
    }

    /**
     * Wie {@link #importMessage(Message, IMAPFolder, EmailDirection)}, legt die Mail aber
     * zusätzlich in das Postfach {@code postfachId}. Ist sie schon bekannt (z. B. an info@
     * und max@ zugleich), wird nur die Zuordnung ergänzt.
     */
    @Transactional
    public boolean importMessage(Message msg, IMAPFolder folder, EmailDirection direction, Long postfachId)
            throws MessagingException, IOException {

        // Message-ID extrahieren
        String[] ids = msg.getHeader("Message-ID");
        String messageId = (ids != null && ids.length > 0) ? ids[0] : null;

        boolean fallbackId = false;
        if (messageId == null) {
            // Fallback: IMAP-UID + Ordner als deterministische Message-ID
            long uid = folder.getUID(msg);
            messageId = "<no-msgid-uid-" + uid + "@" + folder.getFullName().replace(" ", "_") + ">";
            fallbackId = true;
        }

        // Bereits importiert? Dann höchstens dieses Postfach ergänzen.
        if (emailRepository.existsByMessageId(messageId)) {
            emailPostfachErgaenzung.ergaenze(messageId, postfachId, folder, msg, direction);
            return false;
        }

        Email email = emailAusNachricht.baue(msg, folder, messageId, fallbackId, direction);

        // Parent-Email via In-Reply-To oder References Header finden, sonst über den Betreff;
        // die Mail übernimmt dann die Zuordnung des Originals (Lieferant-Domain hat Vorrang).
        emailThreadZuordnung.verknuepfeMitOriginal(msg, email);

        // Auto-Reply-Header für OOO-Loop-Schutz puffern (vor dem späteren Versand)
        String autoSubmittedHeader = EmailNachrichtLeser.firstHeader(msg, "Auto-Submitted");
        String precedenceHeader = EmailNachrichtLeser.firstHeader(msg, "Precedence");
        String listIdHeader = EmailNachrichtLeser.firstHeader(msg, "List-Id");

        // Frisch vom Mailserver: Eine unklare Mail darf danach die KI nachprüfen (nie im Nachlauf).
        ImportHinweise hinweise = new ImportHinweise(emailAusNachricht.hatAbmeldeKopf(msg, email),
                emailAusNachricht.anbieterMeldetSpam(msg), true, emailAusNachricht.istAltbestand(msg));

        // Body extrahieren
        EmailNachrichtLeser.extractBody(msg, email);

        // Status
        email.setProcessingStatus(EmailProcessingStatus.DONE);
        email.setProcessedAt(LocalDateTime.now());

        if (postfachId != null) {
            email.ordnePostfachZu(emailAbsenderRepository.getReferenceById(postfachId),
                    folder.getFullName(), folder.getUID(msg));
        }

        // Speichern (ohne Attachments erstmal)
        emailRepository.save(email);

        // Attachments verarbeiten
        emailAnhangSpeicher.speichereAnhaenge(msg, email);

        ordneZuUndEin(email, hinweise);

        // Abwesenheitsnotiz (OOO) – nur für eingehende Mails, die nach der Einordnung weder
        // Spam noch Newsletter sind. Gilt die Notiz für das Postfach dieser Mail, antwortet sie
        // aus diesem Postfach. Dedup pro Absender + Plan erfolgt im Responder selbst.
        if (direction == EmailDirection.IN
                && !email.isSpam()
                && !email.isNewsletter()) {
            try {
                outOfOfficeResponder.handleIncomingEmail(new OutOfOfficeResponder.IncomingMail(
                        postfachId,
                        email.getFromAddress(),
                        email.getSubject(),
                        email.getSentAt(),
                        email.isSpam(),
                        email.isNewsletter(),
                        autoSubmittedHeader,
                        precedenceHeader,
                        listIdHeader));
            } catch (Exception ex) {
                log.warn("[EmailImport] OOO-Auto-Reply für Email {} fehlgeschlagen: {}",
                        email.getId(), ex.getMessage());
            }
        }

        // Die Auswertung als Unzustellbarkeits-Meldung passiert bewusst erst
        // NACH dem Commit dieser Transaktion — siehe pruefeRuecklaeufer(..).

        return true;
    }

    /**
     * Zuordnung und Einordnung einer frisch importierten Mail, in dieser Reihenfolge:
     * <ol>
     *   <li>Ohne geerbte Zuordnung: Steuerberater-Erkennung, sonst automatische Zuordnung.</li>
     *   <li>Genau einmal die Einordnung (Posteingang/Newsletter/Spam) – nach allen Zuordnungen, auch
     *       für Mails, die das Original zuordnet, und für Steuerberater-Post. Zugeordnete Mails werden
     *       nie Spam.</li>
     *   <li>Erst danach die Domain als „schon gesehen“ merken (sonst entwertete die allererste Mail
     *       einer Domain ihren eigenen Erstkontakt-Hinweis) und Lieferanten-Anhänge verarbeiten.</li>
     * </ol>
     */
    void ordneZuUndEin(Email email, ImportHinweise hinweise) {
        boolean ohneGeerbteZuordnung = email.getZuordnungTyp() == EmailZuordnungTyp.KEINE;
        boolean steuerberaterPost = false;
        if (ohneGeerbteZuordnung) {
            steuerberaterPost = steuerberaterEmailProcessingService.processSteuerberaterEmail(email);
            if (steuerberaterPost) {
                log.info("[EmailImport] E-Mail {} als Steuerberater-Mail verarbeitet", email.getId());
            } else {
                emailAutoAssignmentService.tryAutoAssign(email);
            }
        } else if (email.getLieferant() != null && email.getDirection() == EmailDirection.IN) {
            // Durch das Original zugeordnet: nur Lieferanten-Anhänge verarbeiten.
            emailAttachmentProcessingService.processLieferantAttachments(email);
        }

        einordnungService.ordneAutomatischEin(email, hinweise);

        if (ohneGeerbteZuordnung && !steuerberaterPost) {
            markDomainSeen(email);
            verarbeiteLieferantenAnhaenge(email);
        }
        emailRepository.save(email);
    }

    private void verarbeiteLieferantenAnhaenge(Email email) {
        if (email.getZuordnungTyp() != EmailZuordnungTyp.LIEFERANT || email.getLieferant() == null) {
            return;
        }
        try {
            int created = emailAttachmentProcessingService.processLieferantAttachments(email);
            if (created > 0) {
                log.info("[EmailImport] {} Geschäftsdokumente für Email {} erstellt", created, email.getId());
            }
        } catch (Exception e) {
            log.error("[EmailImport] Fehler bei Attachment-Verarbeitung für Email {}: {}",
                    email.getId(), e.getMessage(), e);
        }
    }

    /**
     * Markiert die Absender-Domain als "schon gesehen" — fuer die
     * Erstkontakt-Heuristik im Spam-Filter. Nur eingehende Mails. Failures
     * (DB hin, parallele Imports) duerfen den Import-Pfad nicht abbrechen,
     * deshalb defensiv: alles was nicht passt, geht an log.debug.
     */
    private void markDomainSeen(Email email) {
        if (email.getDirection() != EmailDirection.IN) return;
        String domain = email.getSenderDomain();
        if (domain == null || domain.isBlank()) return;
        try {
            LocalDateTime firstSeen = email.getSentAt() != null ? email.getSentAt() : LocalDateTime.now();
            seenSenderDomainRepository.upsertSeen(domain, firstSeen);
        } catch (Exception e) {
            log.debug("[EmailImport] Erstkontakt-Tracking fuer Domain {} fehlgeschlagen: {}",
                    domain, e.getMessage());
        }
    }

    /**
     * Abruf für den Zeitplan und {@code POST /api/emails/import}: 0 ohne Abruf, wenn die
     * E-Mail-Funktion ausgeschaltet ist oder schon ein Abruf läuft. Wartet nie auf einen anderen Lauf.
     */
    public int triggerImport() {
        if (!emailFeaturesEnabled || !abrufSperre.tryLock()) {
            return 0;
        }
        try {
            return doImport();
        } finally {
            abrufSperre.unlock();
        }
    }

    /**
     * Statistiken.
     */
    public Map<String, Long> getStats() {
        Map<String, Long> stats = new HashMap<>();
        stats.put("total", emailRepository.count());
        stats.put("projekt", emailRepository.countByZuordnungTyp(EmailZuordnungTyp.PROJEKT));
        stats.put("anfrage", emailRepository.countByZuordnungTyp(EmailZuordnungTyp.ANFRAGE));
        stats.put("lieferant", emailRepository.countByZuordnungTyp(EmailZuordnungTyp.LIEFERANT));
        stats.put("unassigned", emailRepository.countByZuordnungTyp(EmailZuordnungTyp.KEINE));
        stats.put("unread", emailRepository.countUnread());
        return stats;
    }
}
