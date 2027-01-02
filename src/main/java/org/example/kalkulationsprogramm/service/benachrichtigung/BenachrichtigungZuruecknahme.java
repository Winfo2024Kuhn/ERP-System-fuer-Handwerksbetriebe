package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.util.Collection;

import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.service.EmailGelesenService;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeit;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * „Rückgängig“ in der Glocke: holt weggeklickte Einträge für den angemeldeten Benutzer zurück. Mails werden für ihn
 * wieder ungelesen (nur, wenn er sie sieht), bei allem anderen verschwindet sein Merker. Andere Benutzer merken davon
 * nichts. Ob ein Eintrag danach wieder erscheint, entscheidet seine Quelle: Ist die Sache inzwischen getan, bleibt er
 * weg.
 */
@Service
@RequiredArgsConstructor
public class BenachrichtigungZuruecknahme {

    private final EmailRepository emailRepository;
    private final PostfachSichtbarkeitService postfachSichtbarkeitService;
    private final EmailGelesenService emailGelesenService;
    private final BenachrichtigungErledigtService erledigtService;

    /** Unbekannte und schon zurückgenommene Schlüssel stören nicht. */
    @Transactional
    public void zuruecknehmen(Collection<String> schluessel, Authentication authentication) {
        Long benutzerId = emailGelesenService.benutzerIdFuer(authentication)
                .orElseThrow(BenachrichtigungService.NichtAngemeldetException::new);
        MeldungsSchluessel.Geteilt geteilt = MeldungsSchluessel.teile(schluessel);
        if (!geteilt.mailIds().isEmpty()) {
            PostfachSichtbarkeit sicht = postfachSichtbarkeitService.fuer(authentication);
            emailGelesenService.alsUngelesenMarkieren(authentication,
                    emailRepository.findAllById(geteilt.mailIds()).stream().filter(sicht::siehtEmail).toList());
        }
        erledigtService.vergessen(benutzerId, geteilt.uebrige());
    }
}
