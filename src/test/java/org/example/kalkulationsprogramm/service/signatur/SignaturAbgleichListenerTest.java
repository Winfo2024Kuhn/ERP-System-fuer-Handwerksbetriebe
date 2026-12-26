package org.example.kalkulationsprogramm.service.signatur;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.example.kalkulationsprogramm.event.SignaturAngabenGeaendert;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

class SignaturAbgleichListenerTest {

    private final SignaturAbgleich abgleich = mock(SignaturAbgleich.class);
    private final FrontendUserProfileRepository profile = mock(FrontendUserProfileRepository.class);
    private final SignaturAbgleichListener listener =
            new SignaturAbgleichListener(abgleich, profile, TransactionOperations.withoutTransaction());

    @Test
    @DisplayName("Jede Quelle trifft die richtigen Benutzer")
    void quellen() {
        when(profile.findIdsByMitarbeiter(2L)).thenReturn(List.of(20L));
        when(profile.findIdsByAbteilung(3L)).thenReturn(List.of(30L, 31L));
        when(profile.findIdsByPostfach(4L)).thenReturn(List.of(40L));

        listener.geaendert(SignaturAngabenGeaendert.benutzer(1L));
        listener.geaendert(SignaturAngabenGeaendert.mitarbeiter(2L));
        listener.geaendert(SignaturAngabenGeaendert.abteilung(3L));
        listener.geaendert(SignaturAngabenGeaendert.postfach(4L));

        verify(abgleich).benutzer(List.of(1L));
        verify(abgleich).benutzer(List.of(20L));
        verify(abgleich).benutzer(List.of(30L, 31L));
        verify(abgleich).benutzer(List.of(40L));
    }

    @Test
    @DisplayName("Ein Fehler stört das Speichern des Mitarbeiters nicht")
    void fehlerBleibtFolgenlos() {
        when(abgleich.benutzer(any())).thenThrow(new IllegalStateException("kaputt"));

        assertThatCode(() -> listener.geaendert(SignaturAngabenGeaendert.benutzer(1L))).doesNotThrowAnyException();
    }
}
