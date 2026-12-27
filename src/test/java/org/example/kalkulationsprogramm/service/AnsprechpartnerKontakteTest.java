package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.dto.ContactDto;
import org.example.kalkulationsprogramm.repository.KundeAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.AnsprechpartnerTreffer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnsprechpartnerKontakteTest {

    @Mock
    private KundeAnsprechpartnerRepository kunden;

    @Mock
    private LieferantAnsprechpartnerRepository repository;

    private AnsprechpartnerKontakte kontakte;

    @BeforeEach
    void setUp() {
        kontakte = new AnsprechpartnerKontakte(kunden, repository);
    }

    @Test
    void beiKundenKommenNurKundenAnsprechpartnerMitTypKunde() {
        when(kunden.sucheKontakte("%50\\%muster%", Pageable.ofSize(AnsprechpartnerKontakte.MAX_TREFFER))).thenReturn(List.of(
                new AnsprechpartnerTreffer(7L, "Erika", "Musterfrau", "Bauleitung", " erika@musterbau.example ", "Musterbau GmbH")));

        assertThat(kontakte.sucheBeiKunden("50%Muster")).singleElement().satisfies(k -> {
            assertThat(k.getId()).isEqualTo("KUNDE_PERSON_7");
            assertThat(k.getType()).isEqualTo("KUNDE");
            assertThat(k.getName()).isEqualTo("Musterbau GmbH");
            assertThat(k.getEmail()).isEqualTo("erika@musterbau.example");
            assertThat(k.getContext()).isEqualTo("Erika Musterfrau · Bauleitung");
            assertThat(k.getAnzeigename()).isEqualTo("Erika Musterfrau");
        });
        verifyNoInteractions(repository);
    }

    @Test
    void liefertLieferantennameAlsNameUndPersonMitAufgabeAlsKontext() {
        when(repository.sucheKontakte(eq("%muster%"), any(Pageable.class))).thenReturn(List.of(
                new AnsprechpartnerTreffer(12L, " Max ", "Mustermann", " Innendienst ",
                        " max.mustermann@musterstahl.example ", "Musterstahl GmbH")));

        assertThat(kontakte.sucheBeiLieferanten("Muster")).singleElement().satisfies(k -> {
            assertThat(k.getId()).isEqualTo("LIEFERANT_PERSON_12");
            assertThat(k.getName()).isEqualTo("Musterstahl GmbH");
            assertThat(k.getEmail()).isEqualTo("max.mustermann@musterstahl.example");
            assertThat(k.getType()).isEqualTo("LIEFERANT");
            assertThat(k.getContext()).isEqualTo("Max Mustermann · Innendienst");
            assertThat(k.getAnzeigename()).isEqualTo("Max Mustermann");
        });
    }

    @Test
    void leereTeileFallenAusDemKontextWeg() {
        when(repository.sucheKontakte(any(), any(Pageable.class))).thenReturn(List.of(
                new AnsprechpartnerTreffer(1L, null, "Mustermann", null, "a@beispiel.de", "Muster KG"),
                new AnsprechpartnerTreffer(2L, "", "Musterfrau", "  ", "b@beispiel.de", "Muster KG"),
                new AnsprechpartnerTreffer(3L, "Erika", "Musterfrau", "Buchhaltung", "c@beispiel.de", "Muster KG"),
                new AnsprechpartnerTreffer(4L, null, " ", "Zentrale", "d@beispiel.de", "Muster KG")));

        assertThat(kontakte.sucheBeiLieferanten("muster")).extracting(ContactDto::getContext)
                .containsExactly("Mustermann", "Musterfrau", "Erika Musterfrau · Buchhaltung", "Zentrale");
        assertThat(kontakte.sucheBeiLieferanten("muster")).extracting(ContactDto::getAnzeigename)
                .containsExactly("Mustermann", "Musterfrau", "Erika Musterfrau", null);
    }

    @Test
    void platzhalterImSuchtextWerdenMaskiertUndDieAnzahlBegrenzt() {
        when(repository.sucheKontakte(any(), any(Pageable.class))).thenReturn(List.of());

        kontakte.sucheBeiLieferanten("50%_x");

        verify(repository).sucheKontakte(eq("%50\\%\\_x%"),
                eq(Pageable.ofSize(AnsprechpartnerKontakte.MAX_TREFFER)));
    }
}
