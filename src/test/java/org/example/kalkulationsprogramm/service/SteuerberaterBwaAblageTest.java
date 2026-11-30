package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaTyp;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.SteuerberaterKontakt;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.example.kalkulationsprogramm.service.bwa.BwaDateiZugriff;
import org.example.kalkulationsprogramm.service.bwa.BwaLeseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Ablage einer BWA aus einer Steuerberater-Mail: lesen über {@link BwaLeseService} (lokal zuerst,
 * KI nur mit Zustimmung), Monat aus dem Text oder dem Dateinamen, Idempotenz.
 */
@ExtendWith(MockitoExtension.class)
class SteuerberaterBwaAblageTest {

    private static final byte[] PDF = "%PDF-1.7".getBytes();

    @Mock
    private BwaUploadRepository bwaUploadRepository;
    @Mock
    private BwaDateiZugriff dateien;
    @Mock
    private BwaLeseService leseService;

    private SteuerberaterBwaAblage ablage;
    private SteuerberaterAnhang quelle;
    private SteuerberaterKontakt kanzlei;

    @BeforeEach
    void setUp() {
        ablage = new SteuerberaterBwaAblage(bwaUploadRepository, dateien, leseService);
        EmailAttachment anhang = new EmailAttachment();
        anhang.setOriginalFilename("BWA_2026-03.pdf");
        anhang.setStoredFilename("stored-bwa.pdf");
        Email email = new Email();
        ReflectionTestUtils.setField(email, "id", 42L);
        kanzlei = new SteuerberaterKontakt();
        kanzlei.setName("Steuerkanzlei Test");
        quelle = new SteuerberaterAnhang(anhang, email, kanzlei);
    }

    private BwaUpload gespeichert() {
        ArgumentCaptor<BwaUpload> captor = ArgumentCaptor.forClass(BwaUpload.class);
        verify(bwaUploadRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void liestDieBwaUndNimmtMonatUndJahrAusDemText() {
        when(dateien.lies(any())).thenReturn(Optional.of(PDF));
        when(leseService.lies(any(), eq(PDF), eq(true))).thenReturn(new BwaLeseService.Kopfdaten(2026, 2));

        ablage.legeAb(quelle, true);

        BwaUpload bwa = gespeichert();
        assertThat(bwa.getTyp()).isEqualTo(BwaTyp.MONATLICH);
        assertThat(bwa.getHerkunft()).isEqualTo(BwaHerkunft.EMAIL);
        assertThat(bwa.getJahr()).isEqualTo(2026);
        assertThat(bwa.getMonat()).isEqualTo(2);
        assertThat(bwa.getGespeicherterDateiname()).isEqualTo("stored-bwa.pdf");
        assertThat(bwa.getOriginalDateiname()).isEqualTo("BWA_2026-03.pdf");
        assertThat(bwa.getSteuerberater()).isSameAs(kanzlei);
        assertThat(bwa.getSourceEmail().getId()).isEqualTo(42L);
    }

    @Test
    void ohneMonatImTextKommtErAusDemDateinamen() {
        when(dateien.lies(any())).thenReturn(Optional.of(PDF));
        when(leseService.lies(any(), any(), anyBoolean())).thenReturn(new BwaLeseService.Kopfdaten(null, null));

        ablage.legeAb(quelle, true);

        BwaUpload bwa = gespeichert();
        assertThat(bwa.getJahr()).isEqualTo(2026);
        assertThat(bwa.getMonat()).isEqualTo(3);
    }

    @Test
    void fehlerBeimLesenLegtDieBwaTrotzdemAn() {
        when(dateien.lies(any())).thenReturn(Optional.of(PDF));
        when(leseService.lies(any(), any(), anyBoolean())).thenThrow(new IllegalStateException("kaputt"));

        ablage.legeAb(quelle, true);

        BwaUpload bwa = gespeichert();
        assertThat(bwa.getMonat()).isEqualTo(3);
        assertThat(bwa.getPositionen()).isEmpty();
    }

    @Test
    void bereitsImportierteBwaWirdUebersprungen() {
        when(bwaUploadRepository.existsBySourceEmailIdAndOriginalDateiname(42L, "BWA_2026-03.pdf"))
                .thenReturn(true);

        ablage.legeAb(quelle, true);

        verifyNoInteractions(leseService, dateien);
        verify(bwaUploadRepository, never()).save(any());
    }

    @Test
    void fehlendeDateiLegtNichtsAn() {
        when(dateien.lies(any())).thenReturn(Optional.empty());

        ablage.legeAb(quelle, true);

        verifyNoInteractions(leseService);
        verify(bwaUploadRepository, never()).save(any());
    }

    @Test
    void nachlaufUeberAlteMailsLiestOhneKi() {
        when(dateien.lies(any())).thenReturn(Optional.of(PDF));
        when(leseService.lies(any(), eq(PDF), eq(false))).thenReturn(new BwaLeseService.Kopfdaten(2026, 2));

        ablage.legeAb(quelle, false);

        verify(leseService).lies(any(), eq(PDF), eq(false));
        assertThat(gespeichert().getMonat()).isEqualTo(2);
    }
}
