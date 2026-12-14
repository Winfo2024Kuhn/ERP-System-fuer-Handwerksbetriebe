package org.example.kalkulationsprogramm.service.sichtregel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.SichtBereich;
import org.example.kalkulationsprogramm.domain.Sichtregel;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.AbteilungRepository;
import org.example.kalkulationsprogramm.repository.SichtregelRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SichtregelVerwaltungTest {

    @Mock
    private SichtregelRepository repository;
    @Mock
    private AbteilungRepository abteilungRepository;

    @InjectMocks
    private SichtregelVerwaltung verwaltung;

    @Test
    void lade_ohneGespeicherteRegel_liefertDenStandard() {
        when(repository.findAllById(anyCollection())).thenReturn(List.of());
        Map<SichtBereich, Sichtregel> regeln = verwaltung.lade(List.of(SichtBereich.KALENDER_URLAUB,
                SichtBereich.KALENDER_KRANKHEIT));
        assertThat(regeln.get(SichtBereich.KALENDER_URLAUB).isNurAbteilungen()).isFalse();
        assertThat(regeln.get(SichtBereich.KALENDER_KRANKHEIT).isNurAbteilungen()).isTrue();
        assertThat(regeln.get(SichtBereich.KALENDER_KRANKHEIT).getAbteilungIds()).isEmpty();
    }

    @Test
    void speichere_nurAbteilungen_mitBekanntenAbteilungen() {
        when(abteilungRepository.countByIdIn(Set.of(2L, 5L))).thenReturn(2L);
        when(repository.findById(SichtBereich.KALENDER_KRANKHEIT)).thenReturn(Optional.empty());
        when(repository.save(any(Sichtregel.class))).thenAnswer(inv -> inv.getArgument(0));

        Sichtregel r = verwaltung.speichere(SichtBereich.KALENDER_KRANKHEIT, true, List.of(5L, 2L, 5L));

        assertThat(r.isNurAbteilungen()).isTrue();
        assertThat(r.getAbteilungIds()).containsExactlyInAnyOrder(2L, 5L);
    }

    @Test
    void speichere_alle_leertDieAbteilungen() {
        Sichtregel alt = new Sichtregel(SichtBereich.KALENDER_URLAUB);
        alt.setNurAbteilungen(true);
        alt.setAbteilungIds(new java.util.HashSet<>(Set.of(3L)));
        when(repository.findById(SichtBereich.KALENDER_URLAUB)).thenReturn(Optional.of(alt));
        when(repository.save(any(Sichtregel.class))).thenAnswer(inv -> inv.getArgument(0));

        Sichtregel r = verwaltung.speichere(SichtBereich.KALENDER_URLAUB, false, List.of(99L));

        assertThat(r.isNurAbteilungen()).isFalse();
        assertThat(r.getAbteilungIds()).isEmpty();
        verify(abteilungRepository, never()).countByIdIn(anyCollection());
    }

    @Test
    void speichere_nurAbteilungen_leereListeIstErlaubt() {
        when(repository.findById(SichtBereich.KALENDER_KRANKHEIT)).thenReturn(Optional.empty());
        when(repository.save(any(Sichtregel.class))).thenAnswer(inv -> inv.getArgument(0));

        Sichtregel r = verwaltung.speichere(SichtBereich.KALENDER_KRANKHEIT, true, null);

        assertThat(r.isNurAbteilungen()).isTrue();
        assertThat(r.getAbteilungIds()).isEmpty();
    }

    @Test
    void speichere_unbekannteAbteilung_400() {
        when(abteilungRepository.countByIdIn(Set.of(5L, 999L))).thenReturn(1L);
        assertThatThrownBy(() -> verwaltung.speichere(SichtBereich.KALENDER_KRANKHEIT, true, List.of(5L, 999L)))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Unbekannte Abteilung.");
    }

    @Test
    void speichere_ungueltigeIds_400() {
        List<Long> mitNull = new ArrayList<>(Arrays.asList(5L, null));
        for (List<Long> ids : List.of(List.of(0L), List.of(-1L), mitNull)) {
            assertThatThrownBy(() -> verwaltung.speichere(SichtBereich.KALENDER_KRANKHEIT, true, ids))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Unbekannte Abteilung.");
        }
    }
}
