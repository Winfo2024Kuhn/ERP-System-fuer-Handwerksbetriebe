package org.example.kalkulationsprogramm.service.mail;

import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;

/**
 * Erkennt eigene Adressen: die Adresse oder der Login eines Postfachs sowie Versand-Zugang,
 * Abruf-Zugang und Absender-Adresse aus den Einstellungen. Solche Adressen dürfen nie auf die
 * Sperrliste – sonst landen die eigenen Mails im Spam.
 */
@Component
@RequiredArgsConstructor
public class EigeneAdressen {

    private final EmailAbsenderRepository postfaecher;
    private final SystemSettingsService einstellungen;

    /** {@code true}, wenn die Adresse (Groß-/Kleinschreibung egal) zum eigenen Betrieb gehört. */
    public boolean istEigene(String adresse) {
        if (!StringUtils.hasText(adresse)) {
            return false;
        }
        String gesucht = adresse.trim();
        for (String eigene : new String[] { einstellungen.getSmtpUsername(), einstellungen.getImapUsername(),
                einstellungen.getMailFromAddress() }) {
            if (StringUtils.hasText(eigene) && gesucht.equalsIgnoreCase(eigene.trim())) {
                return true;
            }
        }
        return postfaecher.existsByEmailAdresseIgnoreCase(gesucht) || postfaecher.existsByBenutzernameIgnoreCase(gesucht);
    }
}
