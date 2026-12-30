package org.example.kalkulationsprogramm.service.fassung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Doppel 5 wird gelöscht, Beleg 1 bleibt: Was über 5 festgelegt war, gilt danach für 1. */
@ExtendWith(MockitoExtension.class)
class ErsetzungUmzugTest {

    @Mock
    LieferantDokumentErsetzungRepository ersetzungen;
    @InjectMocks
    ErsetzungUmzug umzug;

    private static LieferantDokumentErsetzung antwort(long neu, long alt, ErsetzungsEntscheidung e) {
        return new LieferantDokumentErsetzung(neu, alt, e, null, false);
    }

    @Test
    void antwortenZiehenInBeidenRollenUm() {
        var alsAlt = antwort(9, 5, ErsetzungsEntscheidung.NEUE_VERSION);
        var alsNeu = antwort(5, 8, ErsetzungsEntscheidung.BEIDE_GELTEN);
        when(ersetzungen.findeZuDokumenten(Set.of(5L, 1L))).thenReturn(List.of(alsAlt, alsNeu));

        umzug.zieheUm(5L, 1L);

        assertThat(alsAlt.getAltDokumentId()).isEqualTo(1L);
        assertThat(alsNeu.getNeuDokumentId()).isEqualTo(1L);
    }

    @Test
    void bleibenderBelegBehaeltSeineEigeneAntwort() {
        var amDoppel = antwort(9, 5, ErsetzungsEntscheidung.NEUE_VERSION);
        var amBleibenden = antwort(7, 1, ErsetzungsEntscheidung.NEUE_VERSION);
        var gleichesPaar = antwort(7, 5, ErsetzungsEntscheidung.BEIDE_GELTEN);
        var untereinander = antwort(5, 1, ErsetzungsEntscheidung.BEIDE_GELTEN);
        when(ersetzungen.findeZuDokumenten(Set.of(5L, 1L)))
                .thenReturn(List.of(amDoppel, amBleibenden, gleichesPaar, untereinander));

        umzug.zieheUm(5L, 1L);

        verify(ersetzungen).delete(amDoppel);
        verify(ersetzungen).delete(gleichesPaar);
        verify(ersetzungen).delete(untereinander);
        verify(ersetzungen, never()).delete(amBleibenden);
        verify(ersetzungen, never()).save(any());
    }
}
