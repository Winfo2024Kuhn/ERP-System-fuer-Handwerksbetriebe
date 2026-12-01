package org.example.kalkulationsprogramm.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.util.EmailThreadTeilnehmer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;

/**
 * Findet zu einer Mail die Original-Mail, auf die sie antwortet (Thread), und übernimmt beim
 * Import deren Zuordnung. Zuerst über die Kopfzeilen {@code In-Reply-To}/{@code References},
 * sonst über den Betreff („AW:“, „RE:“, „[Ticket#…] RE:“ …) plus gemeinsamen externen Teilnehmer
 * ({@link EmailThreadTeilnehmer}). Gemeinsam genutzt vom Import ({@link EmailImportService}) und
 * den Nachläufen über alte Mails ({@link EmailNachlaeufe}), damit beide dieselben Regeln haben.
 */
@Slf4j
@Component
public class EmailThreadZuordnung {

    /**
     * Erkennungs-Pattern für Reply-/Forward-Prefixe (case-insensitive).
     * Das Leerzeichen nach dem Doppelpunkt ist optional – manche Clients schreiben
     * {@code "AW:Angebot"}. Falsche Treffer fängt die Teilnehmer-Prüfung
     * ({@link EmailThreadTeilnehmer}) ab. Wird in {@link #isReplyOrForward(String)} verwendet.
     */
    private static final String REPLY_FWD_DETECT_REGEX =
            "(?i)(aw|re|fwd|fw|wg|antw|antwort):\\s*+(?=\\S)";

    /**
     * Strip-Pattern für die Normalisierung: lockerer als das Detect-Pattern,
     * weil hier bereits feststeht, dass es sich um eine Reply handelt
     * (Aufrufer prüft vorher mit Detect-Pattern). Erlaubt deshalb auch
     * trailing-getrimmte Subjects wie {@code "RE:"} → {@code ""}.
     */
    private static final String REPLY_FWD_STRIP_REGEX =
            "(?i)(aw|re|fwd|fw|wg|antw|antwort):\\s*";

    /** Klammer-Prefix wie {@code [Ticket#1234]} oder {@code [External]} am Anfang. */
    private static final String BRACKET_PREFIX_REGEX = "\\[[^\\]]+\\]\\s*";

    private final EmailRepository emailRepository;
    private final LieferantenRepository lieferantenRepository;
    private final SystemSettingsService systemSettingsService;
    private final EmailAbsenderRepository emailAbsenderRepository;

    /**
     * Wie viele Mails vor {@code email.sentAt} der Subject-Fallback beim Live-
     * Import maximal scannt. Default 500 deckt bei normalem Mailaufkommen
     * mehrere Tage ab. Bei sehr aktiven Mailboxen über
     * {@code email.threading.subject-fallback-lookback} hochsetzen.
     */
    private final int subjectFallbackLookback;

    public EmailThreadZuordnung(EmailRepository emailRepository, LieferantenRepository lieferantenRepository,
            SystemSettingsService systemSettingsService, EmailAbsenderRepository emailAbsenderRepository,
            @Value("${email.threading.subject-fallback-lookback:500}") int subjectFallbackLookback) {
        this.emailRepository = emailRepository;
        this.lieferantenRepository = lieferantenRepository;
        this.systemSettingsService = systemSettingsService;
        this.emailAbsenderRepository = emailAbsenderRepository;
        this.subjectFallbackLookback = subjectFallbackLookback;
    }

    /**
     * Verknüpft eine gerade abgerufene Mail mit ihrer Original-Mail (Kopfzeilen, sonst Betreff) und
     * übernimmt deren Zuordnung (Projekt/Anfrage/Lieferant). Ohne Original bleibt die Mail, wie sie ist.
     */
    void verknuepfeMitOriginal(Message msg, Email email) throws MessagingException {
        // Fallback: Subject-Matching (z.B. t-online-Client setzt In-Reply-To
        // nicht zuverlässig, oder die Original-Message-ID liegt nicht in der DB).
        Email parentEmail = findParentEmail(msg);
        if (parentEmail == null) {
            parentEmail = findParentBySubject(email);
            if (parentEmail != null) {
                log.info("[EmailImport] Parent via Subject-Fallback gefunden: UID {} → Email {}",
                        email.getImapUid(), parentEmail.getId());
            }
        }
        if (parentEmail != null) {
            email.setParentEmail(parentEmail);
            uebernimmZuordnung(email, parentEmail);
        }
    }

