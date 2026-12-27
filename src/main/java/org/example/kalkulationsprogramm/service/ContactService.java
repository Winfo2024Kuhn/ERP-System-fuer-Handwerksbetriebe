package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.dto.ContactDto;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.SteuerberaterKontaktRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Empfänger-Vorschläge für „An“/„CC“ im E-Mail-Center ({@code GET /api/emails/contacts}).
 * Reihenfolge: Mitarbeiter, Kunden, Lieferanten (jeweils Stammadressen, dann Ansprechpartner aus
 * {@link AnsprechpartnerKontakte}), Projekte, Anfragen, Steuerberater; je Adresse
 * nur der erste Treffer, höchstens 30. Mitarbeiter stehen vorn, damit sie bei vielen
 * Kundentreffern nicht hinter die Grenze rutschen. Personen-Einträge (Ansprechpartner von
 * Kunden, Lieferanten und Steuerberatern) tragen zusätzlich {@code anzeigename} = Personenname fürs An-Feld.
 */
@Service
@RequiredArgsConstructor
public class ContactService {

    private final KundeRepository kundeRepository;
    private final LieferantenRepository lieferantenRepository;
    private final ProjektRepository projektRepository;
    private final AnfrageRepository anfrageRepository;
    private final SteuerberaterKontaktRepository steuerberaterKontaktRepository;
    private final MitarbeiterKontakte mitarbeiterKontakte;
    private final AnsprechpartnerKontakte ansprechpartnerKontakte;

