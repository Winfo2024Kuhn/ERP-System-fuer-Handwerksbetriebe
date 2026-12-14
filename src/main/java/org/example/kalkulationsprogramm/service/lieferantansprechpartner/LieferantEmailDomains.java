package org.example.kalkulationsprogramm.service.lieferantansprechpartner;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerAdresse;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.EigeneMailDomains;
import org.example.kalkulationsprogramm.util.FreemailDomains;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Die „gelernten“ Firmen-Domains eines Lieferanten für die Endungs-Auswahl beim Ansprechpartner
 * ({@code GET /api/lieferanten/{id}/email-domains}): aus den Lieferanten-Adressen (Haupt-E-Mail
 * zuerst, dann in Listenreihenfolge) und danach alphabetisch aus den Adressen der gespeicherten
 * Ansprechpartner. Kleingeschrieben, ohne Doppelte, ohne Freemail-Domains ({@link FreemailDomains}),
 * ohne die eigenen Firmen-Domains ({@link EigeneMailDomains}) und ohne die Domains von
 * Handelsvertretern ({@link org.example.kalkulationsprogramm.util.Handelsvertreter}) – dieselben Regeln
 * wie bei der Mail-Zuordnung.
 *
 * <p>Fest auf {@link #MAX_DOMAINS} begrenzt statt seitenweise: Es ist eine Auswahlliste für ein
 * Eingabefeld, ein Lieferant hat praktisch nur eine Handvoll Domains, und die Quelle ist durch
 * höchstens 200 Ansprechpartner je Lieferant ohnehin klein.</p>
 */
@Service
@RequiredArgsConstructor
public class LieferantEmailDomains {

    /** Höchstzahl Domains in der Auswahl. */
    static final int MAX_DOMAINS = 20;

    private final LieferantenRepository lieferantenRepository;
    private final LieferantAnsprechpartnerRepository ansprechpartnerRepository;
    private final EigeneMailDomains eigeneMailDomains;

    /** Domains des Lieferanten; unbekannter Lieferant → 404 „Lieferant nicht gefunden.“ */
    @Transactional(readOnly = true)
    public List<String> fuer(Long lieferantId) {
        Lieferanten lieferant = lieferantenRepository.findById(lieferantId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Lieferant nicht gefunden."));
        Set<String> eigene = eigeneMailDomains.alle();
        LinkedHashSet<String> domains = new LinkedHashSet<>();
        sammle(lieferant.getKundenEmails(), eigene, domains);
        TreeSet<String> ausAnsprechpartnern = new TreeSet<>();
        List<String> ohneVertreter = ansprechpartnerRepository.findeAdressenVonLieferant(lieferantId).stream()
                .filter(person -> !person.nurGenaueAdresse())
                .map(LieferantAnsprechpartnerAdresse::email)
                .toList();
        sammle(ohneVertreter, eigene, ausAnsprechpartnern);
        domains.addAll(ausAnsprechpartnern);
        return domains.stream().limit(MAX_DOMAINS).toList();
    }

    private static void sammle(Collection<String> adressen, Set<String> eigene, Collection<String> ziel) {
        if (adressen == null) {
            return;
        }
        adressen.stream()
                .filter(Objects::nonNull)
                .map(LieferantEmailDomains::domainVon)
                .filter(Objects::nonNull)
                .filter(domain -> !FreemailDomains.istFreemailDomain(domain) && !eigene.contains(domain))
                .forEach(ziel::add);
    }

    private static String domainVon(String adresse) {
        String text = adresse.trim().toLowerCase(Locale.ROOT);
        int at = text.lastIndexOf('@');
        return at <= 0 || at == text.length() - 1 ? null : text.substring(at + 1);
    }
}
