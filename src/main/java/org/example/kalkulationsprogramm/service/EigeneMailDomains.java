package org.example.kalkulationsprogramm.service;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.util.FreemailDomains;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Die Firmen-Domains des eigenen Betriebs: die Domains aller eigenen Absender-Postfächer
 * ({@code email_absender}, auch inaktiver). Sie zählen nie als Domain eines Lieferanten – sonst würde
 * ein Lieferanten-Ansprechpartner, der versehentlich mit einer eigenen Adresse angelegt ist, jede
 * interne Mail zur Lieferantenpost machen. Die genaue Adresse darf trotzdem einem Lieferanten gehören.
 * Freemail-Domains fallen weg, die zählen ohnehin nie als Domain.
 */
@Component
@RequiredArgsConstructor
public class EigeneMailDomains {

    private final EmailAbsenderRepository absenderRepository;

    /** Eine Abfrage; klein geschrieben, ohne Freemail und ungültige Adressen. */
    public Set<String> alle() {
        Set<String> domains = new HashSet<>();
        for (String adresse : absenderRepository.findeAlleAdressen()) {
            if (adresse == null) {
                continue;
            }
            String text = adresse.trim().toLowerCase(Locale.ROOT);
            int at = text.lastIndexOf('@');
            if (at <= 0 || at == text.length() - 1) {
                continue;
            }
            String domain = text.substring(at + 1);
            if (!FreemailDomains.istFreemailDomain(domain)) {
                domains.add(domain);
            }
        }
        return domains;
    }
}
