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
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeit;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.example.kalkulationsprogramm.service.einordnung.SpamVerdachtGrund;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Die Mail-Quellen der Glocke: ungelesene Mails im Posteingang und in den Ordnern Projekte,
 * Angebote und Lieferanten. Gezählt wird nur, was der Benutzer sieht (Postfach-
 * Sichtbarkeit) und selbst noch nicht gelesen hat („gelesen“ gilt pro Person). Die Einträge sind
 * {@link Email}s – erledigen heißt für {@link BenachrichtigungService}: als gelesen markieren.
 * Jede Quelle läuft in der Transaktion, die {@link BenachrichtigungService} je Quelle öffnet.
 *
 * <p>Spam und Newsletter klingeln nie: Was dort landet, soll niemanden stören. Die Ordner zeigen
 * ihre Zähler im E-Mail-Center. Mails mit „Vielleicht Spam“ im Posteingang haben eine eigene Spalte
 * ({@code EMAILS_SPAM_VERDACHT}) statt bei „Ungelesene E-Mails“ mitzuzählen.</p>
 */
@Component
@RequiredArgsConstructor
public class MailBenachrichtigungen {

    private static final int ANZEIGE_LIMIT = 3;
    private static final String POSTEINGANG = "inbox";
    static final String VIELLEICHT_SPAM = "EMAILS_SPAM_VERDACHT";
    private static final String NUR_VERDACHT = "?verdacht=true";

    private final EmailRepository emailRepository;
    private final PostfachSichtbarkeitService postfachSichtbarkeitService;
    private final EmailGelesenService emailGelesenService;

    /**
     * Die Mail-Quellen in Anzeige-Reihenfolge – noch nicht geladen. Lässt sich nicht ermitteln,
     * welche Mails der Benutzer sieht, gibt es keine (lieber nichts zeigen als Betreff und Absender
     * aus fremden Postfächern).
     */
    List<BenachrichtigungService.QuellenAufruf> quellen(Authentication authentication) {
        Predicate<Email> ungelesen = ungelesenUndSichtbar(authentication);
        if (ungelesen == null) {
            return List.of();
        }
        return List.of(
                new BenachrichtigungService.QuellenAufruf("EMAILS", () -> posteingang(ungelesen)),
                new BenachrichtigungService.QuellenAufruf(VIELLEICHT_SPAM, () -> vielleichtSpam(ungelesen)),
                new BenachrichtigungService.QuellenAufruf("EMAILS_PROJECTS", () -> ordner(
                        emailRepository.findProjectEmails(), ungelesen, "EMAILS_PROJECTS",
                        "Ungelesene Projekt-E-Mails", "projects")),
                new BenachrichtigungService.QuellenAufruf("EMAILS_OFFERS", () -> ordner(
                        emailRepository.findAnfrageEmails(), ungelesen, "EMAILS_OFFERS",
                        "Ungelesene Angebots-E-Mails", "offers")),
                new BenachrichtigungService.QuellenAufruf("EMAILS_SUPPLIERS", () -> ordner(
                        emailRepository.findLieferantEmails(), ungelesen, "EMAILS_SUPPLIERS",
                        "Ungelesene Lieferanten-E-Mails", "suppliers")));
    }

    /** Posteingang ohne die Mails, die noch keinem Vorgang zugeordnet sind. */
    private BenachrichtigungService.Quelle<?> posteingang(Predicate<Email> ungelesen) {
        Set<Long> nichtZugeordnet = emailRepository.findUnassigned().stream()
                .map(Email::getId)
                .collect(Collectors.toSet());
        List<Email> offen = emailRepository.findInboxFiltered().stream()
                .filter(e -> !nichtZugeordnet.contains(e.getId()))
                .filter(e -> !SpamVerdachtGrund.offen(e))
                .filter(ungelesen)
                .sorted(Comparator.comparing(Email::getSentAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        return mailQuelle("EMAILS", "Ungelesene E-Mails", POSTEINGANG, offen);
    }

    /**
     * Ungelesene Mails mit „Vielleicht Spam“ im Posteingang – eigene Spalte, damit sie nicht zwischen
     * den normalen Mails untergehen (und dort nicht doppelt zählen). Erledigen = als gelesen markieren
     * wie bei allen Mail-Spalten; der Verdacht selbst bleibt, bis jemand „Spam“/„Kein Spam“ wählt.
     */
    private BenachrichtigungService.Quelle<?> vielleichtSpam(Predicate<Email> ungelesen) {
        List<Email> offen = emailRepository.findInboxMitVerdacht().stream()
                .filter(ungelesen)
                .toList();
        String art = BenachrichtigungService.EMAIL_ART;
        return new BenachrichtigungService.Quelle<>(VIELLEICHT_SPAM, "Vielleicht Spam", "ShieldAlert",
                liste -> "/emails/inbox" + NUR_VERDACHT, offen, e -> art + ":" + e.getId(),
                e -> eintrag(e, POSTEINGANG, NUR_VERDACHT), ANZEIGE_LIMIT, e -> 1, true);
    }

    /**
     * Selbst gesendete E-Mails (OUT) tauchen in den Ordnern Projekte/Angebote/Lieferanten mit auf,
     * weil die Repo-Queries dort nicht nach Direction filtern. Für die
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
                ungelesen, e -> art + ":" + e.getId(), e -> eintrag(e, ordner, ""), ANZEIGE_LIMIT, e -> 1, true);
    }

    /**
     * @param zusatz an den Link angehängt; bei „Vielleicht Spam“ {@code ?verdacht=true}, daran ordnet das
     *               Frontend EMAIL-Einträge dieser Spalte zu
     */
    private static BenachrichtigungEintragDto eintrag(Email e, String ordner, String zusatz) {
        String art = BenachrichtigungService.EMAIL_ART;
        return new BenachrichtigungEintragDto(art + ":" + e.getId(), art,
                e.getSubject() != null ? e.getSubject() : "Kein Betreff",
                "Von: " + (e.getFromAddress() != null ? e.getFromAddress() : "Unbekannt"),
                e.getSentAt() != null ? e.getSentAt().toString() : "",
                "/emails/" + ordner + "/" + e.getId() + zusatz);
    }

    /**
     * Filter auf Mails, die der Benutzer sieht und selbst noch nicht gelesen hat; {@code null}, wenn
     * sich das nicht ermitteln lässt (dann keine Mail-Hinweise).
     */
    private Predicate<Email> ungelesenUndSichtbar(Authentication authentication) {
        try {
            PostfachSichtbarkeit sichtbarkeit = postfachSichtbarkeitService.fuer(authentication);
            Set<Long> verborgen = postfachSichtbarkeitService.verborgeneEmailIds(sichtbarkeit);
            GelesenStand gelesen = emailGelesenService.fuer(authentication);
            return e -> !verborgen.contains(e.getId()) && gelesen.istUngelesen(e);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
