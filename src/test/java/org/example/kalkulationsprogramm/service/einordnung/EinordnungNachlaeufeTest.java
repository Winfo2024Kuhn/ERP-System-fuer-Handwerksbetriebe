package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.support.TransactionOperations;

@ExtendWith(MockitoExtension.class)
class EinordnungNachlaeufeTest {

    private static final Clock UHR = Clock.fixed(Instant.parse("2026-12-13T02:10:00Z"), ZoneId.of("Europe/Berlin"));

    @Mock private EmailRepository emails;
    @Mock private EinordnungService kern;

    private EinordnungNachlaeufe nachlaeufe(boolean aktiv) {
        return new EinordnungNachlaeufe(emails, kern, TransactionOperations.withoutTransaction(), UHR, aktiv);
    }

    private static Email mail(long id) {
        Email email = new Email();
        email.setId(id);
        return email;
    }

    @Test
    void ordnetOffeneMailsSeitenweiseNachIdEin() {
        Email a = mail(3);
        Email b = mail(7);
        given(emails.findIdsOhneEinordnung(eq(0L), any(Pageable.class))).willReturn(List.of(3L, 7L));
        given(emails.findIdsOhneEinordnung(eq(7L), any(Pageable.class))).willReturn(List.of());
        given(emails.findById(3L)).willReturn(Optional.of(a));
        given(emails.findById(7L)).willReturn(Optional.of(b));

        int bearbeitet = nachlaeufe(true).ordneOffeneEinJetzt();

        assertThat(bearbeitet).isEqualTo(2);
        verify(kern).ordneAutomatischEin(a, ImportHinweise.KEINE);
        verify(kern).ordneAutomatischEin(b, ImportHinweise.KEINE);
    }

    @Test
    void fehlerBeiEinerMailStopptDenLaufNicht() {
        Email a = mail(3);
        Email b = mail(7);
        given(emails.findIdsOhneEinordnung(eq(0L), any(Pageable.class))).willReturn(List.of(3L, 7L));
        given(emails.findIdsOhneEinordnung(eq(7L), any(Pageable.class))).willReturn(List.of());
        given(emails.findById(3L)).willReturn(Optional.of(a));
        given(emails.findById(7L)).willReturn(Optional.of(b));
        willThrow(new IllegalStateException("kaputt")).given(kern).ordneAutomatischEin(a, ImportHinweise.KEINE);

        int bearbeitet = nachlaeufe(true).ordneOffeneEinJetzt();

        assertThat(bearbeitet).isEqualTo(1);
        verify(kern).ordneAutomatischEin(b, ImportHinweise.KEINE);
    }

    @Test
    void stillesUrteilNachZweiMonaten() {
        Email alt = mail(11);
        LocalDateTime cutoff = LocalDateTime.of(2026, 10, 13, 3, 10);
        given(emails.findIdsPosteingangOhneUrteilVor(eq(cutoff), eq(0L), any(Pageable.class)))
                .willReturn(List.of(11L));
        given(emails.findIdsPosteingangOhneUrteilVor(eq(cutoff), eq(11L), any(Pageable.class)))
                .willReturn(List.of());
        given(emails.findById(11L)).willReturn(Optional.of(alt));

        int geurteilt = nachlaeufe(true).urteileStillNachZweiMonatenJetzt();

        assertThat(geurteilt).isEqualTo(1);
        verify(kern).urteileStill(alt);
    }

    @Test
    void ohneMailFunktionenLaeuftNichts() {
        EinordnungNachlaeufe aus = nachlaeufe(false);

        aus.ordneOffeneEin();
        aus.urteileStillNachZweiMonaten();

        verifyNoInteractions(emails, kern);
    }
}
