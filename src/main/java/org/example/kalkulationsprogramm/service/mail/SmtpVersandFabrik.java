package org.example.kalkulationsprogramm.service.mail;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Baut einen {@link EmailService} aus den SMTP-Zugangsdaten der System-Einstellungen, mit Kopie in
 * den Ordner „Gesendet“ ({@link SentMailArchiver}). Als Bean, damit Dienste den Versand im Test
 * ohne echten Mail-Server ersetzen können.
 *
 * <p>Je Aufruf ein neuer Dienst: Die Zugangsdaten können sich in der Oberfläche jederzeit ändern.
 * Andere Stellen bauen ihren {@code EmailService} noch selbst (z. B. {@code PostfachVersandService},
 * {@code AnfrageBestaetigungVersandService}); neue Versandwege nutzen diese Fabrik.</p>
 */
@Component
@RequiredArgsConstructor
public class SmtpVersandFabrik {

    private final SystemSettingsService systemSettingsService;
    private final SentMailArchiver sentMailArchiver;

    public EmailService ausSystemEinstellungen() {
        return new EmailService(
                systemSettingsService.getSmtpHost(),
                systemSettingsService.getSmtpPort(),
                systemSettingsService.getSmtpUsername(),
                systemSettingsService.getSmtpPassword())
                .mitSentKopie(sentMailArchiver);
    }
}
