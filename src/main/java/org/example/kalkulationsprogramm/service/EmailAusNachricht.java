package org.example.kalkulationsprogramm.service;

import java.time.Clock;
import java.time.ZoneId;
import java.util.Date;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.einordnung.AbsenderAnzeigename;
import org.example.kalkulationsprogramm.service.einordnung.AnbieterSpamKopfzeilen;
import org.example.kalkulationsprogramm.service.einordnung.SpamPruefer;
import org.springframework.stereotype.Component;

import com.sun.mail.imap.IMAPFolder;

import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Baut aus einer abgerufenen Nachricht die neue {@link Email}: Absender samt Anzeigename, Empfänger,
 * Antwort-an, Prüfergebnisse (SPF/DKIM/DMARC), Betreff, Datum, und erkennt Abmelde-Kopfzeile
 * (Newsletter-Merkmal) und Spam-Kennzeichnung des Anbieters für die Einordnung. Mails gesperrter Absender werden importiert und landen über die
 * Sperre im Spam ({@code EinordnungService}). Speichert nichts; läuft in der Import-Transaktion von
 * {@link EmailImportService}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmailAusNachricht {

    private static final int AUTH_RESULTS_MAX = 2000;

    private final LieferantenRepository lieferantenRepository;
    private final Clock clock;

    /**
     * Neue, noch nicht gespeicherte Mail aus der Nachricht.
     *
     * @param fallbackId {@code true}, wenn die Message-ID aus UID und Ordner gebildet wurde
     */
    Email baue(Message msg, IMAPFolder folder, String messageId, boolean fallbackId, EmailDirection direction)
            throws MessagingException {
        // Eigene Sent-Kopie? Das ERP legt jede versendete Mail zusaetzlich im
        // IMAP-Sent-Ordner ab (unabhaengiger Nachweis auf dem Provider-Server,
        // siehe SentMailArchiver). Der Regelfall ist bereits vorher erledigt: die
        // Ausgangsmail steht mit derselben Message-ID lokal in der DB, die
        // Deduplizierung greift, und das originale HTML bleibt unangetastet.
        //
        // Kommen wir hier trotzdem an, ist die Mail NICHT lokal gespeichert
        // worden — die Archivierung ist also fehlgeschlagen. Dann wird sie
        // bewusst importiert: eine Mail mit vom Server veraendertem Layout ist
        // deutlich besser als eine, die im ERP gar nicht auftaucht. Der Marker
        // dient hier als Diagnose, nicht als Filter.
        if (EmailService.ERP_ORIGIN_WERT.equals(EmailNachrichtLeser.firstHeader(msg, EmailService.ERP_ORIGIN_HEADER))) {
            log.warn("[EmailImport] Eigene Ausgangsmail {} war nicht lokal archiviert "
                    + "und wird aus dem Sent-Ordner nachgeholt — Archivierung pruefen", messageId);
        }

        // Nur beim ersten Import warnen (nach Deduplizierungsprüfung)
        // Bewusst ohne Absender und Betreff (DSGVO); die Fallback-ID enthält UID und Ordner.
        if (fallbackId) {
            log.warn("[EmailImport] Neue Email ohne Message-ID in Ordner '{}' – Fallback-ID: {}", folder.getFullName(), messageId);
        }

        Email email = new Email();
        email.setMessageId(messageId);
        email.setDirection(direction);
        email.setImapFolder(folder.getFullName());
        email.setImapUid(folder.getUID(msg));
        // Eigene gesendete Mails gelten automatisch als gelesen.
        if (direction == EmailDirection.OUT) {
            email.setRead(true);
        }

        // Absender
        Address[] fromArr = msg.getFrom();
        if (fromArr != null && fromArr.length > 0) {
            if (fromArr[0] instanceof InternetAddress ia) {
                email.setFromAddress(ia.getAddress());
                // Fremde Eingabe: bereinigt und gekürzt, Grundlage der Prüfung auf gefälschte Namen.
                email.setFromAnzeigename(AbsenderAnzeigename.bereinige(ia.getPersonal()));
            } else {
                email.setFromAddress(fromArr[0].toString());
            }
        }

        // Empfänger
        email.setRecipient(EmailNachrichtLeser.extractAddresses(msg.getRecipients(Message.RecipientType.TO)));
        email.setCc(EmailNachrichtLeser.extractAddresses(msg.getRecipients(Message.RecipientType.CC)));
        uebernimmReplyTo(msg, email);

        // Authentication-Results (SPF, DKIM, DMARC) für strukturelle Spam-Erkennung
        String authResults = EmailNachrichtLeser.joinHeaders(msg, "Authentication-Results");
        if (authResults != null && !authResults.isBlank()) {
            // Begrenzen — manche Mailserver hängen sehr lange Strings an
            email.setAuthenticationResults(authResults.length() > AUTH_RESULTS_MAX
                    ? authResults.substring(0, AUTH_RESULTS_MAX)
                    : authResults);
        }

        email.setSubject(msg.getSubject());
        // Ohne Date-Kopf gilt die Empfangszeit des Servers (Sortierung, Altbestand-Regel der Spam-Prüfung).
        Date datum = msg.getSentDate() != null ? msg.getSentDate() : msg.getReceivedDate();
        if (datum != null) {
            email.setSentAt(datum.toInstant()
                    .atZone(ZoneId.systemDefault())
                    .toLocalDateTime());
        }
        return email;
    }

    /**
     * Reply-To (für Spam-Filter: From ≠ Reply-To ist klassischer Phishing-Marker).
     * jakarta.mail.Message#getReplyTo() liefert per Spec From zurück, wenn der
     * Reply-To-Header NICHT gesetzt ist. Wir wollen aber nur den echten Header
     * persistieren, damit das Feld semantisch sauber bleibt (für ML-Features später).
     */
    private static void uebernimmReplyTo(Message msg, Email email) {
        if (EmailNachrichtLeser.firstHeader(msg, "Reply-To") == null) {
            return;
        }
        try {
            Address[] replyTo = msg.getReplyTo();
            if (replyTo != null && replyTo.length > 0 && replyTo[0] instanceof InternetAddress ria) {
                email.setReplyToAddress(ria.getAddress());
            }
        } catch (MessagingException ignored) {
            // Reply-To ist optional
        }
    }

    /**
     * Hat der Mail-Anbieter die Nachricht als Spam gekennzeichnet ({@code X-Spam-Flag},
     * {@code X-Spam-Status}, {@code X-Spam}, Microsoft-SCL)? Gespeichert wird das nicht, die Einordnung
     * bekommt es als {@code ImportHinweise.anbieterSpam} und legt den Beleg {@code ANBIETER_SPAM} ab.
     */
    /**
     * Altbestand nach der Empfangszeit des Servers (IMAP-INTERNALDATE, beim Abruf über
     * {@code FetchProfile.Item.ENVELOPE} schon mitgeladen), nicht nach der Date-Kopfzeile des Absenders.
     */
    boolean istAltbestand(Message msg) throws MessagingException {
        Date empfangen = msg.getReceivedDate();
        return SpamPruefer.istAltbestand(empfangen == null ? null : empfangen.toInstant(), clock.instant());
    }

    boolean anbieterMeldetSpam(Message msg) {
        return AnbieterSpamKopfzeilen.meldetSpam(name -> EmailNachrichtLeser.firstHeader(msg, name));
    }

    /**
     * Newsletter-Merkmal aus der Kopfzeile {@code List-Unsubscribe} – nur, wenn der Absender NICHT zu
     * einem bekannten Lieferanten gehört: Viele Lieferanten nutzen Newsletter-Tools (Mailchimp etc.),
     * die die Kopfzeile automatisch setzen, auch für Rechnungen und Geschäftskorrespondenz.
     *
     * @return {@code true}, wenn die Einordnung die Abmelde-Kopfzeile berücksichtigen soll
     */
    boolean hatAbmeldeKopf(Message msg, Email email) throws MessagingException {
        String[] listUnsubscribe = msg.getHeader("List-Unsubscribe");
        if (listUnsubscribe == null || listUnsubscribe.length == 0) {
            return false;
        }
        boolean isLieferantDomain = false;
        if (email.getFromAddress() != null && email.getFromAddress().contains("@")) {
            String domain = email.getFromAddress()
                    .substring(email.getFromAddress().lastIndexOf('@') + 1).toLowerCase();
            isLieferantDomain = lieferantenRepository.existsByEmailDomain(domain);
        }
        if (isLieferantDomain) {
            log.info("[EmailImport] List-Unsubscribe Header ignoriert für Lieferanten-Mail UID {}",
                    email.getImapUid());
        }
        return !isLieferantDomain;
    }
}
