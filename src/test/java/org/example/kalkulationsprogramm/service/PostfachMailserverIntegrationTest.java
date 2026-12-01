package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailPostfachZuordnung;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.EmailPostfachZuordnungRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.SeenSenderDomainRepository;
import org.example.kalkulationsprogramm.service.mail.MailSecretService;
import org.example.kalkulationsprogramm.service.mail.PostfachZugangService;
import org.example.kalkulationsprogramm.service.mail.SentMailArchiver;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.DummySSLServerSocketFactory;
import com.icegreen.greenmail.util.ServerSetupTest;

import jakarta.mail.Address;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

/**
 * Postfächer gegen einen echten IMAP-/SMTP-Server (GreenMail, im Speicher, mit TLS):
 * Abruf aus mehreren Postfächern, Dedupe, Abruf-Status, Versand mit Gesendet-Kopie,
 * fester Absender bei Antworten und Einzelversand. Nur Dummy-Adressen.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({ EmailImportService.class, EmailThreadZuordnung.class, EmailAnhangSpeicher.class, EmailAusNachricht.class,
        EmailPostfachErgaenzung.class, EmailServerLoeschung.class, PostfachService.class, PostfachZugangService.class, PostfachVersandService.class,
        SystemSettingsService.class, MailSecretService.class, SentMailArchiver.class,
        org.example.kalkulationsprogramm.service.mail.ServerSpamAbgleichService.class })
@TestPropertySource(properties = {
        "mail.credentials.encryption-key=0123456789abcdef",
        "email.features.enabled=true"
})
class PostfachMailserverIntegrationTest {

    @RegisterExtension
    static final GreenMailExtension MAILSERVER = new GreenMailExtension(ServerSetupTest.SMTPS_IMAPS);

    private static SSLContext vorherigerKontext;

    @MockitoBean private EmailAutoAssignmentService emailAutoAssignmentService;
    @MockitoBean private EmailAttachmentProcessingService emailAttachmentProcessingService;
    @MockitoBean private SpamFilterService spamFilterService;
    @MockitoBean private SteuerberaterEmailProcessingService steuerberaterEmailProcessingService;
    @MockitoBean private OutOfOfficeResponder outOfOfficeResponder;
    @MockitoBean private BounceErkennungService bounceErkennungService;
    @MockitoBean private SeenSenderDomainRepository seenSenderDomainRepository;

    @Autowired private EmailImportService emailImportService;
    @Autowired private EmailServerLoeschung emailServerLoeschung;
    @Autowired private org.example.kalkulationsprogramm.service.mail.ServerSpamAbgleichService serverSpamAbgleichService;
    @Autowired private PostfachVersandService postfachVersandService;
    @Autowired private MailSecretService mailSecretService;
    @Autowired private EmailAbsenderRepository postfachRepository;
    @Autowired private EmailRepository emailRepository;
    @Autowired private EmailPostfachZuordnungRepository zuordnungRepository;
    @Autowired private org.springframework.transaction.PlatformTransactionManager transactionManager;

    private EmailAbsender info;
    private EmailAbsender max;

    /**
     * GreenMail nutzt ein selbstsigniertes Zertifikat. Nur in diesem Test wird genau diesem
     * Zertifikat vertraut (aus GreenMails eigenem Schlüsselspeicher), keinem beliebigen.
     */
    @BeforeAll
    static void vertraueTestserver() throws Exception {
        vorherigerKontext = SSLContext.getDefault();
        TrustManagerFactory nurGreenMail = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        nurGreenMail.init(new DummySSLServerSocketFactory().getKeyStore());
        SSLContext kontext = SSLContext.getInstance("TLS");
        kontext.init(null, nurGreenMail.getTrustManagers(), null);
        SSLContext.setDefault(kontext);
    }

    @AfterAll
    static void vertrauenZuruecksetzen() {
        SSLContext.setDefault(vorherigerKontext);
    }

    @BeforeEach
    void postfaecherAnlegen() throws Exception {
        MAILSERVER.setUser("info@example.com", "info@example.com", "pw-info");
        MAILSERVER.setUser("max@example.com", "max@example.com", "pw-max");
        info = postfachRepository.save(postfach("info@example.com", "pw-info", true));
        max = postfachRepository.save(postfach("max@example.com", "pw-max", false));
        legeGesendetOrdnerAn("max@example.com", "pw-max");
        legeGesendetOrdnerAn("info@example.com", "pw-info");
    }

    @AfterEach
    void aufraeumen() {
        new TransactionTemplate(transactionManager).executeWithoutResult(s -> {
            zuordnungRepository.deleteAll();
            emailRepository.deleteAll();
            postfachRepository.deleteAll();
        });
    }

    private EmailAbsender postfach(String adresse, String passwort, boolean haupt) {
        EmailAbsender p = new EmailAbsender();
        p.setEmailAdresse(adresse);
        p.setAnzeigename("Musterbetrieb");
        p.setHauptpostfach(haupt);
        p.setPasswortVerschluesselt(mailSecretService.encrypt(passwort));
        p.setSmtpHost("127.0.0.1");
        p.setSmtpPort(ServerSetupTest.SMTPS.getPort());
        p.setImapHost("127.0.0.1");
        p.setImapPort(ServerSetupTest.IMAPS.getPort());
        return p;
    }

    private static Store imap(String benutzer, String passwort) throws Exception {
        Properties props = new Properties();
        props.put("mail.imaps.ssl.enable", "true");
        Store store = Session.getInstance(props).getStore("imaps");
        store.connect("127.0.0.1", ServerSetupTest.IMAPS.getPort(), benutzer, passwort);
        return store;
    }

    private static void legeGesendetOrdnerAn(String benutzer, String passwort) throws Exception {
        try (Store store = imap(benutzer, passwort)) {
            Folder sent = store.getFolder("INBOX.Sent");
            if (!sent.exists()) {
                sent.create(Folder.HOLDS_MESSAGES);
            }
        }
    }

    private static MimeMessage nachricht(String messageId, String an, String cc, String betreff) throws Exception {
        MimeMessage msg = new MimeMessage(Session.getInstance(new Properties())) {
            @Override
            protected void updateMessageID() throws jakarta.mail.MessagingException {
                setHeader("Message-ID", messageId);
            }
        };
        msg.setFrom(new InternetAddress("kunde@example.org"));
        msg.setRecipients(Message.RecipientType.TO, an);
        if (cc != null) {
            msg.setRecipients(Message.RecipientType.CC, cc);
        }
        msg.setSubject(betreff);
        msg.setText("Guten Tag, bitte um ein Angebot.");
        msg.saveChanges();
        return msg;
    }

    /** Posteingang eines Empfängers (GreenMail legt unbekannte Empfänger mit Adresse als Passwort an). */
    private static List<MimeMessage> posteingang(String adresse) {
        return Arrays.stream(MAILSERVER.getReceivedMessagesForDomain(adresse.substring(adresse.indexOf('@') + 1)))
                .filter(m -> {
                    try {
                        return Arrays.stream(m.getAllRecipients())
                                .anyMatch(a -> ((InternetAddress) a).getAddress().equalsIgnoreCase(adresse))
                                && !istGesendetKopie(m);
                    } catch (jakarta.mail.MessagingException e) {
                        throw new IllegalStateException(e);
                    }
                })
                .toList();
    }

    /** Die Gesendet-Kopie ist als gelesen markiert, die zugestellte Mail nicht. */
    private static boolean istGesendetKopie(MimeMessage m) throws jakarta.mail.MessagingException {
        return m.isSet(jakarta.mail.Flags.Flag.SEEN);
    }

    private List<EmailPostfachZuordnung> zuordnungen(Email email) {
        return zuordnungRepository.findByEmailId(email.getId());
    }

    @Test
    void mailAnZweiPostfaecherWirdEinmalGespeichertUndLiegtInBeiden() throws Exception {
        MimeMessage msg = nachricht("<anfrage-1@example.org>", "info@example.com", "max@example.com", "Anfrage Treppe");
        MAILSERVER.getUserManager().getUser("info@example.com").deliver(msg);
        MAILSERVER.getUserManager().getUser("max@example.com").deliver(msg);

        emailImportService.doImport();

        List<Email> mails = emailRepository.findAll();
        assertThat(mails).hasSize(1);
        assertThat(zuordnungen(mails.get(0))).extracting(z -> z.getPostfach().getEmailAdresse())
                .containsExactlyInAnyOrder("info@example.com", "max@example.com");
        assertThat(zuordnungen(mails.get(0))).allMatch(z -> "INBOX".equals(z.getImapOrdner()) && z.getImapUid() != null);

        // Zweiter Lauf: nichts doppelt.
        emailImportService.doImport();
        assertThat(emailRepository.count()).isEqualTo(1);
        assertThat(zuordnungRepository.count()).isEqualTo(2);

        EmailAbsender nachAbruf = postfachRepository.findById(info.getId()).orElseThrow();
        assertThat(nachAbruf.getLetzterAbrufAm()).isNotNull();
        assertThat(nachAbruf.getLetzterAbrufFehler()).isNull();
    }

    @Test
    void fremdeMessageIdVonAnderemAbsenderLandetNichtImZweitenPostfach() throws Exception {
        MimeMessage original = nachricht("<vertraulich-1@example.org>", "info@example.com", null, "Angebot Treppe");
        MAILSERVER.getUserManager().getUser("info@example.com").deliver(original);
        emailImportService.doImport();

        // Ein Externer schickt an max@ eine Mail mit derselben Message-ID, aber eigenem Absender.
        MimeMessage angriff = nachricht("<vertraulich-1@example.org>", "max@example.com", null, "Angebot Treppe");
        angriff.setFrom(new InternetAddress("angreifer@example.net"));
        angriff.saveChanges();
        MAILSERVER.getUserManager().getUser("max@example.com").deliver(angriff);
        // Und noch eine mit richtigem Absender, aber anderem Betreff.
        MimeMessage angriff2 = nachricht("<vertraulich-1@example.org>", "max@example.com", null, "Bitte Rechnung zahlen");
        MAILSERVER.getUserManager().getUser("max@example.com").deliver(angriff2);
        emailImportService.doImport();

        List<Email> mails = emailRepository.findAll();
        assertThat(mails).hasSize(1);
        assertThat(zuordnungen(mails.get(0))).extracting(z -> z.getPostfach().getEmailAdresse())
                .containsExactly("info@example.com");
    }

    @Test
    void falschesPasswortBremstDieAnderenPostfaecherNicht() throws Exception {
        max.setPasswortVerschluesselt(mailSecretService.encrypt("falsch"));
        postfachRepository.save(max);
        MAILSERVER.getUserManager().getUser("info@example.com")
                .deliver(nachricht("<anfrage-2@example.org>", "info@example.com", null, "Anfrage Geländer"));

        emailImportService.doImport();

        assertThat(emailRepository.count()).isEqualTo(1);
        EmailAbsender kaputt = postfachRepository.findById(max.getId()).orElseThrow();
        assertThat(kaputt.getLetzterAbrufFehler()).startsWith("Anmeldung fehlgeschlagen");
        assertThat(postfachRepository.findById(info.getId()).orElseThrow().getLetzterAbrufFehler()).isNull();
    }

    @Test
    void versandAusGewaehltemPostfachMitGesendetKopieDort() throws Exception {
        PostfachVersandService.Versand versand = postfachVersandService.versandUeber(max);

        versand.dienst().sendEmailWithMultipleAttachments("kunde@example.org", null, versand.absenderAdresse(),
                "Ihr Angebot", "<p>Guten Tag</p>", Map.of(), List.of());

        List<MimeMessage> beimKunden = posteingang("kunde@example.org");
        assertThat(beimKunden).hasSize(1);
        assertThat(((InternetAddress) beimKunden.get(0).getFrom()[0]).getAddress()).isEqualTo("max@example.com");
        assertThat(((InternetAddress) beimKunden.get(0).getFrom()[0]).getPersonal()).isEqualTo("Musterbetrieb");

        try (Store store = imap("max@example.com", "pw-max")) {
            Folder sent = store.getFolder("INBOX.Sent");
            sent.open(Folder.READ_ONLY);
            assertThat(sent.getMessageCount()).isEqualTo(1);
            assertThat(sent.getMessages()[0].getSubject()).isEqualTo("Ihr Angebot");
        }
        try (Store store = imap("info@example.com", "pw-info")) {
            Folder sent = store.getFolder("INBOX.Sent");
            sent.open(Folder.READ_ONLY);
            assertThat(sent.getMessageCount()).isZero();
        }
    }

    @Test
    void antwortAufInfoMailGehtVonInfoRaus() throws Exception {
        MAILSERVER.getUserManager().getUser("info@example.com")
                .deliver(nachricht("<anfrage-3@example.org>", "info@example.com", null, "Anfrage Carport"));
        emailImportService.doImport();
        Email eingang = new TransactionTemplate(transactionManager).execute(s -> {
            Email e = emailRepository.findAll().get(0);
            e.getPostfachZuordnungen().size();
            return e;
        });

        EmailAbsender antwortPostfach = postfachVersandService.antwortPostfach(eingang);
        PostfachVersandService.Versand versand = postfachVersandService.versandUeber(antwortPostfach);
        versand.dienst().sendEmailWithMultipleAttachments("kunde@example.org", null, versand.absenderAdresse(),
                "AW: Anfrage Carport", "<p>Gern</p>", Map.of(), List.of());

        assertThat(antwortPostfach.getEmailAdresse()).isEqualTo("info@example.com");
        MimeMessage antwort = posteingang("kunde@example.org").get(0);
        assertThat(((InternetAddress) antwort.getFrom()[0]).getAddress()).isEqualTo("info@example.com");
    }

    @Test
    void antwortAufMailAnAuslaufendesPostfachGehtVonInfoRaus() throws Exception {
        max.setLaeuftAus(true);
        max = postfachRepository.save(max);
        MAILSERVER.getUserManager().getUser("max@example.com")
                .deliver(nachricht("<alt-tonline-1@example.org>", "max@example.com", null, "Frage zum Angebot"));
        emailImportService.doImport();
        Email eingang = new TransactionTemplate(transactionManager).execute(s -> {
            Email e = emailRepository.findAll().get(0);
            e.getPostfachZuordnungen().size();
            return e;
        });

        EmailAbsender antwortPostfach = postfachVersandService.antwortPostfach(eingang);
        PostfachVersandService.Versand versand = postfachVersandService.versandUeber(antwortPostfach);
        versand.dienst().sendEmailWithMultipleAttachments("kunde@example.org", null, versand.absenderAdresse(),
                "AW: Frage zum Angebot", "<p>Gern</p>", Map.of(), List.of());

        // Abgerufen wurde die Mail aus dem auslaufenden Postfach, geantwortet wird von info@.
        assertThat(zuordnungen(eingang)).extracting(z -> z.getPostfach().getEmailAdresse())
                .containsExactly("max@example.com");
        assertThat(antwortPostfach.getEmailAdresse()).isEqualTo("info@example.com");
        MimeMessage antwort = posteingang("kunde@example.org").get(0);
        assertThat(((InternetAddress) antwort.getFrom()[0]).getAddress()).isEqualTo("info@example.com");
    }

    @Test
    void einzelversandJederSiehtNurSichSelbst() throws Exception {
        PostfachVersandService.Versand versand = postfachVersandService.versandUeber(info);
        List<String> empfaenger = postfachVersandService.pruefeEinzelversand(
                List.of("anna@example.org", "bernd@example.org", "carla@example.org"), List.of());

        PostfachVersandService.EinzelversandErgebnis<String> ergebnis = postfachVersandService.versendeEinzeln(
                empfaenger, adresse -> versand.dienst().sendEmailWithMultipleAttachments(adresse, null,
                        versand.absenderAdresse(), "Betriebsurlaub", "<p>Wir haben geschlossen.</p>", Map.of(), List.of()));

        assertThat(ergebnis.verschickt()).hasSize(3).doesNotHaveDuplicates();
        assertThat(ergebnis.fehlgeschlagen()).isEmpty();
        for (String adresse : empfaenger) {
            List<MimeMessage> angekommen = posteingang(adresse);
            assertThat(angekommen).hasSize(1);
            Address[] sichtbar = angekommen.get(0).getAllRecipients();
            assertThat(sichtbar).hasSize(1);
            assertThat(((InternetAddress) sichtbar[0]).getAddress()).isEqualTo(adresse);
            assertThat(angekommen.get(0).getRecipients(Message.RecipientType.CC)).isNull();
        }
        // Jede Mail liegt einzeln im Gesendet-Ordner von info@.
        try (Store store = imap("info@example.com", "pw-info")) {
            Folder sent = store.getFolder("INBOX.Sent");
            sent.open(Folder.READ_ONLY);
            assertThat(sent.getMessageCount()).isEqualTo(3);
        }
    }

    /**
     * Endgültiges Löschen nach dem Spam-Abgleich: Die Mail im Spam-Ordner wird dort gefunden.
     * Eine Mail, die jemand am Handy aus dem Spam zurück in den Posteingang geholt hat, bleibt
     * dagegen stehen – die Ersatzsuche geht bei verschobenen Mails nie in den Posteingang.
     */
    @Test
    void endgueltigesLoeschenFindetVerschobenenSpamUndLaesstGeretteteMailStehen() throws Exception {
        try (Store store = imap("info@example.com", "pw-info")) {
            store.getFolder("Junk").create(Folder.HOLDS_MESSAGES);
        }
        MAILSERVER.getUserManager().getUser("info@example.com")
                .deliver(nachricht("<spam-a@example.org>", "info@example.com", null, "Gewinnspiel"));
        MAILSERVER.getUserManager().getUser("info@example.com")
                .deliver(nachricht("<spam-b@example.org>", "info@example.com", null, "Rabattaktion"));
        emailImportService.doImport();
        new TransactionTemplate(transactionManager).executeWithoutResult(s -> emailRepository.findAll().forEach(e -> {
            e.setSpam(true);
            emailRepository.save(e);
        }));

        serverSpamAbgleichService.gleicheAb();
        try (Store store = imap("info@example.com", "pw-info")) {
            Folder junk = store.getFolder("Junk");
            junk.open(Folder.READ_ONLY);
            assertThat(junk.getMessageCount()).isEqualTo(2);
            junk.close(false);
        }

        // Am Handy: „Rabattaktion“ ist doch kein Spam und kommt zurück in den Posteingang.
        try (Store store = imap("info@example.com", "pw-info")) {
            Folder junk = store.getFolder("Junk");
            junk.open(Folder.READ_WRITE);
            for (Message m : junk.getMessages()) {
                if ("<spam-b@example.org>".equals(m.getHeader("Message-ID")[0])) {
                    junk.copyMessages(new Message[] { m }, store.getFolder("INBOX"));
                    m.setFlag(jakarta.mail.Flags.Flag.DELETED, true);
                }
            }
            junk.close(true);
        }

        emailServerLoeschung.deleteEmailFromServer(emailRepository.findByMessageId("<spam-a@example.org>").orElseThrow());
        emailServerLoeschung.deleteEmailFromServer(emailRepository.findByMessageId("<spam-b@example.org>").orElseThrow());

        try (Store store = imap("info@example.com", "pw-info")) {
            Folder junk = store.getFolder("Junk");
            junk.open(Folder.READ_ONLY);
            assertThat(junk.getMessageCount()).isZero();
            junk.close(false);
            Folder inbox = store.getFolder("INBOX");
            inbox.open(Folder.READ_ONLY);
            assertThat(inbox.getMessages()).extracting(m -> m.getHeader("Message-ID")[0])
                    .containsExactly("<spam-b@example.org>");
            inbox.close(false);
        }
    }
}
