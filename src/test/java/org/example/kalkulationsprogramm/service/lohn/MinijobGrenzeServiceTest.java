package org.example.kalkulationsprogramm.service.lohn;

import org.example.kalkulationsprogramm.domain.MinijobGrenze;
import org.example.kalkulationsprogramm.dto.MinijobGrenzeDto;
import org.example.kalkulationsprogramm.repository.MinijobGrenzeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MinijobGrenzeServiceTest {

    @Mock private MinijobGrenzeRepository repository;
    private MinijobGrenzeService service;

    @BeforeEach
    void setUp() {
        service = new MinijobGrenzeService(repository);
        lenient().when(repository.saveAndFlush(any(MinijobGrenze.class))).thenAnswer(inv -> {
            MinijobGrenze g = inv.getArgument(0);
            if (g.getId() == null) g.setId(7L);
            return g;
        });
    }

    private static MinijobGrenze grenze(Long id, String ab, String betrag) {
        MinijobGrenze g = new MinijobGrenze();
        g.setId(id);
        g.setGueltigAb(LocalDate.parse(ab));
        g.setBetragMonat(new BigDecimal(betrag));
        return g;
    }

    @Test
    void betragAmLiefertDenJuengstenEintragBisZumStichtag() {
        when(repository.findFirstByGueltigAbLessThanEqualOrderByGueltigAbDesc(LocalDate.of(2026, 11, 1)))
                .thenReturn(Optional.of(grenze(2L, "2026-01-01", "603.00")));

        assertThat(service.betragAm(LocalDate.of(2026, 11, 1))).contains(new BigDecimal("603.00"));
    }

    @Test
    void betragAmOhneEintragIstLeer() {
        when(repository.findFirstByGueltigAbLessThanEqualOrderByGueltigAbDesc(any())).thenReturn(Optional.empty());

        assertThat(service.betragAm(LocalDate.of(2020, 1, 1))).isEmpty();
    }

    @Test
    void listeKommtNeuesteZuerst() {
        when(repository.findAllByOrderByGueltigAbDesc()).thenReturn(List.of(
                grenze(3L, "2027-01-01", "633.00"), grenze(2L, "2026-01-01", "603.00")));

        assertThat(service.liste()).extracting(MinijobGrenzeDto::gueltigAb)
                .containsExactly(LocalDate.of(2027, 1, 1), LocalDate.of(2026, 1, 1));
    }

    @Test
    void erstellenSpeichertUndLiefertEintrag() {
        when(repository.findByGueltigAb(LocalDate.of(2028, 1, 1))).thenReturn(Optional.empty());

        MinijobGrenzeDto neu = service.erstelle(new MinijobGrenzeDto(99L, LocalDate.of(2028, 1, 1),
                new BigDecimal("650.00")));

        assertThat(neu.id()).isEqualTo(7L);
        assertThat(neu.betragMonat()).isEqualByComparingTo("650.00");
    }

    @Test
    void ohneDatum400() {
        assertThatThrownBy(() -> service.erstelle(new MinijobGrenzeDto(null, null, new BigDecimal("1"))))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).isEqualTo("Bitte ein Datum angeben.");
                });
    }

    @Test
    void betragNullOderNegativ400() {
        for (BigDecimal betrag : new BigDecimal[]{null, BigDecimal.ZERO, new BigDecimal("-1")}) {
            assertThatThrownBy(() -> service.erstelle(new MinijobGrenzeDto(null, LocalDate.of(2028, 1, 1), betrag)))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            e -> assertThat(e.getReason()).isEqualTo("Der Betrag muss über 0 € liegen."));
        }
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void zuHoherBetrag400() {
        assertThatThrownBy(() -> service.erstelle(new MinijobGrenzeDto(null, LocalDate.of(2028, 1, 1),
                new BigDecimal("100000.00"))))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void doppeltesDatum400() {
        when(repository.findByGueltigAb(LocalDate.of(2026, 1, 1))).thenReturn(Optional.of(grenze(2L, "2026-01-01", "603.00")));

        assertThatThrownBy(() -> service.erstelle(new MinijobGrenzeDto(null, LocalDate.of(2026, 1, 1),
                new BigDecimal("603.00"))))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getReason()).isEqualTo("Für dieses Datum gibt es schon eine Minijob-Grenze."));
    }

    @Test
    void gleichzeitigAngelegtesDatumWirdAuch400() {
        when(repository.findByGueltigAb(any())).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("unique"));

        assertThatThrownBy(() -> service.erstelle(new MinijobGrenzeDto(null, LocalDate.of(2026, 1, 1),
                new BigDecimal("603.00"))))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getReason()).isEqualTo("Für dieses Datum gibt es schon eine Minijob-Grenze."));
    }

    @Test
    void aendernBehaeltEigenesDatum() {
        MinijobGrenze vorhanden = grenze(2L, "2026-01-01", "600.00");
        when(repository.findById(2L)).thenReturn(Optional.of(vorhanden));
        when(repository.findByGueltigAb(LocalDate.of(2026, 1, 1))).thenReturn(Optional.of(vorhanden));

        MinijobGrenzeDto geaendert = service.aendere(2L, new MinijobGrenzeDto(null, LocalDate.of(2026, 1, 1),
                new BigDecimal("603.00")));

        assertThat(geaendert.betragMonat()).isEqualByComparingTo("603.00");
        assertThat(geaendert.id()).isEqualTo(2L);
    }

    @Test
    void aendernUnbekannt404() {
        when(repository.findById(Long.MAX_VALUE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.aendere(Long.MAX_VALUE, new MinijobGrenzeDto(null, LocalDate.of(2026, 1, 1),
                new BigDecimal("603.00"))))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getReason()).isEqualTo("Diese Minijob-Grenze gibt es nicht.");
                });
    }

    @Test
    void loeschenUnbekannt404() {
        when(repository.findById(-1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loesche(-1L))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void loeschenEntferntEintrag() {
        MinijobGrenze vorhanden = grenze(2L, "2026-01-01", "603.00");
        when(repository.findById(2L)).thenReturn(Optional.of(vorhanden));

        service.loesche(2L);

        verify(repository).delete(vorhanden);
    }
}
