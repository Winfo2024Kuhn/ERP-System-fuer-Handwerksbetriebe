package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.dto.ContactDto;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantKontaktTreffer;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Ansprechpartner von Lieferanten als Empfänger-Vorschläge im E-Mail-Center
 * ({@code GET /api/emails/contacts}). Name ist der Lieferant, Kontext die Person samt Aufgabe
 * („Max Mustermann · Innendienst“), {@code anzeigename} nur die Person („Max Mustermann“) für das
 * An-Feld. Gesucht und begrenzt wird in der Datenbank.
 */
@Component
@RequiredArgsConstructor
public class LieferantAnsprechpartnerKontakte {

    /** Höchstzahl Treffer je Suche – so viele zeigt die Vorschlagsliste insgesamt. */
    static final int MAX_TREFFER = 30;

    static final String TYP = "LIEFERANT";

    private static final String ID_PRAEFIX = "LIEFERANT_PERSON_";

    private final LieferantAnsprechpartnerRepository repository;

    /**
     * Sucht ohne Groß/Klein in Vorname, Nachname, „Vorname Nachname“, E-Mail, Aufgabe und
     * Lieferantenname; nur Ansprechpartner mit E-Mail.
     */
    public List<ContactDto> suche(String suchtext) {
        return repository.sucheKontakte(LikeMuster.enthaelt(suchtext), Pageable.ofSize(MAX_TREFFER))
                .stream()
                .map(LieferantAnsprechpartnerKontakte::alsKontakt)
                .toList();
    }

    private static ContactDto alsKontakt(LieferantKontaktTreffer treffer) {
        return ContactDto.builder()
                .id(ID_PRAEFIX + treffer.id())
                .name(treffer.lieferantenname())
                .email(treffer.email().trim())
                .type(TYP)
                .context(kontext(treffer))
                .anzeigename(leerAlsNull(personenName(treffer)))
                .build();
    }

    /** „Vorname Nachname · Aufgabe“; leere Teile fallen weg, ganz leer ergibt {@code null}. */
    private static String kontext(LieferantKontaktTreffer treffer) {
        return leerAlsNull(verbinde(" · ", personenName(treffer), treffer.aufgabe()));
    }

    /** „Vorname Nachname“ ohne leere Teile – der Name, der im An-Feld steht. */
    private static String personenName(LieferantKontaktTreffer treffer) {
        return verbinde(" ", treffer.vorname(), treffer.nachname());
    }

    private static String leerAlsNull(String text) {
        return text.isEmpty() ? null : text;
    }

    private static String verbinde(String trenner, String... teile) {
        return Stream.of(teile)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(teil -> !teil.isEmpty())
                .collect(Collectors.joining(trenner));
    }
}
