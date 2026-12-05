package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LohnabrechnungKeinLohn;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LohnabrechnungKeinLohnRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Vermerk „Kein Lohn in diesem Monat“ setzen und entfernen – beides idempotent. „Heute“ ist der 15.05.2026. */
class KeinLohnVermerkTest {

    private MitarbeiterRepository mitarbeiterRepository;
    private LohnabrechnungKeinLohnRepository repository;
    private KeinLohnVermerk vermerk;
    private Mitarbeiter max;

    @BeforeEach
    void setUp() {
        mitarbeiterRepository = mock(MitarbeiterRepository.class);
        repository = mock(LohnabrechnungKeinLohnRepository.class);
        vermerk = new KeinLohnVermerk(mitarbeiterRepository, repository,
                Clock.fixed(Instant.parse("2026-05-15T08:00:00Z"), ZoneId.of("Europe/Berlin")));
        max = new Mitarbeiter();
        max.setId(3L);
        max.setVorname("Max");
        max.setNachname("Mustermann");
        when(mitarbeiterRepository.findById(3L)).thenReturn(Optional.of(max));
    }

    @Test
    void setztDenVermerk() {
        vermerk.setzen(3L, 2026, 4);

        ArgumentCaptor<LohnabrechnungKeinLohn> captor = ArgumentCaptor.forClass(LohnabrechnungKeinLohn.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getMitarbeiter()).isSameAs(max);
        assertThat(captor.getValue().getJahr()).isEqualTo(2026);
        assertThat(captor.getValue().getMonat()).isEqualTo(4);
        assertThat(captor.getValue().getErstelltAm()).isNotNull();
    }

    @Test
    void zweitesSetzenAendertNichts() {
        when(repository.existsByMitarbeiterIdAndJahrAndMonat(3L, 2026, 4)).thenReturn(true);

        vermerk.setzen(3L, 2026, 4);

        verify(repository, never()).save(any());
    }

    @Test
    void unbekannterMitarbeiterGibt404() {
        when(mitarbeiterRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> vermerk.setzen(99L, 2026, 4))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void ungueltigerMonatOderJahrGibt400() {
        assertThatThrownBy(() -> vermerk.setzen(3L, 2026, 13))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte einen Monat von 1 bis 12 wählen.");
        assertThatThrownBy(() -> vermerk.entfernen(3L, 2026, 0))
                .hasMessage("Bitte einen Monat von 1 bis 12 wählen.");
        assertThatThrownBy(() -> vermerk.setzen(3L, 1999, 1))
                .hasMessage("Bitte ein gültiges Jahr wählen.");
        assertThatThrownBy(() -> vermerk.setzen(null, 2026, 1))
                .hasMessage("Bitte einen Mitarbeiter wählen.");
    }

    @Test
    void entfernenIstIdempotent() {
        vermerk.entfernen(3L, 2026, 4);
        vermerk.entfernen(3L, 2026, 4);

        verify(repository, org.mockito.Mockito.times(2)).deleteByMitarbeiterIdAndJahrAndMonat(3L, 2026, 4);
    }

    @Test
    void zukuenftigerMonatGeht400LaufenderNicht() {
        assertThatThrownBy(() -> vermerk.setzen(3L, 2026, 6))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Der Monat liegt in der Zukunft.");
        verify(repository, never()).save(any());

        vermerk.setzen(3L, 2026, 5);
        verify(repository).save(any());
    }
}
