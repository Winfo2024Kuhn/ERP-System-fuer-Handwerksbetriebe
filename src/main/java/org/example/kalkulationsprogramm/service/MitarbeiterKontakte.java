package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.dto.ContactDto;
import org.example.kalkulationsprogramm.repository.MitarbeiterKontaktTreffer;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Mitarbeiter als Empfänger-Vorschläge im E-Mail-Center ({@code GET /api/emails/contacts}).
 * Liefert nur aktive Menschen mit E-Mail und gibt nur Name und Adresse heraus, keine Personaldaten.
 */
@Component
@RequiredArgsConstructor
public class MitarbeiterKontakte {

    /** Höchstzahl Mitarbeiter-Treffer je Suche (Auswahlliste). */
    static final int MAX_TREFFER = 20;

    static final String TYP = "MITARBEITER";

    private final MitarbeiterRepository mitarbeiterRepository;

    /** Sucht ohne Groß/Klein in Vorname, Nachname, „Vorname Nachname“ und E-Mail. */
    public List<ContactDto> suche(String suchtext) {
        return mitarbeiterRepository.sucheKontakte(LikeMuster.enthaelt(suchtext), Pageable.ofSize(MAX_TREFFER))
                .stream()
                .map(MitarbeiterKontakte::alsKontakt)
                .toList();
    }

    private static ContactDto alsKontakt(MitarbeiterKontaktTreffer treffer) {
        return ContactDto.builder()
                .id(TYP + "_" + treffer.id())
                .name(anzeigeName(treffer.vorname(), treffer.nachname()))
                .email(treffer.email().trim())
                .type(TYP)
                .context(null)
                .build();
    }

    private static String anzeigeName(String vorname, String nachname) {
        return Stream.of(vorname, nachname)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(teil -> !teil.isEmpty())
                .collect(Collectors.joining(" "));
    }
}
