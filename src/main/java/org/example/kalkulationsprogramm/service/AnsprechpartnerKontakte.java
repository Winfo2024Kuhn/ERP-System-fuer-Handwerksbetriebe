package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.dto.ContactDto;
import org.example.kalkulationsprogramm.repository.KundeAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.AnsprechpartnerTreffer;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.example.kalkulationsprogramm.util.PersonenName;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Ansprechpartner von Kunden und Lieferanten als Empfänger-Vorschläge im E-Mail-Center
 * ({@code GET /api/emails/contacts}). Name ist der Kunde bzw. Lieferant, Kontext die Person samt Aufgabe
 * („Max Mustermann · Innendienst“), {@code anzeigename} nur die Person („Max Mustermann“) für das
 * An-Feld. Gesucht und begrenzt wird in der Datenbank.
 */
@Component
@RequiredArgsConstructor
public class AnsprechpartnerKontakte {

    /** Höchstzahl Treffer je Suche – so viele zeigt die Vorschlagsliste insgesamt. */
    static final int MAX_TREFFER = 30;

    private static final Pageable GRENZE = Pageable.ofSize(MAX_TREFFER);

    private final KundeAnsprechpartnerRepository kunden;
    private final LieferantAnsprechpartnerRepository lieferanten;

    /**
     * Sucht ohne Groß/Klein in Vorname, Nachname, „Vorname Nachname“, E-Mail, Aufgabe, Kundenname und
     * Kundennummer; nur Ansprechpartner mit E-Mail, nie von gesperrten Kunden.
     */
    public List<ContactDto> sucheBeiKunden(String suchtext) {
        return kunden.sucheKontakte(LikeMuster.enthaelt(suchtext), GRENZE).stream()
                .map(treffer -> alsKontakt(treffer, "KUNDE")).toList();
    }

    /** Wie {@link #sucheBeiKunden}, in den Ansprechpartnern der Lieferanten samt Lieferantenname. */
    public List<ContactDto> sucheBeiLieferanten(String suchtext) {
        return lieferanten.sucheKontakte(LikeMuster.enthaelt(suchtext), GRENZE).stream()
                .map(treffer -> alsKontakt(treffer, "LIEFERANT")).toList();
    }

    private static ContactDto alsKontakt(AnsprechpartnerTreffer treffer, String typ) {
        return ContactDto.builder()
                .id(typ + "_PERSON_" + treffer.id())
                .name(treffer.firma())
                .email(treffer.email().trim())
                .type(typ)
                .context(kontext(treffer))
                .anzeigename(leerAlsNull(PersonenName.vollerName(treffer.vorname(), treffer.nachname())))
                .build();
    }

    /** „Vorname Nachname · Aufgabe“; leere Teile fallen weg, ganz leer ergibt {@code null}. */
    private static String kontext(AnsprechpartnerTreffer treffer) {
        return leerAlsNull(Stream.of(PersonenName.vollerName(treffer.vorname(), treffer.nachname()),
                        Objects.requireNonNullElse(treffer.aufgabe(), "").trim())
                .filter(teil -> !teil.isEmpty())
                .collect(Collectors.joining(" · ")));
    }

    private static String leerAlsNull(String text) {
        return text.isEmpty() ? null : text;
    }
}
