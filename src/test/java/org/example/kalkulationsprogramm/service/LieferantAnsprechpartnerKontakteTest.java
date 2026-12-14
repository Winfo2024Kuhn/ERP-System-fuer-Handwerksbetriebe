package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.dto.ContactDto;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantKontaktTreffer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LieferantAnsprechpartnerKontakteTest {

    @Mock
    private LieferantAnsprechpartnerRepository repository;

    @InjectMocks
    private LieferantAnsprechpartnerKontakte kontakte;

    @Test
    void liefertLieferantennameAlsNameUndPersonMitAufgabeAlsKontext() {
        when(repository.sucheKontakte(eq("%muster%"), any(Pageable.class))).thenReturn(List.of(
                new LieferantKontaktTreffer(12L, " Max ", "Mustermann", " Innendienst ",
                        " max.mustermann@musterstahl.example ", "Musterstahl GmbH")));

        assertThat(kontakte.suche("Muster")).singleElement().satisfies(k -> {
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
                new LieferantKontaktTreffer(1L, null, "Mustermann", null, "a@beispiel.de", "Muster KG"),
                new LieferantKontaktTreffer(2L, "", "Musterfrau", "  ", "b@beispiel.de", "Muster KG"),
                new LieferantKontaktTreffer(3L, "Erika", "Musterfrau", "Buchhaltung", "c@beispiel.de", "Muster KG"),
                new LieferantKontaktTreffer(4L, null, " ", "Zentrale", "d@beispiel.de", "Muster KG")));

        assertThat(kontakte.suche("muster")).extracting(ContactDto::getContext)
                .containsExactly("Mustermann", "Musterfrau", "Erika Musterfrau · Buchhaltung", "Zentrale");
        assertThat(kontakte.suche("muster")).extracting(ContactDto::getAnzeigename)
                .containsExactly("Mustermann", "Musterfrau", "Erika Musterfrau", null);
    }

    @Test
    void platzhalterImSuchtextWerdenMaskiertUndDieAnzahlBegrenzt() {
        when(repository.sucheKontakte(any(), any(Pageable.class))).thenReturn(List.of());

        kontakte.suche("50%_x");

        verify(repository).sucheKontakte(eq("%50\\%\\_x%"),
                eq(Pageable.ofSize(LieferantAnsprechpartnerKontakte.MAX_TREFFER)));
    }
}
