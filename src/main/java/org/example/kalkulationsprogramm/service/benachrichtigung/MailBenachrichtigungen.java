package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.service.EmailGelesenService;
import org.example.kalkulationsprogramm.service.GelesenStand;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Die Mail-Quellen der Glocke: ungelesene Mails im Posteingang und in den Ordnern Projekte,
 * Angebote, Lieferanten, Spam und Newsletter. Gezählt wird nur, was der Benutzer sieht (Postfach-
 * Sichtbarkeit) und selbst noch nicht gelesen hat („gelesen“ gilt pro Person). Die Einträge sind
 * {@link Email}s – erledigen heißt für {@link BenachrichtigungService}: als gelesen markieren.
 * Jede Quelle läuft in der Transaktion, die {@link BenachrichtigungService} je Quelle öffnet.
 */
@Component
@RequiredArgsConstructor
public class MailBenachrichtigungen {

    private static final int ANZEIGE_LIMIT = 3;
    private static final String POSTEINGANG = "inbox";

    private final EmailRepository emailRepository;
    private final PostfachSichtbarkeitService postfachSichtbarkeitService;
    private final EmailGelesenService emailGelesenService;

    /**
     * Die Mail-Quellen in Anzeige-Reihenfolge – noch nicht geladen. Lässt sich nicht ermitteln,
     * welche Mails der Benutzer sieht, gibt es keine (lieber nichts zeigen als Betreff und Absender
     * aus fremden Postfächern).
     */
    List<BenachrichtigungService.QuellenAufruf> quellen(Authentication authentication) {
        Predicate<Email> ungelesen = ungeleseneSichtbareMails(authentication);
        if (ungelesen == null) {
            return List.of();
        }
        return List.of(
                new BenachrichtigungService.QuellenAufruf("EMAILS", () -> posteingang(ungelesen)),
                new BenachrichtigungService.QuellenAufruf("EMAILS_PROJECTS", () -> ordner(
                        emailRepository.findProjectEmails(), ungelesen, "EMAILS_PROJECTS",
                        "Ungelesene Projekt-E-Mails", "projects")),
                new BenachrichtigungService.QuellenAufruf("EMAILS_OFFERS", () -> ordner(
                        emailRepository.findAnfrageEmails(), ungelesen, "EMAILS_OFFERS",
                        "Ungelesene Angebots-E-Mails", "offers")),
                new BenachrichtigungService.QuellenAufruf("EMAILS_SUPPLIERS", () -> ordner(
                        emailRepository.findLieferantEmails(), ungelesen, "EMAILS_SUPPLIERS",
                        "Ungelesene Lieferanten-E-Mails", "suppliers")),
                new BenachrichtigungService.QuellenAufruf("EMAILS_SPAM", () -> ordner(
                        emailRepository.findSpamOrdner(), ungelesen, "EMAILS_SPAM", "Ungelesene Spam-E-Mails",
                        "spam")),
                new BenachrichtigungService.QuellenAufruf("EMAILS_NEWSLETTER", () -> ordner(
                        emailRepository.findNewsletterOrdner(), ungelesen, "EMAILS_NEWSLETTER",
                        "Ungelesene Newsletter", "newsletter")));
    }

    /** Posteingang ohne die Mails, die noch keinem Vorgang zugeordnet sind. */
    private BenachrichtigungService.Quelle<?> posteingang(Predicate<Email> ungelesen) {
        Set<Long> nichtZugeordnet = emailRepository.findUnassigned().stream()
                .map(Email::getId)
                .collect(Collectors.toSet());
        List<Email> offen = emailRepository.findInboxFiltered().stream()
                .filter(e -> !nichtZugeordnet.contains(e.getId()))
                .filter(ungelesen)
                .sorted(Comparator.comparing(Email::getSentAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        return mailQuelle("EMAILS", "Ungelesene E-Mails", POSTEINGANG, offen);
    }

    /**
     * Selbst gesendete E-Mails (OUT) tauchen in den Ordnern Projekte/Angebote/Lieferanten sowie
     * Spam/Newsletter mit auf, weil die Repo-Queries dort nicht nach Direction filtern. Für die
     * Glocke zählen nur eingehende, ungelesene Mails – sonst klingelt es bei jeder eigenen Antwort.
     */
    private static BenachrichtigungService.Quelle<?> ordner(List<Email> mails, Predicate<Email> ungelesen,
            String typ, String label, String ordner) {
        List<Email> offen = mails.stream()
                .filter(e -> e.getDirection() == EmailDirection.IN)
                .filter(e -> e.getDeletedAt() == null)
                .filter(ungelesen)
                .sorted(Comparator.comparing(Email::getSentAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        return mailQuelle(typ, label, ordner, offen);
    }

    private static BenachrichtigungService.Quelle<Email> mailQuelle(String typ, String label, String ordner,
            List<Email> ungelesen) {
        String art = BenachrichtigungService.EMAIL_ART;
        return new BenachrichtigungService.Quelle<>(typ, label, "Mail",
                offen -> ordner.equals(POSTEINGANG) ? "/emails" : "/emails/" + ordner,
                ungelesen, e -> art + ":" + e.getId(),
                e -> new BenachrichtigungEintragDto(art + ":" + e.getId(), art,
                        e.getSubject() != null ? e.getSubject() : "Kein Betreff",
                        "Von: " + (e.getFromAddress() != null ? e.getFromAddress() : "Unbekannt"),
                        e.getSentAt() != null ? e.getSentAt().toString() : "",
                        "/emails/" + ordner + "/" + e.getId()),
                ANZEIGE_LIMIT, e -> 1, true);
    }

    /**
     * Filter auf Mails, die der Benutzer sieht und selbst noch nicht gelesen hat; {@code null},
     * wenn sich das nicht ermitteln lässt (dann keine Mail-Hinweise).
     */
    private Predicate<Email> ungeleseneSichtbareMails(Authentication authentication) {
        try {
            Set<Long> verborgen = postfachSichtbarkeitService
                    .verborgeneEmailIds(postfachSichtbarkeitService.fuer(authentication));
            GelesenStand gelesen = emailGelesenService.fuer(authentication);
            return e -> !verborgen.contains(e.getId()) && gelesen.istUngelesen(e);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
