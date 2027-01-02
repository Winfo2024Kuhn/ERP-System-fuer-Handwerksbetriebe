package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.repository.KassenbuchMonatsabschlussRepository;
import org.junit.jupiter.api.Test;

class KassenbuchSchreibschutzTest {

    private final KassenbuchMonatsabschlussRepository abschluesse = mock(KassenbuchMonatsabschlussRepository.class);
    /** In Berlin ist schon der 15., in UTC noch der 14. */
    private final KassenbuchSchreibschutz schutz = new KassenbuchSchreibschutz(abschluesse,
            Clock.fixed(Instant.parse("2026-06-14T22:30:00Z"), TelefonKonfiguration.ZEITZONE));

    @Test
    void heuteNachBetriebszeitGehtMorgenNicht() {
        assertThatCode(() -> schutz.assertBuchbar(LocalDate.of(2026, 6, 15))).doesNotThrowAnyException();
        assertThatCode(() -> schutz.assertBuchbar(null)).doesNotThrowAnyException();
        assertThatThrownBy(() -> schutz.assertBuchbar(LocalDate.of(2026, 6, 16)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Das Datum liegt in der Zukunft. Nimm den Tag, an dem das Geld geflossen ist.");
    }

    @Test
    void abgeschlossenerMonatBleibtZu() {
        when(abschluesse.existsByJahrAndMonat(2026, 5)).thenReturn(true);

        assertThatThrownBy(() -> schutz.assertBuchbar(LocalDate.of(2026, 5, 31)))
                .isInstanceOf(KassenbuchGesperrtException.class);
    }
}
