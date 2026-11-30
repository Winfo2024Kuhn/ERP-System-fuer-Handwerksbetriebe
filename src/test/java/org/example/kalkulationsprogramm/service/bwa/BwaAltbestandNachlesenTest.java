package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Altbestand einmal lokal nachlesen: nie KI, Fehler je BWA nur geloggt, kein Endloslauf. */
class BwaAltbestandNachlesenTest {

    private static final byte[] PDF = "%PDF-1.7".getBytes();

    private BwaUploadRepository uploads;
    private BwaDateiZugriff dateien;
    private BwaLeseService leseService;
    private BwaAltbestandNachlesen nachlauf;

    @BeforeEach
    void setUp() {
        uploads = mock(BwaUploadRepository.class);
        dateien = mock(BwaDateiZugriff.class);
        leseService = mock(BwaLeseService.class);
        nachlauf = new BwaAltbestandNachlesen(uploads, dateien, leseService, mock(PlatformTransactionManager.class),
                true, 2);
    }

    private BwaUpload bwa(long id, String name) {
        BwaUpload b = new BwaUpload();
        b.setId(id);
        b.setHerkunft(BwaHerkunft.EMAIL);
        b.setOriginalDateiname(name);
        when(uploads.findMitPositionen(id)).thenReturn(Optional.of(b));
        return b;
    }

    @Test
    void liestJedeBwaNurLokal() {
        BwaUpload a = bwa(1L, "a_Summen_und_Salden.pdf");
        BwaUpload b = bwa(2L, "b_Summen_und_Salden.pdf");
        when(uploads.findIdsZumNachlesen(any(Pageable.class))).thenReturn(List.of(1L, 2L), List.of());
        when(dateien.lies(any())).thenReturn(Optional.of(PDF));

        int gelesen = nachlauf.nachlesen();

        assertThat(gelesen).isEqualTo(2);
        verify(leseService).lies(a, PDF, false);
        verify(leseService).lies(b, PDF, false);
        verify(leseService, never()).lies(any(), any(), eq(true));
        verify(uploads).save(a);
        verify(uploads).save(b);
    }

    @Test
    void ohneDateiEntscheidetDerNameUndDieBwaGiltAlsVersucht() {
        BwaUpload a = bwa(1L, "2026_Vorjahresvergleich.pdf");
        when(uploads.findIdsZumNachlesen(any(Pageable.class))).thenReturn(List.of(1L), List.of());
        when(dateien.lies(a)).thenReturn(Optional.empty());

        nachlauf.nachlesen();

        assertThat(a.getDokumentArt()).isEqualTo(BwaDokumentArt.AUSWERTUNG);
        assertThat(a.getAnalyseDatum()).isNotNull();
        verify(leseService, never()).lies(any(), any(), anyBoolean());
        verify(uploads).save(a);
    }

    @Test
    void fehlerBeiEinerBwaHaeltDenLaufNichtAufUndMarkiertSie() {
        BwaUpload a = bwa(1L, "a.pdf");
        BwaUpload b = bwa(2L, "b.pdf");
        when(uploads.findIdsZumNachlesen(any(Pageable.class))).thenReturn(List.of(1L, 2L), List.of());
        when(dateien.lies(any())).thenReturn(Optional.of(PDF));
        when(leseService.lies(eq(a), any(), anyBoolean())).thenThrow(new IllegalStateException("kaputt"));

        int gelesen = nachlauf.nachlesen();

        assertThat(gelesen).isEqualTo(1);
        assertThat(a.getAnalyseDatum()).isNotNull();
        verify(uploads).save(a);
        verify(leseService).lies(b, PDF, false);
    }

    @Test
    void brichtAbWennSichNichtsAendert() {
        bwa(1L, "a.pdf");
        when(uploads.findIdsZumNachlesen(any(Pageable.class))).thenReturn(List.of(1L));
        when(dateien.lies(any())).thenReturn(Optional.of(PDF));
        BwaAltbestandNachlesen einzeln = new BwaAltbestandNachlesen(uploads, dateien, leseService,
                mock(PlatformTransactionManager.class), true, 1);

        einzeln.nachlesen();

        // Zweiter Block mit denselben IDs: Schutz gegen eine Endlosschleife.
        verify(uploads, times(2)).findIdsZumNachlesen(any(Pageable.class));
    }

    @Test
    void ausgeschaltetLaeuftNicht() {
        BwaAltbestandNachlesen aus = new BwaAltbestandNachlesen(uploads, dateien, leseService,
                mock(PlatformTransactionManager.class), false, 2);

        aus.geplant();

        verify(uploads, never()).findIdsZumNachlesen(any(Pageable.class));
    }
}
