package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/** Mitarbeiter-Übersicht in Seiten: Grenzen, Suche, Filter und Reihenfolge. Dummy-Daten: Max Mustermann. */
class MitarbeiterSeitenTest {

    private MitarbeiterRepository repository;
    private MitarbeiterService mitarbeiterService;
    private MitarbeiterSeiten seiten;

    @BeforeEach
    void setUp() {
        repository = mock(MitarbeiterRepository.class);
        mitarbeiterService = mock(MitarbeiterService.class);
        seiten = new MitarbeiterSeiten(repository, mitarbeiterService);
        when(mitarbeiterService.mapToDto(any(Mitarbeiter.class))).thenAnswer(a -> {
            Mitarbeiter m = a.getArgument(0);
            MitarbeiterDto dto = new MitarbeiterDto();
            dto.setId(m.getId());
            dto.setVorname(m.getVorname());
            return dto;
        });
    }

    private static Mitarbeiter person(long id, String vorname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname(vorname);
        m.setNachname("Mustermann");
        return m;
    }

    @Test
    void ohneSucheAlleMenschenInDerReihenfolgeDerIds() {
        when(repository.filtereMenschenIds(null, null, null, PageRequest.of(1, 2)))
                .thenReturn(new PageImpl<>(List.of(5L, 3L), PageRequest.of(1, 2), 5));
        // Die Detail-Abfrage liefert ungeordnet; die Seite behält die Reihenfolge der IDs.
        when(repository.findMitDetailsByIdIn(List.of(5L, 3L)))
                .thenReturn(List.of(person(3L, "Erika"), person(5L, "Max")));

        Seite<MitarbeiterDto> seite = seiten.seite(1, 2, MitarbeiterFilter.ALLE);

        assertThat(seite.eintraege()).extracting(MitarbeiterDto::getId).containsExactly(5L, 3L);
        assertThat(seite.gesamt()).isEqualTo(5);
        assertThat(seite.seite()).isEqualTo(1);
        assertThat(seite.seitenGroesse()).isEqualTo(2);
    }

    @Test
    void grenzenWerdenErzwungen() {
        when(repository.filtereMenschenIds(any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        assertThat(seiten.seite(-1, 100_000, filter("  "))).satisfies(s -> {
            assertThat(s.seite()).isZero();
            assertThat(s.seitenGroesse()).isEqualTo(48);
        });
        verify(repository).filtereMenschenIds(null, null, null, PageRequest.of(0, 48));

        assertThat(seiten.seite(0, 0, MitarbeiterFilter.ALLE).seitenGroesse()).isEqualTo(1);
        // Riesige Seitennummer: über SeitenAnfrage gekappt, kein Überlauf beim Versatz.
        assertThat(seiten.seite(Integer.MAX_VALUE, 48, MitarbeiterFilter.ALLE).seite())
                .isEqualTo(Integer.MAX_VALUE / 48);
        verify(repository, never()).filtereMenschenIds(anyString(), any(), any(), any());
    }

    @Test
    void sucheGetrimmtKleinMaskiertUndAuf100ZeichenGekuerzt() {
        when(repository.filtereMenschenIds(anyString(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        seiten.seite(0, 24, filter("  Max MUSTER%_ "));
        verify(repository).filtereMenschenIds("%max muster\\%\\_%", null, null, PageRequest.of(0, 24));

        String lang = "a".repeat(150);
        seiten.seite(0, 24, filter(lang));
        verify(repository).filtereMenschenIds("%" + "a".repeat(100) + "%", null, null, PageRequest.of(0, 24));
    }

    @Test
    void leereSeiteOhneDetailAbfrage() {
        when(repository.filtereMenschenIds(any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(9, 24), 3));

        Seite<MitarbeiterDto> seite = seiten.seite(9, 24, MitarbeiterFilter.ALLE);

        assertThat(seite.eintraege()).isEmpty();
        assertThat(seite.gesamt()).isEqualTo(3);
        verify(repository, never()).findMitDetailsByIdIn(any());
    }

    @Test
    void abteilungUndAktivGehenZusammenMitDerSucheInDieAbfrage() {
        when(repository.filtereMenschenIds(any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        seiten.seite(0, 24, new MitarbeiterFilter("must", 7L, true));
        verify(repository).filtereMenschenIds("%must%", 7L, true, PageRequest.of(0, 24));

        seiten.seite(0, 24, new MitarbeiterFilter(null, null, false));
        verify(repository).filtereMenschenIds(null, null, false, PageRequest.of(0, 24));
    }

    private static MitarbeiterFilter filter(String suche) {
        return new MitarbeiterFilter(suche, null, null);
    }
}