    /**
     * Zuordnung vom Parent übernehmen, ABER: Lieferant-Domain hat Vorrang vor Projekt/Anfrage-
     * Vererbung. Grund: Lieferanten senden Rechnungen oft als Antwort auf Projekt-Threads, sollen
     * aber dem Lieferanten zugeordnet werden (nicht dem Projekt).
     */
    private void uebernimmZuordnung(Email email, Email parentEmail) {
        if ((parentEmail.getProjekt() != null || parentEmail.getAnfrage() != null)
                && ordneLieferantNachDomainZu(email)) {
            return;
        }
        if (parentEmail.getProjekt() != null) {
            email.assignToProjekt(parentEmail.getProjekt());
        } else if (parentEmail.getAnfrage() != null) {
            email.assignToAnfrage(parentEmail.getAnfrage());
        } else if (parentEmail.getLieferant() != null) {
            email.assignToLieferant(parentEmail.getLieferant());
        }
        // Bewusst KEINE Vererbung des Lieferanten vom Parent, wenn der Parent einem Projekt
        // oder einer Anfrage gehört: Wer geschrieben hat, sagt allein die Absender-Adresse (oben
        // geprüft). Antwortet der Kunde in einem Thread, in dem wir vorher einen Lieferanten
        // angeschrieben haben, wäre sein Anhang sonst eine Eingangsrechnung dieses Lieferanten.
    }

    /** Ordnet die Mail dem Lieferanten ihrer Absender-Domain zu; {@code true}, wenn es einen gibt. */
    private boolean ordneLieferantNachDomainZu(Email email) {
        String senderDomain = email.getSenderDomain();
        if (senderDomain == null && email.getFromAddress() != null && email.getFromAddress().contains("@")) {
            senderDomain = email.getFromAddress()
                    .substring(email.getFromAddress().lastIndexOf('@') + 1).toLowerCase();
        }
        if (senderDomain == null) {
            return false;
        }
        List<Lieferanten> lieferantMatches = lieferantenRepository.findByEmailDomain(senderDomain);
        if (lieferantMatches.isEmpty()) {
            return false;
        }
        email.assignToLieferant(lieferantMatches.getFirst());
        log.info("[EmailImport] Lieferant-Domain {} hat Vorrang vor Parent-Zuordnung (Projekt/Anfrage) für Mail UID {}",
                senderDomain, email.getImapUid());
        return true;
    }

    /**
     * Findet die Parent-Email anhand von In-Reply-To oder References Header.
     * Gibt die am besten passende Email zurück (In-Reply-To priorisiert).
     */
    private Email findParentEmail(Message msg) throws MessagingException {
        List<String> candidateIds = new ArrayList<>();

        // 1. In-Reply-To Header (höchste Priorität - direkte Antwort)
        String[] inReplyTo = msg.getHeader("In-Reply-To");
        if (inReplyTo != null) {
            for (String id : inReplyTo) {
                if (id != null && !id.isBlank()) {
                    candidateIds.add(id.trim());
                }
            }
        }

        // 2. References Header (Email-Thread-Kette)
        String[] references = msg.getHeader("References");
        if (references != null) {
            for (String refString : references) {
                if (refString != null) {
                    // References können mehrere IDs enthalten, getrennt durch Whitespace
                    String[] ids = refString.split("\\s+");
                    for (String id : ids) {
                        if (!id.isBlank() && !candidateIds.contains(id.trim())) {
                            candidateIds.add(id.trim());
                        }
                    }
                }
            }
        }

        if (candidateIds.isEmpty()) {
            return null;
        }

        // In DB nach diesen Message-IDs suchen
        List<Email> foundParents = emailRepository.findByMessageIdIn(candidateIds);

        if (foundParents.isEmpty()) {
            return null;
        }

        // Priorisiere In-Reply-To Match (erste candidateId)
        for (String candidateId : candidateIds) {
            for (Email parent : foundParents) {
                if (candidateId.equals(parent.getMessageId())) {
                    return parent;
                }
            }
        }

        // Fallback: Neueste aus References
        return foundParents.getFirst();
    }

