package org.example.kalkulationsprogramm.service.dateistaende;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.example.kalkulationsprogramm.dto.Projekt.ProjektDokumentResponseDto;
import org.example.kalkulationsprogramm.repository.DateiStaendeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class DokumentStaendeTest {

    private final DateiStaendeRepository koepfe = mock(DateiStaendeRepository.class);
    private final DokumentStaende dokumentStaende = new DokumentStaende(mock(StaendeVerwaltung.class), koepfe);

    /** Die Datei ist da schon gespeichert; ein Fehler beim Nachsehen darf nicht wie ein gescheitertes Hochladen aussehen. */
    @Test
    void fehlerBeimNachsehenLaesstDasHochladenGelingen() {
        ProjektDokumentResponseDto tabelle = new ProjektDokumentResponseDto();
        tabelle.setGespeicherterDateiname("abc.xlsx");
        when(koepfe.findEingeschaltete(any())).thenThrow(new QueryTimeoutException("zu langsam"));

        dokumentStaende.nachHochladen(false, List.of(tabelle));

        assertThat(tabelle.isStaendeMoeglich()).isTrue();
        assertThat(tabelle.isStaendeAktiv()).isFalse();
    }

    @Test
    void eineAbfrageFuerDieGanzeListe() {
        List<ProjektDokumentResponseDto> liste = List.of("a.xlsx", "b.sza", "c.pdf").stream().map(n -> {
            ProjektDokumentResponseDto dto = new ProjektDokumentResponseDto();
            dto.setGespeicherterDateiname(n);
            return dto;
        }).toList();
        when(koepfe.findEingeschaltete(any())).thenReturn(java.util.Set.of("b.sza"));

        dokumentStaende.ergaenze(liste);

        verify(koepfe).findEingeschaltete(List.of("a.xlsx", "b.sza"));
        assertThat(liste).extracting(ProjektDokumentResponseDto::isStaendeAktiv).containsExactly(false, true, false);
    }
}
