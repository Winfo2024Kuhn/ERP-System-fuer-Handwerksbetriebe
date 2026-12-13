package org.example.kalkulationsprogramm.controller;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungService;
import org.example.kalkulationsprogramm.service.einordnung.HandEntscheidung;
import org.example.kalkulationsprogramm.service.einordnung.OrdnerVerschiebung;
import org.example.kalkulationsprogramm.service.mail.SichtbareEmails;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * Knöpfe der Einordnung im E-Mail-Center: Spam / kein Spam, Newsletter, Absender sperren und
 * Verschieben zwischen Posteingang, Newsletter, Spam und Papierkorb. Alles läuft über den
 * Einordnungs-Kern ({@link EinordnungService}); gelöscht wird hier nichts.
 *
 * <p>Bearbeiten darf man nur Mails, die man im E-Mail-Center sieht ({@link SichtbareEmails});
 * andere gelten als „nicht gefunden“ (404) bzw. werden beim Verschieben still übergangen.</p>
 */
@RestController
@RequestMapping("/api/emails")
@RequiredArgsConstructor
@Validated
public class EmailEinordnungController {

    /** Höchstzahl Mails je Verschiebe-Aufruf. */
    static final int MAX_VERSCHIEBEN = 1000;
    static final String UNGUELTIGE_ID = "Diese E-Mail-Nummer ist ungültig.";

    private final SichtbareEmails sichtbareEmails;
    private final EmailRepository emailRepository;
    private final EinordnungService einordnungService;
    private final OrdnerVerschiebung ordnerVerschiebung;

    /** Ziel und Mails für „Verschieben nach …“. */
    public record MoveToFolderRequest(List<Long> ids, String targetFolder) {
    }

    @PostMapping("/{emailId}/mark-spam")
    @Transactional
    public ResponseEntity<String> markAsSpam(@PathVariable @Positive(message = UNGUELTIGE_ID) Long emailId, Authentication authentication) {
        entscheide(emailId, HandEntscheidung.SPAM, authentication);
        return ResponseEntity.ok("E-Mail als Spam markiert.");
    }

    /** Zurück in den Posteingang; hebt zusätzlich eine Sperre des Absenders auf. */
    @PostMapping("/{emailId}/mark-not-spam")
    @Transactional
    public ResponseEntity<String> markAsNotSpam(@PathVariable @Positive(message = UNGUELTIGE_ID) Long emailId, Authentication authentication) {
        entscheide(emailId, HandEntscheidung.KEIN_SPAM, authentication);
        return ResponseEntity.ok("E-Mail als kein Spam markiert.");
    }

    @PostMapping("/{emailId}/mark-not-newsletter")
    @Transactional
    public ResponseEntity<String> markAsNotNewsletter(@PathVariable @Positive(message = UNGUELTIGE_ID) Long emailId,
            Authentication authentication) {
        entscheide(emailId, HandEntscheidung.KEIN_NEWSLETTER, authentication);
        return ResponseEntity.ok("E-Mail in den Posteingang verschoben.");
    }

    @PostMapping("/{emailId}/confirm-newsletter")
    @Transactional
    public ResponseEntity<String> confirmNewsletter(@PathVariable @Positive(message = UNGUELTIGE_ID) Long emailId,
            Authentication authentication) {
        entscheide(emailId, HandEntscheidung.NEWSLETTER, authentication);
        return ResponseEntity.ok("Newsletter bestätigt.");
    }

    /**
     * Sperrt den Absender: seine sichtbaren Mails gehen nach Spam, künftige landen dort direkt.
     * Gelöscht wird nichts; geschützte und zugeordnete Mails bleiben im Posteingang.
     */
    @PostMapping("/{emailId}/block-sender")
    @Transactional
    public ResponseEntity<String> blockSender(@PathVariable @Positive(message = UNGUELTIGE_ID) Long emailId, Authentication authentication) {
        Email email = findeSichtbar(emailId, authentication);
        String absender = email.getFromAddress();
        if (absender == null || absender.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Diese E-Mail hat keinen Absender.");
        }
        int verschoben = einordnungService.sperreAbsender(email, sichtbareEmails.sichtbarFuer(authentication),
                nutzer(authentication));
        return ResponseEntity.ok("Absender gesperrt, " + verschoben + " E-Mails nach Spam verschoben.");
    }

    /**
     * Verschiebt Mails nach {@code inbox}, {@code spam}, {@code newsletter} oder {@code trash}
     * (siehe {@link OrdnerVerschiebung}). Mails aus nicht sichtbaren Postfächern werden still
     * übergangen und zählen nicht als verschoben.
     */
    @PostMapping("/bulk/move-to-folder")
    @Transactional
    public ResponseEntity<Map<String, Integer>> moveToFolder(@RequestBody(required = false) MoveToFolderRequest req,
            Authentication authentication) {
        if (req == null || req.ids() == null || req.targetFolder() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte E-Mails und Ziel-Ordner angeben.");
        }
        OrdnerVerschiebung.Ziel ziel = OrdnerVerschiebung.Ziel.von(req.targetFolder())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Diesen Ordner gibt es nicht."));
        if (req.ids().size() > MAX_VERSCHIEBEN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Bitte höchstens " + MAX_VERSCHIEBEN + " E-Mails auf einmal verschieben.");
        }
        List<Long> ids = req.ids().stream().filter(Objects::nonNull).distinct().toList();
        List<Email> sichtbare = emailRepository.findAllById(ids).stream()
                .filter(sichtbareEmails.sichtbarFuer(authentication))
                .toList();
        int verschoben = ordnerVerschiebung.verschiebe(sichtbare, ziel, nutzer(authentication));
        return ResponseEntity.ok(Map.of("moved", verschoben));
    }

    private void entscheide(Long emailId, HandEntscheidung entscheidung, Authentication authentication) {
        einordnungService.entscheideVonHand(findeSichtbar(emailId, authentication), entscheidung,
                nutzer(authentication));
    }

    private Email findeSichtbar(Long emailId, Authentication authentication) {
        return sichtbareEmails.findeSichtbar(emailId, authentication)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "E-Mail nicht gefunden."));
    }

    private static String nutzer(Authentication authentication) {
        return authentication == null ? null : authentication.getName();
    }
}
