package org.example.kalkulationsprogramm.service.mail;

import java.util.Optional;
import java.util.function.Predicate;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Gemeinsamer Baustein für die Rechteprüfung „darf der Benutzer diese Mail bearbeiten?“.
 *
 * <p>Bearbeiten darf man nur Mails, die man im E-Mail-Center sieht
 * ({@code PostfachSichtbarkeit#siehtEmail}). Eine nicht sichtbare Mail gilt nach außen als
 * „gibt es nicht“ (404), damit niemand über fremde Postfächer etwas erfährt.</p>
 */
@Component
@RequiredArgsConstructor
public class SichtbareEmails {

    private final EmailRepository emailRepository;
    private final PostfachSichtbarkeitService postfachSichtbarkeitService;

    /** Mail, die der Benutzer sieht – sonst leer. */
    public Optional<Email> findeSichtbar(Long id, Authentication authentication) {
        if (id == null) {
            return Optional.empty();
        }
        return emailRepository.findById(id).filter(sichtbarFuer(authentication));
    }

    /** Prüfung „sieht der Benutzer diese Mail?“ – einmal je Anfrage ermittelt, für Listen und Massenläufe. */
    public Predicate<Email> sichtbarFuer(Authentication authentication) {
        return postfachSichtbarkeitService.fuer(authentication)::siehtEmail;
    }
}
