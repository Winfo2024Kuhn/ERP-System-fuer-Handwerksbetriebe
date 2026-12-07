package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.service.BelegService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Wer Belege sehen darf: Aufrufer aus Token oder Anmeldung, Recht über {@link BelegService#darfSehen}. */
class BelegZugriffTest {

    private BelegService belegService;
    private BelegZugriff zugriff;
    private Mitarbeiter max;

    @BeforeEach
    void setUp() {
        belegService = mock(BelegService.class);
        zugriff = new BelegZugriff(belegService);
        max = new Mitarbeiter();
        max.setId(7L);
        max.setVorname("Max");
        max.setNachname("Mustermann");
    }

    @Test
    @DisplayName("Aufrufer kommt aus BelegService.findCaller (Token oder Anmeldung)")
    void aufrufer() {
        when(belegService.findCaller("abc", null)).thenReturn(max);
        assertThat(zugriff.aufrufer("abc", null)).isSameAs(max);
    }

    @Test
    @DisplayName("darfSehen: ohne Aufrufer nein, ohne Prüfung im Dienst")
    void darfSehen() {
        when(belegService.darfSehen(max)).thenReturn(true);
        assertThat(zugriff.darfSehen(max)).isTrue();
        assertThat(zugriff.darfSehen(null)).isFalse();
        verify(belegService, never()).darfSehen(null);
    }

    @Test
    @DisplayName("mitLeserecht: liefert den Aufrufer oder wirft 403 mit Meldung")
    void mitLeserecht() {
        when(belegService.findCaller(null, null)).thenReturn(max);
        when(belegService.darfSehen(max)).thenReturn(true);
        assertThat(zugriff.mitLeserecht(null, null)).isSameAs(max);

        when(belegService.darfSehen(max)).thenReturn(false);
        assertThatThrownBy(() -> zugriff.mitLeserecht(null, null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getReason()).isEqualTo(BelegZugriff.KEIN_RECHT);
                });

        when(belegService.findCaller(null, null)).thenReturn(null);
        assertThatThrownBy(() -> zugriff.mitLeserecht(null, null)).isInstanceOf(ResponseStatusException.class);
    }
}