    @Transactional(readOnly = true)
    public List<ContactDto> searchContacts(String query) {
        if (query == null || query.length() < 2) {
            return java.util.Collections.emptyList();
        }

        // 0. Mitarbeiter zuerst (nur aktive Menschen mit E-Mail, nur Name und Adresse)
        List<ContactDto> results = new java.util.ArrayList<>(mitarbeiterKontakte.suche(query));

        // 1. Kunden (direkt) - Name, Ansprechpartner, Kundennummer, E-Mail
        kundeRepository.searchByNameOrAnsprechpartnerOrEmail(query).forEach(k -> {
            if (k.getKundenEmails() != null) {
                k.getKundenEmails().forEach(email -> {
                    String displayName = k.getName();
                    String context = k.getAnsprechspartner() != null
                            ? k.getAnsprechspartner() + " (" + k.getKundennummer() + ")"
                            : k.getKundennummer();
                    results.add(ContactDto.builder()
                            .id("KUNDE_" + k.getId())
                            .name(displayName)
                            .email(email)
                            .type("KUNDE")
                            .context(context)
                            .build());
                });
            }
        });

        // 1b. Ansprechpartner der Kunden (Person + Aufgabe im Kontext), direkt nach den Stammadressen
        results.addAll(ansprechpartnerKontakte.sucheBeiKunden(query));

        // 2. Lieferanten
        lieferantenRepository.searchByNameOrEmail(query).forEach(l -> {
            if (l.getKundenEmails() != null) {
                l.getKundenEmails().forEach(email -> {
                    results.add(ContactDto.builder()
                            .id("LIEFERANT_" + l.getId())
                            .name(l.getLieferantenname())
                            .email(email)
                            .type("LIEFERANT")
                            .context(l.getLieferantenTyp())
                            .build());
                });
            }
        });

        // 2b. Ansprechpartner der Lieferanten (Person + Aufgabe im Kontext), direkt nach den Stammadressen
        results.addAll(ansprechpartnerKontakte.sucheBeiLieferanten(query));

        // 3. Projekte
        projektRepository.searchByBauvorhabenOrKundeOrEmail(query).forEach(p -> {
            if (p.getKundenEmails() != null) {
                p.getKundenEmails().forEach(email -> {
                    results.add(ContactDto.builder()
                            .id("PROJEKT_" + p.getId())
                            .name(p.getKunde() != null ? p.getKunde() : "Unbekannt")
                            .email(email)
                            .type("PROJEKT")
                            .context(p.getBauvorhaben())
                            .build());
                });
            }
        });

        // 4. Anfragen (Kunde-Emails + Anfrage-spezifische Emails)
        anfrageRepository.searchByBauvorhabenOrKundeOrEmail(query).forEach(a -> {
            String anfrageName = a.getKunde() != null ? a.getKunde().getName() : "Unbekannt";
            // Kunde-Stamm-Emails
            if (a.getKunde() != null && a.getKunde().getKundenEmails() != null) {
                a.getKunde().getKundenEmails().forEach(email -> {
                    results.add(ContactDto.builder()
                            .id("ANFRAGE_" + a.getId())
                            .name(anfrageName)
                            .email(email)
                            .type("ANFRAGE")
                            .context(a.getBauvorhaben())
                            .build());
                });
            }
            // Anfrage-spezifische Emails aus anfrage_kunden_emails
            if (a.getKundenEmails() != null) {
                a.getKundenEmails().forEach(email -> {
                    results.add(ContactDto.builder()
                            .id("ANFRAGE_" + a.getId())
                            .name(anfrageName)
                            .email(email)
                            .type("ANFRAGE")
                            .context(a.getBauvorhaben())
                            .build());
                });
            }
        });

        // 5. Steuerberater: Kanzlei, allgemeiner Ansprechpartner sowie alle
        // Haupt-, Zusatz- und Ansprechpartner-Adressen.
        String normalizedQuery = query.toLowerCase(java.util.Locale.ROOT);
        steuerberaterKontaktRepository.findByAktivTrue().forEach(contact -> {
            boolean contactMatches = contains(contact.getName(), normalizedQuery)
                    || contains(contact.getAnsprechpartner(), normalizedQuery)
                    || contains(contact.getEmail(), normalizedQuery)
                    || (contact.getWeitereEmails() != null && contact.getWeitereEmails().stream()
                            .anyMatch(email -> contains(email, normalizedQuery)));

            java.util.LinkedHashSet<String> generalAddresses = new java.util.LinkedHashSet<>();
            if (contact.getEmail() != null) generalAddresses.add(contact.getEmail());
            if (contact.getWeitereEmails() != null) generalAddresses.addAll(contact.getWeitereEmails());
            generalAddresses.stream()
                    .filter(email -> email != null && !email.isBlank())
                    .filter(email -> contactMatches || contains(email, normalizedQuery))
                    .forEach(email -> results.add(ContactDto.builder()
                            .id("STEUERBERATER_" + contact.getId())
                            .name(contact.getName())
                            .email(email)
                            .type("STEUERBERATER")
                            .context(contact.getAnsprechpartner())
                            .build()));

            if (contact.getAnsprechpartnerListe() != null) {
                contact.getAnsprechpartnerListe().forEach(person -> {
                    String personName = java.util.stream.Stream.of(person.getVorname(), person.getNachname())
                            .filter(value -> value != null && !value.isBlank())
                            .collect(Collectors.joining(" "));
                    boolean personMatches = contactMatches
                            || contains(personName, normalizedQuery)
                            || contains(person.getEmail(), normalizedQuery);
                    if (personMatches && person.getEmail() != null && !person.getEmail().isBlank()) {
                        results.add(ContactDto.builder()
                                .id("STEUERBERATER_PERSON_" + person.getId())
                                .name(contact.getName())
                                .email(person.getEmail())
                                .type("STEUERBERATER")
                                .context(personName)
                                .anzeigename(personName.isEmpty() ? null : personName)
                                .build());
                    }
                });
            }
        });

        // Distinct by email, max 30 Ergebnisse
        return results.stream()
                .filter(distinctByKey(ContactDto::getEmail))
                .limit(30)
                .collect(Collectors.toList());
    }

    private static <T> Predicate<T> distinctByKey(Function<? super T, ?> keyExtractor) {
        Set<Object> seen = ConcurrentHashMap.newKeySet();
        return t -> seen.add(keyExtractor.apply(t));
    }

    private static boolean contains(String value, String normalizedQuery) {
        return value != null && value.toLowerCase(java.util.Locale.ROOT).contains(normalizedQuery);
    }
}
