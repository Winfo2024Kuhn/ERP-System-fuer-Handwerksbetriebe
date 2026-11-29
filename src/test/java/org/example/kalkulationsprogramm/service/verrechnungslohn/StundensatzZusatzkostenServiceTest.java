package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.domain.StundensatzZusatzkosten;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.ZusatzkostenRequest;
import org.example.kalkulationsprogramm.repository.StundensatzZusatzkostenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StundensatzZusatzkostenServiceTest {

    private StundensatzZusatzkostenRepository repository;
    private StundensatzZusatzkostenService service;

    @BeforeEach
    void setUp() {
        repository = mock(StundensatzZusatzkostenRepository.class);
        service = new StundensatzZusatzkostenService(repository);
    }

    @Test
    void legtAnUndTrimmt() {
        service.anlegen(2026, new ZusatzkostenRequest("  Rundfunkbeitrag  ", new BigDecimal("220.32")));

        ArgumentCaptor<StundensatzZusatzkosten> z = ArgumentCaptor.forClass(StundensatzZusatzkosten.class);
        verify(repository).save(z.capture());
        assertThat(z.getValue().getJahr()).isEqualTo(2026);
        assertThat(z.getValue().getBezeichnung()).isEqualTo("Rundfunkbeitrag");
        assertThat(z.getValue().getBetragJahr()).isEqualByComparingTo("220.32");
    }

    @Test
    void aendernUndLoeschenNurImEigenenJahr() {
        StundensatzZusatzkosten z = new StundensatzZusatzkosten();
        z.setId(1L);
        z.setJahr(2026);
        when(repository.findByIdAndJahr(1L, 2026)).thenReturn(Optional.of(z));
        when(repository.findByIdAndJahr(1L, 2025)).thenReturn(Optional.empty());

        service.aendern(2026, 1L, new ZusatzkostenRequest("Versicherung privat bezahlt", new BigDecimal("480")));
        assertThat(z.getBetragJahr()).isEqualByComparingTo("480.00");

        assertThatThrownBy(() -> service.aendern(2025, 1L, new ZusatzkostenRequest("x", BigDecimal.ONE)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> service.loeschen(2025, 1L)).isInstanceOf(ResponseStatusException.class);

        service.loeschen(2026, 1L);
        verify(repository).delete(z);
    }

    @Test
    void pruefungen() {
        assertThatThrownBy(() -> service.anlegen(2026, new ZusatzkostenRequest(" ", BigDecimal.ONE)))
                .hasMessageContaining("Bitte eine Bezeichnung eintragen.");
        assertThatThrownBy(() -> service.anlegen(2026, null)).hasMessageContaining("Bitte eine Bezeichnung eintragen.");
        assertThatThrownBy(() -> service.anlegen(2026, new ZusatzkostenRequest("x".repeat(121), BigDecimal.ONE)))
                .hasMessageContaining("höchstens 120 Zeichen");
        assertThatThrownBy(() -> service.anlegen(2026, new ZusatzkostenRequest("x", BigDecimal.ZERO)))
                .hasMessageContaining("Der Betrag muss größer als 0 € sein.");
        assertThatThrownBy(() -> service.anlegen(2026, new ZusatzkostenRequest("x", null)))
                .hasMessageContaining("Der Betrag muss größer als 0 € sein.");
        assertThatThrownBy(() -> service.anlegen(2026, new ZusatzkostenRequest("x", new BigDecimal("10000000.01"))))
                .hasMessageContaining("höchstens 10.000.000 €");
        verify(repository, never()).save(any());
    }

    @Test
    void hoechstensHundertJeJahr() {
        when(repository.countByJahr(2026)).thenReturn(100L);
        assertThatThrownBy(() -> service.anlegen(2026, new ZusatzkostenRequest("x", BigDecimal.ONE)))
                .hasMessageContaining("Höchstens 100 Zusatzkosten je Jahr.");
    }

    @Test
    void textMitSkriptBleibtText() {
        service.anlegen(2026, new ZusatzkostenRequest("<script>alert(1)</script>", BigDecimal.ONE));
        ArgumentCaptor<StundensatzZusatzkosten> z = ArgumentCaptor.forClass(StundensatzZusatzkosten.class);
        verify(repository).save(z.capture());
        assertThat(z.getValue().getBezeichnung()).isEqualTo("<script>alert(1)</script>");
    }
}
