package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaTyp;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.dto.BwaUploadDto;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BwaHochladenServiceTest {

    private static final byte[] PDF = "%PDF-1.7 erfunden".getBytes();

    private BwaUploadRepository uploads;
    private BwaDateiablage ablage;
    private BwaDateiZugriff dateien;
    private BwaLeseService leseService;
    private BwaHochladenService service;
    private PlatformTransactionManager transaktionen;

    @BeforeEach
    void setUp() {
        uploads = mock(BwaUploadRepository.class);
        ablage = mock(BwaDateiablage.class);
        dateien = mock(BwaDateiZugriff.class);
        leseService = mock(BwaLeseService.class);
        transaktionen = mock(PlatformTransactionManager.class);
        service = new BwaHochladenService(uploads, ablage, dateien, leseService, transaktionen);
        when(ablage.speichere(any(byte[].class))).thenReturn("0b8f6a3e-1d2c-4f5a-9b7c-123456789abc.pdf");
        when(uploads.save(any(BwaUpload.class))).thenAnswer(a -> {
            BwaUpload b = a.getArgument(0);
            b.setId(11L);
            return b;
        });
        when(leseService.lies(any(), any(), anyBoolean())).thenReturn(new BwaLeseService.Kopfdaten(2026, 7));
    }

    private BwaUpload gespeichert() {
        ArgumentCaptor<BwaUpload> captor = ArgumentCaptor.forClass(BwaUpload.class);
        verify(uploads).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void speichertUnterEigenemNamenUndLiestSofort() {
        MultipartFile datei = new MockMultipartFile("datei", "../../etc/Summen und Salden.PDF", "application/pdf", PDF);

        BwaUploadDto dto = service.hochladen(datei, null, null);

        BwaUpload bwa = gespeichert();
        assertThat(bwa.getHerkunft()).isEqualTo(BwaHerkunft.HOCHGELADEN);
        assertThat(bwa.getGespeicherterDateiname()).isEqualTo("0b8f6a3e-1d2c-4f5a-9b7c-123456789abc.pdf");
        // Nur der reine Dateiname, ohne Pfad-Anteile, als Anzeigename.
        assertThat(bwa.getOriginalDateiname()).isEqualTo("Summen und Salden.PDF");
        assertThat(bwa.getJahr()).isEqualTo(2026);
        assertThat(bwa.getMonat()).isEqualTo(7);
        assertThat(bwa.getTyp()).isEqualTo(BwaTyp.MONATLICH);
        verify(leseService).lies(any(BwaUpload.class), eq(PDF), eq(true));
        assertThat(dto.getId()).isEqualTo(11L);
    }

    @Test
    void angegebenerMonatGehtVorDemText() {
        service.hochladen(new MockMultipartFile("datei", "a.pdf", "application/pdf", PDF), 2025, 12);

        BwaUpload bwa = gespeichert();
        assertThat(bwa.getJahr()).isEqualTo(2025);
        assertThat(bwa.getMonat()).isEqualTo(12);
    }

    @Test
    void ohneTextDerDateiname() {
        when(leseService.lies(any(), any(), anyBoolean())).thenReturn(new BwaLeseService.Kopfdaten(null, null));

        service.hochladen(new MockMultipartFile("datei", "BWA_2026-03.pdf", "application/pdf", PDF), null, null);

        assertThat(gespeichert().getMonat()).isEqualTo(3);
    }

    @Test
    void ohneMonatUndJahrWirdAbgelehntUndNichtsGespeichert() {
        when(leseService.lies(any(), any(), anyBoolean())).thenReturn(new BwaLeseService.Kopfdaten(null, null));

        assertThatThrownBy(() -> service.hochladen(
                new MockMultipartFile("datei", "scan.pdf", "application/pdf", PDF), null, null))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Monat und Jahr ließen sich nicht erkennen. Bitte von Hand angeben.")
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(422));
        verify(uploads, never()).save(any());
        verify(ablage, never()).speichere(any(byte[].class));
    }

    @Test
    void nurPdfNachEndungUndKopf() {
        String meldung = "Bitte eine PDF-Datei hochladen.";
        assertThatThrownBy(() -> service.hochladen(
                new MockMultipartFile("datei", "virus.exe", "application/pdf", PDF), null, null))
                .hasMessageContaining(meldung);
        assertThatThrownBy(() -> service.hochladen(
                new MockMultipartFile("datei", "getarnt.pdf", "application/pdf", "MZ\u0090 kein pdf".getBytes()), null, null))
                .hasMessageContaining(meldung);
        assertThatThrownBy(() -> service.hochladen(
                new MockMultipartFile("datei", "leer.pdf", "application/pdf", new byte[0]), null, null))
                .hasMessageContaining(meldung);
        assertThatThrownBy(() -> service.hochladen(null, null, null)).hasMessageContaining(meldung);
        verify(ablage, never()).speichere(any(byte[].class));
    }

    @Test
    void zuGrosseDatei() throws IOException {
        MultipartFile gross = mock(MultipartFile.class);
        when(gross.getOriginalFilename()).thenReturn("gross.pdf");
        when(gross.isEmpty()).thenReturn(false);
        when(gross.getSize()).thenReturn(20L * 1024 * 1024 + 1);

        assertThatThrownBy(() -> service.hochladen(gross, null, null))
                .hasMessageContaining("Die Datei ist größer als 20 MB.");
        verify(gross, never()).getBytes();
    }

    @Test
    void ungueltigesJahrOderMonat() {
        MockMultipartFile datei = new MockMultipartFile("datei", "a.pdf", "application/pdf", PDF);
        assertThatThrownBy(() -> service.hochladen(datei, 1999, 1)).hasMessageContaining("2000 und 2100");
        assertThatThrownBy(() -> service.hochladen(datei, 2026, 13)).hasMessageContaining("zwischen 1 und 12");
    }

    @Test
    void neuLesenLiestDieGespeicherteDatei() {
        BwaUpload bwa = new BwaUpload();
        bwa.setId(7L);
        bwa.setJahr(2026);
        bwa.setMonat(9);
        bwa.setHerkunft(BwaHerkunft.EMAIL);
        bwa.setDokumentArt(BwaDokumentArt.SUMMEN_SALDEN);
        when(uploads.findMitPositionen(7L)).thenReturn(Optional.of(bwa));
        when(dateien.lies(bwa)).thenReturn(Optional.of(PDF));

        service.neuLesen(7L);

        verify(leseService).lies(bwa, PDF, true);
        // Jahr und Monat bleiben beim neu Lesen, wie sie sind.
        assertThat(bwa.getMonat()).isEqualTo(9);
    }

    @Test
    void liestOhneOffeneTransaktion() {
        // Laden und Speichern sind je eine eigene kurze Transaktion; das (langsame) Lesen liegt dazwischen.
        BwaUpload bwa = new BwaUpload();
        bwa.setId(7L);
        bwa.setHerkunft(BwaHerkunft.EMAIL);
        when(uploads.findMitPositionen(7L)).thenReturn(Optional.of(bwa));
        when(dateien.lies(bwa)).thenReturn(Optional.of(PDF));

        service.neuLesen(7L);

        InOrder reihenfolge = inOrder(transaktionen, leseService, uploads);
        reihenfolge.verify(transaktionen).commit(any());
        reihenfolge.verify(leseService).lies(bwa, PDF, true);
        reihenfolge.verify(uploads).save(bwa);
        reihenfolge.verify(transaktionen).commit(any());
        verify(transaktionen, times(2)).getTransaction(any());
    }

    @Test
    void hochladenLiestVorDerTransaktionZumSpeichern() {
        service.hochladen(new MockMultipartFile("datei", "a.pdf", "application/pdf", PDF), 2025, 12);

        InOrder reihenfolge = inOrder(leseService, transaktionen, uploads);
        reihenfolge.verify(leseService).lies(any(), eq(PDF), eq(true));
        reihenfolge.verify(transaktionen).getTransaction(any());
        reihenfolge.verify(uploads).save(any());
        verify(transaktionen, times(1)).getTransaction(any());
    }

    @Test
    void dateiWirdGeloeschtWennSpeichernScheitert() {
        when(uploads.save(any(BwaUpload.class))).thenThrow(new IllegalStateException("Datenbank weg"));

        assertThatThrownBy(() -> service.hochladen(
                new MockMultipartFile("datei", "a.pdf", "application/pdf", PDF), 2025, 12))
                .isInstanceOf(IllegalStateException.class);
        verify(ablage).loesche("0b8f6a3e-1d2c-4f5a-9b7c-123456789abc.pdf");
    }

    @Test
    void neuLesenOhneDateiBeiHandBwa() {
        BwaUpload bwa = new BwaUpload();
        bwa.setId(7L);
        bwa.setHerkunft(BwaHerkunft.HAND);
        when(uploads.findMitPositionen(7L)).thenReturn(Optional.of(bwa));

        assertThatThrownBy(() -> service.neuLesen(7L))
                .hasMessageContaining("Diese BWA wurde von Hand angelegt und hat keine Datei.");
    }

    @Test
    void neuLesenMitVerschwundenerDatei() {
        BwaUpload bwa = new BwaUpload();
        bwa.setId(7L);
        bwa.setHerkunft(BwaHerkunft.EMAIL);
        when(uploads.findMitPositionen(7L)).thenReturn(Optional.of(bwa));
        when(dateien.lies(bwa)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.neuLesen(7L))
                .hasMessageContaining("Die Datei dieser BWA ist nicht mehr da.");
    }

    @Test
    void vormonatIstKeinRueckfallBeimHochladen() {
        // Anders als beim Mail-Import gibt es hier keinen geratenen Vormonat.
        assertThat(LocalDate.now()).isNotNull();
        when(leseService.lies(any(), any(), anyBoolean())).thenReturn(new BwaLeseService.Kopfdaten(2026, null));
        assertThatThrownBy(() -> service.hochladen(
                new MockMultipartFile("datei", "ohne.pdf", "application/pdf", PDF), null, null))
                .hasMessageContaining("Monat und Jahr ließen sich nicht erkennen.");
    }
}
