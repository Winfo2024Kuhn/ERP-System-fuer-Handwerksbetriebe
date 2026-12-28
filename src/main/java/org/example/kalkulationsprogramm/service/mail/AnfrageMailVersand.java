package org.example.kalkulationsprogramm.service.mail;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.function.Supplier;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.service.EmailOutboundPersistenceService;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.einordnung.AbsenderAnzeigename;
import org.example.kalkulationsprogramm.util.EmailHtmlSanitizer;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Verschickt eine fertige System-Mail zu einer Anfrage (Absender und Signatur für automatische Mails) und legt sie
 * im Verlauf der Anfrage ab. Gemeinsamer Weg für die Eingangsbestätigung ({@code AnfrageBestaetigungVersandService})
 * und den freigegebenen Zugang ({@code service/anfragezugang}). Wirft nie; im Log steht nur die Art von Fehler und Ursache, weil
 * Meldungen des Mailservers Adressen enthalten können.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnfrageMailVersand {

    /**
     * Der IMAP-Import schreibt jede Minute in dieselbe E-Mail-Tabelle; kollidiert das Ablegen mit seinen Sperren,
     * wird es wiederholt.
     */
    private static final int MAX_SPEICHER_VERSUCHE = 3;

    private final SystemSettingsService systemSettingsService;
    private final EmailSignatureService emailSignatureService;
    private final SmtpVersandFabrik versandFabrik;
    private final EmailOutboundPersistenceService outboundPersistenceService;

    /** Pause zwischen den Speicherversuchen (wächst je Versuch). Paketsichtbar, damit Tests nicht warten. */
    long retryPauseMillis = 2_000L;

    /**
     * @param html                   Text ohne Signatur
     * @param automatischeBestaetigung zählt nicht als Antwort an den Kunden und sperrt das Löschen der Anfrage nicht
     * @param zeitlimit              gilt je Schritt beim SMTP-Server (Verbinden, Lesen, Schreiben), nicht für den ganzen
     *                               Versand und nicht für die Kopie nach „Gesendet“ oder das Ablegen; {@code null} = ohne Grenze
     */
    public record Mail(String empfaenger, String betreff, String html, boolean automatischeBestaetigung, Duration zeitlimit) {

        public Mail(String empfaenger, String betreff, String html) {
            this(empfaenger, betreff, html, false, null);
        }

        public Mail alsAutomatischeBestaetigung() {
            return new Mail(empfaenger, betreff, html, true, zeitlimit);
        }

        /** Für Mails, auf die ein Nutzer im Browser wartet; begrenzt nur die einzelnen SMTP-Schritte. */
        public Mail mitZeitlimit(Duration limit) {
            return new Mail(empfaenger, betreff, html, automatischeBestaetigung, limit);
        }
    }

    /** @return {@code true}, wenn der Mailserver die Mail angenommen hat */
    public boolean versende(Anfrage anfrage, Mail mail) {
        try {
            if (!systemSettingsService.isSmtpConfigured()) {
                log.warn("Mail zu Anfrage {} nicht verschickt: SMTP ist nicht konfiguriert", anfrage.getId());
                return false;
            }
            String html = emailSignatureService.appendSystemSignatureIfConfigured(mail.html());
            String absender = systemSettingsService.getMailFromAddress();
            String absenderName = systemSettingsService.getMailAbsenderName();
            String messageId = smtp(absenderName, mail.zeitlimit())
                    .sendEmailAndReturnMessageId(mail.empfaenger(), null, absender, mail.betreff(), html, null, null);
            legeAb(anfrage, messageId, () -> ausgangsmail(anfrage, mail, absender, absenderName, html, messageId));
            log.info("Mail zu Anfrage {} verschickt", anfrage.getId());
            return true;
        } catch (Exception e) {
            log.error("Mail zu Anfrage {} nicht verschickt ({}, Ursache {})", anfrage.getId(), e.getClass().getSimpleName(),
                    e.getCause() == null ? "unbekannt" : e.getCause().getClass().getSimpleName());
            return false;
        }
    }

    private EmailService smtp(String absenderName, Duration zeitlimit) {
        EmailService smtp = versandFabrik.ausSystemEinstellungen().mitAbsenderName(absenderName);
        return zeitlimit == null ? smtp : smtp.mitZeitlimit(zeitlimit);
    }

    /**
     * Legt die Mail als gesendete Mail der Anfrage ab. Dieser Eintrag ist der einzige verlässliche Nachweis: Manche
     * Anbieter (T-Online) legen per SMTP verschickte Mails nicht in „Gesendet“ ab, der IMAP-Abruf holt sie also nicht
     * nach. Doppelte Einträge verhindert der eindeutige Index auf der Message-ID. Fehler werden nach dem letzten
     * Versuch nur protokolliert, denn die Mail ist schon beim Empfänger.
     *
     * @param ausgangsmail baut den Eintrag je Versuch neu, damit kein halb gespeicherter wiederverwendet wird
     */
    private void legeAb(Anfrage anfrage, String messageId, Supplier<Email> ausgangsmail) {
        if (messageId == null || messageId.isBlank()) {
            log.error("Mail zu Anfrage {} ohne Message-ID, kein Eintrag im Verlauf möglich", anfrage.getId());
            return;
        }
        for (int versuch = 1; versuch <= MAX_SPEICHER_VERSUCHE; versuch++) {
            try {
                if (!outboundPersistenceService.existsByMessageId(messageId)) {
                    outboundPersistenceService.speichereOutEmail(ausgangsmail.get());
                }
                return;
            } catch (DataIntegrityViolationException e) {
                log.info("Mail zu Anfrage {} wurde gleichzeitig schon abgelegt", anfrage.getId());
                return;
            } catch (Exception e) {
                if (versuch == MAX_SPEICHER_VERSUCHE) {
                    log.error("Mail zu Anfrage {} nach {} Versuchen nicht im Verlauf abgelegt ({})", anfrage.getId(),
                            versuch, e.getClass().getSimpleName());
                    return;
                }
                log.warn("Mail zu Anfrage {} ablegen fehlgeschlagen, Versuch {}/{} ({})", anfrage.getId(), versuch,
                        MAX_SPEICHER_VERSUCHE, e.getClass().getSimpleName());
                try {
                    Thread.sleep(retryPauseMillis * versuch);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private static Email ausgangsmail(Anfrage anfrage, Mail mail, String absender, String absenderName, String html,
            String messageId) {
        Email email = new Email();
        email.assignToAnfrage(anfrage);
        email.setMessageId(messageId);
        email.setDirection(EmailDirection.OUT);
        email.setFromAddress(absender);
        email.setFromAnzeigename(AbsenderAnzeigename.bereinige(absenderName));
        email.setRecipient(mail.empfaenger());
        email.setSubject(mail.betreff());
        email.setHtmlBody(html);
        email.setBody(EmailHtmlSanitizer.htmlToPlainText(html));
        email.setSentAt(LocalDateTime.now());
        email.setRead(true);
        // Bestätigungen sperren das Löschen der Anfrage nicht, siehe AnfrageLoeschService.loescheAnfrage.
        email.setAutomatischeBestaetigung(mail.automatischeBestaetigung());
        // Ohne IMAP-Ordner: Der Filter „Gesendet“ nutzt direction=OUT.
        return email;
    }
}
