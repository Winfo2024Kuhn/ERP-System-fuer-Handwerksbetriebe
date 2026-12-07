package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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

/** Mitarbeiter-Übersicht in Seiten: Grenzen, Suche und Reihenfolge. Dummy-Daten: Max Mustermann. */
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
        when(repository.findMenschenIds(PageRequest.of(1, 2)))
                .thenReturn(new PageImpl<>(List.of(5L, 3L), PageRequest.of(1, 2), 5));
        // Die Detail-Abfrage liefert ungeordnet; die Seite behält die Reihenfolge der IDs.
        when(repository.findMitDetailsByIdIn(List.of(5L, 3L)))
                .thenReturn(List.of(person(3L, "Erika"), person(5L, "Max")));

        Seite<MitarbeiterDto> seite = seiten.seite(1, 2, null);

        assertThat(seite.eintraege()).extracting(MitarbeiterDto::getId).containsExactly(5L, 3L);
        assertThat(seite.gesamt()).isEqualTo(5);
        assertThat(seite.seite()).isEqualTo(1);
        assertThat(seite.seitenGroesse()).isEqualTo(2);
    }

    @Test
    void grenzenWerdenErzwungen() {
        when(repository.findMenschenIds(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        assertThat(seiten.seite(-1, 100_000, "  ")).satisfies(s -> {
            assertThat(s.seite()).isZero();
            assertThat(s.seitenGroesse()).isEqualTo(48);
        });
        verify(repository).findMenschenIds(PageRequest.of(0, 48));

        assertThat(seiten.seite(0, 0, null).seitenGroesse()).isEqualTo(1);
        // Riesige Seitennummer: über SeitenAnfrage gekappt, kein Überlauf beim Versatz.
        assertThat(seiten.seite(Integer.MAX_VALUE, 48, null).seite()).isEqualTo(Integer.MAX_VALUE / 48);
        verify(repository, never()).sucheMenschenIds(anyString(), any());
    }

    @Test
    void sucheGetrimmtKleinMaskiertUndAuf100ZeichenGekuerzt() {
        when(repository.sucheMenschenIds(anyString(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        seiten.seite(0, 24, "  Max MUSTER%_ ");
        verify(repository).sucheMenschenIds("%max muster\\%\\_%", PageRequest.of(0, 24));

        String lang = "a".repeat(150);
        seiten.seite(0, 24, lang);
        verify(repository).sucheMenschenIds("%" + "a".repeat(100) + "%", PageRequest.of(0, 24));
    }

    @Test
    void leereSeiteOhneDetailAbfrage() {
        when(repository.findMenschenIds(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(9, 24), 3));

        Seite<MitarbeiterDto> seite = seiten.seite(9, 24, null);

        assertThat(seite.eintraege()).isEmpty();
        assertThat(seite.gesamt()).isEqualTo(3);
        verify(repository, never()).findMitDetailsByIdIn(any());
    }
}
