package org.example.kalkulationsprogramm.service.preisuebernahme;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.domain.LieferantenArtikelPreise;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelVorschlagDto;
import org.example.kalkulationsprogramm.repository.LieferantenArtikelPreiseRepository;
import org.example.kalkulationsprogramm.repository.OffeneArtikelnummerZeile;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Sucht zu neuen Artikelnummern den passenden Artikel <b>dieses</b> Lieferanten: Kandidaten sind seine
 * Artikel mit aktuellem Preis (die jüngsten {@value #HOECHSTENS}), bewertet nach
 * {@link ArtikelVorschlagRegel}. Eine Abfrage je Seite, nicht je Nummer.
 */
@Component
@RequiredArgsConstructor
class ArtikelVorschlaege {

    /** Obergrenze der Kandidaten; mehr Artikel führt ein Lieferant im Betrieb kaum mit aktuellem Preis. */
    static final int HOECHSTENS = 2000;

    private final LieferantenArtikelPreiseRepository preise;

    /** @return Vorschlag je Artikelnummer der Zeilen; Nummern ohne eindeutigen Treffer fehlen in der Map */
    Map<String, ArtikelVorschlagDto> fuer(Long lieferantId, List<OffeneArtikelnummerZeile> zeilen) {
        if (zeilen.isEmpty()) {
            return Map.of();
        }
        // Je Artikel der jüngste aktuelle Stand (Altdaten können mehrere tragen).
        Map<Long, LieferantenArtikelPreise> jeArtikel = preise
                .findeAktuelleMitArtikel(lieferantId, PageRequest.of(0, HOECHSTENS)).stream()
                .collect(Collectors.toMap(p -> p.getArtikel().getId(), p -> p, (erster, zweiter) -> erster,
                        LinkedHashMap::new));
        List<ArtikelVorschlagRegel.Kandidat> kandidaten = jeArtikel.values().stream()
                .map(p -> new ArtikelVorschlagRegel.Kandidat(p.getArtikel().getId(), text(p.getArtikel())))
                .toList();

        Map<String, ArtikelVorschlagDto> vorschlaege = new LinkedHashMap<>();
        for (OffeneArtikelnummerZeile zeile : zeilen) {
            ArtikelVorschlagRegel.besterTreffer(zeile.bezeichnung(), zeile.abmessung(), zeile.werkstoff(), kandidaten)
                    .map(jeArtikel::get)
                    .ifPresent(p -> vorschlaege.put(zeile.externeArtikelnummer(), alsDto(p)));
        }
        return vorschlaege;
    }

    private static String text(Artikel artikel) {
        String werkstoff = artikel.getWerkstoff() == null ? null : artikel.getWerkstoff().getName();
        return Stream.of(artikel.getProduktname(), artikel.getProdukttext(), werkstoff)
                .filter(t -> t != null && !t.isBlank())
                .collect(Collectors.joining(" "));
    }

    private static ArtikelVorschlagDto alsDto(LieferantenArtikelPreise preis) {
        Artikel artikel = preis.getArtikel();
        return new ArtikelVorschlagDto(artikel.getId(), artikel.getProduktname(), preis.getExterneArtikelnummer(),
                preis.getPreis(),
                artikel.getVerrechnungseinheit() == null ? null : artikel.getVerrechnungseinheit().name());
    }
}
