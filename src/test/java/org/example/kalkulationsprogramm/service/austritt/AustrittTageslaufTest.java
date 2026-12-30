package org.example.kalkulationsprogramm.service.austritt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.event.SignaturAngabenGeaendert;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.testsupport.LogMitschnitt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

/** Dummy-Daten: Max Mustermann. */
class AustrittTageslaufTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 31);
    /** 30.12. 23:05 UTC ist in Berlin schon der 31.12. */
    private static final Clock UHR = Clock.fixed(Instant.parse("2026-12-30T23:05:00Z"), ZoneId.of("Europe/Berlin"));

    private final MitarbeiterRepository repository = mock(MitarbeiterRepository.class);
    private final ApplicationEventPublisher ereignisse = mock(ApplicationEventPublisher.class);

    private Mitarbeiter max(LocalDate austritt, boolean aktiv) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(1L);
        m.setNachname("Mustermann");
        m.setAustrittsdatum(austritt);
        m.setAktiv(aktiv);
        given(repository.findById(1L)).willReturn(Optional.of(m));
        return m;
    }

    @Test
    @DisplayName("Einer scheitert: Die anderen werden trotzdem umgestellt, geloggt wird nur die ID")
    void fehlerHaeltAndereNichtAuf() {
        AustrittAusfuehrung ausfuehrung = mock(AustrittAusfuehrung.class);
        given(repository.findIdsMitVergangenemAustritt(HEUTE)).willReturn(List.of(1L, 2L));
        willThrow(new IllegalStateException("Max Mustermann")).given(ausfuehrung).stelleAufNichtAktiv(1L, HEUTE);
        AustrittTageslauf lauf = new AustrittTageslauf(repository, ausfuehrung, UHR);
        assertThat(LogMitschnitt.von(AustrittTageslauf.class, lauf::taeglich))
                .noneMatch(t -> t.contains("Mustermann")).anyMatch(t -> t.contains("Mitarbeiter 1"));
        verify(ausfuehrung).stelleAufNichtAktiv(2L, HEUTE);
    }

    @Test
    @DisplayName("Protokolliert wird nur, wer wirklich umgestellt wurde")
    void protokoll() {
        AustrittAusfuehrung ausfuehrung = mock(AustrittAusfuehrung.class);
        given(repository.findIdsMitVergangenemAustritt(HEUTE)).willReturn(List.of(1L, 2L));
        given(ausfuehrung.stelleAufNichtAktiv(2L, HEUTE)).willReturn(true);
        AustrittTageslauf lauf = new AustrittTageslauf(repository, ausfuehrung, UHR);
        assertThat(LogMitschnitt.von(AustrittTageslauf.class, lauf::taeglich)).singleElement().asString()
                .contains("Mitarbeiter 2 ");
    }

    @Test
    @DisplayName("Beim Start: Auch wenn die Datenbank streikt, startet das Programm")
    void startNieBlockieren() {
        given(repository.findIdsMitVergangenemAustritt(any())).willThrow(new IllegalStateException());
        AustrittTageslauf lauf = new AustrittTageslauf(repository, mock(AustrittAusfuehrung.class), UHR);
        assertThatCode(lauf::beimStart).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Umstellen meldet die Änderung wie das Speichern von Hand (Signaturen)")
    void umstellen() {
        Mitarbeiter m = max(HEUTE.minusDays(1), true);
        assertThat(new AustrittAusfuehrung(repository, ereignisse).stelleAufNichtAktiv(1L, HEUTE)).isTrue();
        assertThat(m.getAktiv()).isFalse();
        assertThat(m.getNichtAktivSeit()).isNotNull();
        verify(repository).save(m);
        verify(ereignisse).publishEvent(SignaturAngabenGeaendert.mitarbeiter(1L));
    }

    @Test
    @DisplayName("Letzter Tag, Datum inzwischen herausgenommen oder schon nicht aktiv: nichts passiert")
    void nichtsZuTun() {
        AustrittAusfuehrung ausfuehrung = new AustrittAusfuehrung(repository, ereignisse);
        for (Mitarbeiter m : List.of(max(HEUTE, true), max(null, true))) {
            given(repository.findById(1L)).willReturn(Optional.of(m));
            assertThat(ausfuehrung.stelleAufNichtAktiv(1L, HEUTE)).isFalse();
            assertThat(m.getAktiv()).isTrue();
        }
        max(HEUTE.minusDays(5), false);
        assertThat(ausfuehrung.stelleAufNichtAktiv(1L, HEUTE)).isFalse();
        verify(repository, never()).save(any());
        verifyNoInteractions(ereignisse);
    }
}
