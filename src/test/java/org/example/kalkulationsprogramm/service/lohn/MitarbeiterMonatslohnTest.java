package org.example.kalkulationsprogramm.service.lohn;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Lohnart;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Dummy-Person: Erika Musterfrau (Minijob, Büro). */
class MitarbeiterMonatslohnTest {

    private MinijobGrenzeService grenzen;
    private MitarbeiterMonatslohn monatslohn;

    @BeforeEach
    void setUp() {
        grenzen = mock(MinijobGrenzeService.class);
        when(grenzen.betragAm(any())).thenAnswer(inv -> {
            LocalDate tag = inv.getArgument(0);
            if (tag.getYear() >= 2027) return Optional.of(new BigDecimal("633.00"));
            if (tag.getYear() == 2026) return Optional.of(new BigDecimal("603.00"));
            return Optional.empty();
        });
        Clock clock = Clock.fixed(Instant.parse("2026-11-15T10:00:00Z"), ZoneId.of("Europe/Berlin"));
        monatslohn = new MitarbeiterMonatslohn(grenzen, clock);
    }

    private static Mitarbeiter erika(Lohnart art, String fest) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(5L);
        m.setVorname("Erika");
        m.setNachname("Musterfrau");
        m.setBeschaeftigungsart(Beschaeftigungsart.MINIJOB);
        m.setLohnart(art);
        m.setFesterMonatslohn(fest == null ? null : new BigDecimal(fest));
        return m;
    }

    @Test
    void monatslohnIstDerFesteBetrag() {
        assertThat(monatslohn.fuer(erika(Lohnart.MONATSLOHN, "450.00"), YearMonth.of(2026, 3)))
                .contains(new BigDecimal("450.00"));
        verifyNoInteractions(grenzen);
    }

    @Test
    void minijobGrenzeIstDieGrenzeAmMonatsersten() {
        assertThat(monatslohn.fuer(erika(Lohnart.MINIJOB_GRENZE, null), YearMonth.of(2027, 1)))
                .contains(new BigDecimal("633.00"));
    }

    @Test
    void minijobGrenzeOhneEintragIstLeer() {
        assertThat(monatslohn.fuer(erika(Lohnart.MINIJOB_GRENZE, null), YearMonth.of(2024, 6))).isEmpty();
    }

    @Test
    void stundenlohnHatKeinenMonatslohn() {
        assertThat(monatslohn.fuer(erika(Lohnart.STUNDENLOHN, null), YearMonth.of(2026, 3))).isEmpty();
        assertThat(monatslohn.fuer(erika(null, null), YearMonth.of(2026, 3))).isEmpty();
    }

    @Test
    void monatslohnOhneBetragIstLeer() {
        assertThat(monatslohn.fuer(erika(Lohnart.MONATSLOHN, null), YearMonth.of(2026, 3))).isEmpty();
    }

    @Test
    void aktuellNimmtDenLaufendenMonat() {
        assertThat(monatslohn.aktuell(erika(Lohnart.MINIJOB_GRENZE, null))).contains(new BigDecimal("603.00"));
    }

    @Test
    void jahresSummeAddiertZwoelfMonate() {
        assertThat(monatslohn.jahresSumme(erika(Lohnart.MINIJOB_GRENZE, null), 2026))
                .isEqualByComparingTo("7236.00");
        assertThat(monatslohn.jahresSumme(erika(Lohnart.MONATSLOHN, "450.00"), 2026))
                .isEqualByComparingTo("5400.00");
        assertThat(monatslohn.jahresSumme(erika(Lohnart.STUNDENLOHN, null), 2026))
                .isEqualByComparingTo("0");
    }

    @Test
    void hatFestenMonatslohn() {
        assertThat(MitarbeiterMonatslohn.hatFestenMonatslohn(erika(Lohnart.MONATSLOHN, "1"))).isTrue();
        assertThat(MitarbeiterMonatslohn.hatFestenMonatslohn(erika(Lohnart.MINIJOB_GRENZE, null))).isTrue();
        assertThat(MitarbeiterMonatslohn.hatFestenMonatslohn(erika(Lohnart.STUNDENLOHN, null))).isFalse();
        assertThat(MitarbeiterMonatslohn.hatFestenMonatslohn(null)).isFalse();
    }
}
