package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.dto.ContactDto;
import org.example.kalkulationsprogramm.repository.MitarbeiterKontaktTreffer;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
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
class MitarbeiterKontakteTest {

    @Mock
    private MitarbeiterRepository mitarbeiterRepository;

    @InjectMocks
    private MitarbeiterKontakte mitarbeiterKontakte;

    @Test
    void liefertNameUndEmailAlsMitarbeiterKontakt() {
        when(mitarbeiterRepository.sucheKontakte(eq("%muster%"), any(Pageable.class)))
                .thenReturn(List.of(new MitarbeiterKontaktTreffer(7L, " Max ", "Mustermann", "max@beispiel.de")));

        List<ContactDto> ergebnis = mitarbeiterKontakte.suche("Muster");

        assertThat(ergebnis).singleElement().satisfies(k -> {
            assertThat(k.getId()).isEqualTo("MITARBEITER_7");
            assertThat(k.getName()).isEqualTo("Max Mustermann");
            assertThat(k.getEmail()).isEqualTo("max@beispiel.de");
            assertThat(k.getType()).isEqualTo("MITARBEITER");
            assertThat(k.getContext()).isNull();
        });
    }

    @Test
    void leereNamensteileFallenWeg() {
        when(mitarbeiterRepository.sucheKontakte(any(), any(Pageable.class)))
                .thenReturn(List.of(
                        new MitarbeiterKontaktTreffer(1L, "", "Mustermann", "a@beispiel.de"),
                        new MitarbeiterKontaktTreffer(2L, "Max", null, "b@beispiel.de")));

        assertThat(mitarbeiterKontakte.suche("beispiel")).extracting(ContactDto::getName)
                .containsExactly("Mustermann", "Max");
    }

    @Test
    void platzhalterImSuchtextWerdenMaskiertUndDieAnzahlBegrenzt() {
        when(mitarbeiterRepository.sucheKontakte(any(), any(Pageable.class))).thenReturn(List.of());

        mitarbeiterKontakte.suche("50%_x");

        verify(mitarbeiterRepository).sucheKontakte(eq("%50\\%\\_x%"),
                eq(Pageable.ofSize(MitarbeiterKontakte.MAX_TREFFER)));
    }
}
