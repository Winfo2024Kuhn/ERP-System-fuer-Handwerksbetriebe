package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Predicate;

import org.example.kalkulationsprogramm.domain.Feiertag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WerktageRechnerTest {

    @Mock
    private FeiertagService feiertagService;

    private WerktageRechner rechner;

    @BeforeEach
    void setUp() {
        rechner = new WerktageRechner(feiertagService);
        lenient().when(feiertagService.getFeiertageZwischen(any(), any())).thenReturn(List.of());
    }

    private void feiertage(Feiertag... tage) {
        when(feiertagService.getFeiertageZwischen(any(), any())).thenAnswer(inv -> {
            LocalDate von = inv.getArgument(0);
            LocalDate bis = inv.getArgument(1);
            return List.of(tage).stream()
                    .filter(f -> !f.getDatum().isBefore(von) && !f.getDatum().isAfter(bis))
                    .toList();
        });
    }

    @Test
    void freitagPlusEinWerktag_istMontag() {
        assertThat(rechner.plusWerktage(LocalDate.of(2026, 12, 11), 1)).isEqualTo(LocalDate.of(2026, 12, 14));
    }

    @Test
    void montagPlusVierWerktage_istFreitag() {
        assertThat(rechner.plusWerktage(LocalDate.of(2026, 12, 14), 4)).isEqualTo(LocalDate.of(2026, 12, 18));
    }

    @Test
    void nullWerktage_istDerStarttag() {
        assertThat(rechner.plusWerktage(LocalDate.of(2026, 12, 13), 0)).isEqualTo(LocalDate.of(2026, 12, 13));
    }

    @Test
    void negativeWerktage_werdenAbgelehnt() {
        assertThatThrownBy(() -> rechner.plusWerktage(LocalDate.of(2026, 12, 14), -1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ganzerFeiertag_wirdUebersprungen() {
        // Do 31.12. → Fr 01.01. (Neujahr) zählt nicht, nächster Werktag Mo 04.01.
        feiertage(new Feiertag(LocalDate.of(2027, 1, 1), "Neujahr", "BY", false));
        assertThat(rechner.plusWerktage(LocalDate.of(2026, 12, 31), 1)).isEqualTo(LocalDate.of(2027, 1, 4));
    }

    @Test
    void ueberDenJahreswechsel_mitWeihnachten() {
        feiertage(new Feiertag(LocalDate.of(2026, 12, 25), "1. Weihnachtstag", "BY", false),
                new Feiertag(LocalDate.of(2027, 1, 1), "Neujahr", "BY", false));
        // Mi 23.12. + 4: Do 24., (Fr 25. Feiertag), Mo 28., Di 29., Mi 30.
        assertThat(rechner.plusWerktage(LocalDate.of(2026, 12, 23), 4)).isEqualTo(LocalDate.of(2026, 12, 30));
        // Di 29.12. + 3: Mi 30., Do 31., (Fr 01.01. Feiertag), Mo 04.01.
        assertThat(rechner.plusWerktage(LocalDate.of(2026, 12, 29), 3)).isEqualTo(LocalDate.of(2027, 1, 4));
    }

    @Test
    void halberFeiertag_zaehltBeiFristenAlsWerktag() {
        feiertage(new Feiertag(LocalDate.of(2026, 12, 24), "Heiligabend", "BY", true));
        assertThat(rechner.plusWerktage(LocalDate.of(2026, 12, 23), 1)).isEqualTo(LocalDate.of(2026, 12, 24));
    }

    @Test
    void langeFrist_laedtFeiertageAuchHinterDemErstenFenster() {
        feiertage(new Feiertag(LocalDate.of(2027, 3, 1), "Test-Feiertag", "BY", false));
        // 30 Werktage nach Mo 04.01.2027 (der Starttag zählt nicht) = Mo 15.02.
        assertThat(rechner.plusWerktage(LocalDate.of(2027, 1, 4), 30)).isEqualTo(LocalDate.of(2027, 2, 15));
        // 40 Werktage: ohne Feiertag Mo 01.03., mit Feiertag → Di 02.03. (liegt hinter dem ersten Ladefenster)
        assertThat(rechner.plusWerktage(LocalDate.of(2027, 1, 4), 40)).isEqualTo(LocalDate.of(2027, 3, 2));
    }

    @Test
    void werktageOhneFeiertage_lassenWochenendeUndAuchHalbeFeiertageAus() {
        feiertage(new Feiertag(LocalDate.of(2026, 12, 24), "Heiligabend", "BY", true),
                new Feiertag(LocalDate.of(2026, 12, 25), "1. Weihnachtstag", "BY", false));
        assertThat(rechner.werktageOhneFeiertage(LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 29)))
                .containsExactly(LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 28), LocalDate.of(2026, 12, 29));
    }

    @Test
    void werktagOhneFeiertag_alsPruefungFuerEinenZeitraum() {
        feiertage(new Feiertag(LocalDate.of(2026, 12, 24), "Heiligabend", "BY", true));
        Predicate<LocalDate> werktag = rechner.werktagOhneFeiertag(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27));
        assertThat(werktag.test(LocalDate.of(2026, 12, 23))).isTrue();
        assertThat(werktag.test(LocalDate.of(2026, 12, 24))).isFalse();
        assertThat(werktag.test(LocalDate.of(2026, 12, 26))).isFalse();
    }

    @Test
    void montagBisFreitag() {
        assertThat(WerktageRechner.istMontagBisFreitag(LocalDate.of(2026, 12, 18))).isTrue();
        assertThat(WerktageRechner.istMontagBisFreitag(LocalDate.of(2026, 12, 19))).isFalse();
        assertThat(WerktageRechner.istMontagBisFreitag(LocalDate.of(2026, 12, 20))).isFalse();
    }
}
