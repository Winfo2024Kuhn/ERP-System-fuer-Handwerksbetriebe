package org.example.kalkulationsprogramm.service.terminkalender;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.example.kalkulationsprogramm.domain.AnfrageVielleichtBeantwortet;
import org.example.kalkulationsprogramm.repository.KalenderEintragRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

class AnfrageFristErledigungTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private final KalenderEintragRepository repository = mock(KalenderEintragRepository.class);
    private final Clock uhr = Clock.fixed(Instant.parse("2026-12-15T08:00:00Z"), BERLIN);
    private final AnfrageFristErledigung erledigung =
            new AnfrageFristErledigung(repository, mock(PlatformTransactionManager.class), uhr);

    @Test
    void erledigtDieFristenDerAnfrage() {
        erledigung.anfrageVielleichtBeantwortet(new AnfrageVielleichtBeantwortet(42L));

        verify(repository).erledigeBeantworteteFristen(42L, LocalDateTime.of(2026, 12, 15, 9, 0));
    }

    @Test
    void fehlerWirdNurProtokolliert() {
        when(repository.erledigeBeantworteteFristen(eq(42L), any())).thenThrow(new IllegalStateException("DB weg"));

        assertThatCode(() -> erledigung.anfrageVielleichtBeantwortet(new AnfrageVielleichtBeantwortet(42L)))
                .doesNotThrowAnyException();
    }
}