    /**
     * Subject-basiertes Fallback-Matching beim Live-Import: greift, wenn
     * {@link #findParentEmail(Message)} kein Header-Match liefert (Client setzt
     * {@code In-Reply-To} nicht, oder Original-Mail liegt ohne passende
     * Message-ID in der DB).
     *
     * <p>Verwendet dieselbe Normalisierung wie der Startup-Backfill
     * ({@link #normalizeSubject(String)} + {@link #isReplyOrForward(String)}),
     * scannt aber nur die {@link #subjectFallbackLookback} jüngsten Mails
     * vor {@code email.sentAt}, damit der Import nicht über die gesamte
     * Mailbox läuft.
     *
     * <p>Self-Match-Schutz: bei reimportierten Mails kann ein Kandidat
     * dieselbe ID haben — wird explizit ausgeschlossen.
     */
    Email findParentBySubject(Email email) {
        if (email == null || email.getSubject() == null || email.getSentAt() == null) {
            return null;
        }
        if (!isReplyOrForward(email.getSubject())) {
            return null;
        }
        String normalized = normalizeSubject(email.getSubject());
        if (normalized.isBlank()) {
            return null;
        }
        List<Email> candidates = emailRepository.findRecentBefore(
                email.getSentAt(),
                PageRequest.of(0, subjectFallbackLookback));
        Set<String> eigeneAdressen = null;
        Email best = null;
        for (Email candidate : candidates) {
            if (candidate.getSubject() == null || candidate.getSentAt() == null) {
                continue;
            }
            if (email.getId() != null && email.getId().equals(candidate.getId())) {
                continue;
            }
            if (!normalized.equals(normalizeSubject(candidate.getSubject()))) {
                continue;
            }
            if (eigeneAdressen == null) {
                eigeneAdressen = eigeneAdressen();
            }
            if (!EmailThreadTeilnehmer.gehoertZumGespraech(email, candidate, eigeneAdressen)) {
                continue;
            }
            if (best == null || candidate.getSentAt().isAfter(best.getSentAt())) {
                best = candidate;
            }
        }
        return best;
    }

    /** Eigene Adressen: Absender gesendeter Mails, alle Postfächer sowie die Postfach-Logins. */
    Set<String> eigeneAdressen() {
        Set<String> eigene = new HashSet<>(emailRepository.findDistinctFromAddressesByDirection(EmailDirection.OUT));
        eigene.addAll(EmailThreadTeilnehmer.adressen(
                systemSettingsService.getImapUsername(), systemSettingsService.getSmtpUsername()));
        for (EmailAbsender postfach : emailAbsenderRepository.findAll()) {
            eigene.addAll(EmailThreadTeilnehmer.adressen(postfach.getEmailAdresse(), postfach.effektiverBenutzername()));
        }
        eigene.remove(null);
        return eigene;
    }

    /**
     * Prüft ob ein Betreff eine Antwort oder Weiterleitung ist.
     *
     * <p>Toleriert führende Klammer-Tags wie {@code [Ticket#…]}:
     * sowohl {@code "RE: Foo"} als auch {@code "[Ticket#1] RE: Foo"} und
     * {@code "RE: [Ticket#1] Foo"} werden korrekt als Reply erkannt.
     */
    static boolean isReplyOrForward(String subject) {
        if (subject == null)
            return false;
        String s = subject.trim();
        // Klammer-Tags am Anfang abschälen (z. B. "[Ticket#…] RE: …")
        while (s.startsWith("[")) {
            int end = s.indexOf(']');
            if (end < 0)
                break;
            s = s.substring(end + 1).trim();
        }
        return s.matches("(?is)^" + REPLY_FWD_DETECT_REGEX + ".*");
    }

    /**
     * Normalisiert Betreff für Subject-basiertes Thread-Matching:
     * Entfernt AW/RE/FWD/WG/Antw-Prefixe (auch wenn sie nach einem
     * {@code [Ticket#…]}-Klammer-Tag stehen) und lowercased das Ergebnis.
     *
     * <p>Klammer-Tags selbst bleiben erhalten, damit Mails zu unterschiedlichen
     * Tickets nicht fälschlich in denselben Thread fallen.
     *
     * <p>Beispiele (vereinheitlichen sich auf {@code "[ticket#1] transfer"}):
     * <ul>
     *   <li>{@code "[Ticket#1] Transfer"}</li>
     *   <li>{@code "RE: [Ticket#1] Transfer"}</li>
     *   <li>{@code "[Ticket#1] RE: Transfer"}</li>
     *   <li>{@code "AW: [Ticket#1] Re: Transfer"}</li>
     * </ul>
     */
    static String normalizeSubject(String subject) {
        if (subject == null)
            return "";
        String s = subject.trim();
        // Wechselweise Reply-Prefix am Anfang ODER nach Klammer-Tag entfernen,
        // bis sich nichts mehr ändert. So werden auch mehrfach verschachtelte
        // Kombinationen ("RE: [Ticket#1] AW: …") sauber aufgelöst.
        String prev;
        do {
            prev = s;
            // 1) Reply-Prefix direkt am Anfang: "RE: rest"
            s = s.replaceFirst("(?i)^" + REPLY_FWD_STRIP_REGEX, "").trim();
            // 2) Reply-Prefix unmittelbar nach einem Klammer-Tag: "[Ticket#1] RE: rest"
            //    Ersetze nur den Reply-Prefix, behalte das Klammer-Tag.
            s = s.replaceFirst(
                    "(?i)^(" + BRACKET_PREFIX_REGEX + ")" + REPLY_FWD_STRIP_REGEX,
                    "$1").trim();
        } while (!s.equals(prev));
        return s.toLowerCase();
    }
}
