package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.PositionenNichtLesbarException;
import org.junit.jupiter.api.Test;

/** Positionen nachlesen mit echter Dateisuche und echter KI-Kette bis zum HTTP-Aufruf. */
class PositionenNachleseDateienTest extends AnalyseMitKiAntwortBasis {

    @Test
    @org.junit.jupiter.api.DisplayName("Positionen nachlesen: speichert und ergaenzt die KI-Antwort")
    void positionenNachlesen() throws Exception {
        LieferantDokument dokument = musterDokument(604L);
        dokument.setTyp(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setId(604L);
        gd.setAiRawJson("{\"dokumentNummer\":\"AB-1\",\"artikelPositionen\":[]}");
        dokument.setGeschaeftsdaten(gd);
        when(dokumentRepository.findById(604L)).thenReturn(Optional.of(dokument));
        when(systemSettingsService.getGeminiApiKey()).thenReturn("dummy-test-key");
        HttpResponse<String> positionen = antwort(
                "{\"artikelPositionen\":[{\"bezeichnung\":\"Glasklemme V2A\",\"menge\":16}]}", "STOP");
        when(httpClientMock.<String>send(any(HttpRequest.class), any())).thenReturn(positionen);
        when(positionService.ersetzePositionen(any(), any(), any())).thenReturn(1);

        int anzahl = ketteMitEchtemMapper.nachlese().positionenNachlesen(604L);

        assertThat(anzahl).isEqualTo(1);
        verify(positionService).ersetzePositionen(org.mockito.ArgumentMatchers.same(gd),
                org.mockito.ArgumentMatchers.eq(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG), any());
        assertThat(gd.getAiRawJson()).contains("Glasklemme V2A").contains("AB-1");
        verify(lieferantGeschaeftsdokumentRepository).save(gd);
    }

    /**
     * Der Mail-Anhang-Ordner darf außerhalb von {@code upload.path} liegen. Findet die
     * Dateisuche die Datei dort, muss die KI-Analyse sie auch lesen dürfen – früher
     * erlaubte die Pfadprüfung nur {@code upload.path}.
     */
    @Test
    @org.junit.jupiter.api.DisplayName("Positionen nachlesen: Datei im Mail-Ordner außerhalb von upload.path wird gelesen")
    void positionenNachlesenAusMailOrdnerAusserhalbVonUploadPath() throws Exception {
        Path uploadPath = Files.createDirectories(tempUploadRoot.resolve("nur-upload"));
        Path mailOrdner = Files.createDirectories(tempUploadRoot.resolve("mail-ausserhalb"));
        Files.write(mailOrdner.resolve(DATEINAME), "%PDF-1.4 Dummy-Inhalt fuer den Test".getBytes());
        ketteMitEchtemMapper = baueService(new LieferantDokumentDateiService(uploadPath.toString(),
                uploadPath.toString(), mailOrdner.toString(), mailOrdner.resolve("lieferanten").toString(),
                mock(EmailAttachmentRepository.class)));

        LieferantDokument dokument = musterDokument(607L);
        dokument.setTyp(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setId(607L);
        gd.setAiRawJson("{\"dokumentNummer\":\"AB-2\",\"artikelPositionen\":[]}");
        dokument.setGeschaeftsdaten(gd);
        when(dokumentRepository.findById(607L)).thenReturn(Optional.of(dokument));
        when(systemSettingsService.getGeminiApiKey()).thenReturn("dummy-test-key");
        HttpResponse<String> positionen = antwort(
                "{\"artikelPositionen\":[{\"bezeichnung\":\"Glasklemme V2A\",\"menge\":4}]}", "STOP");
        when(httpClientMock.<String>send(any(HttpRequest.class), any())).thenReturn(positionen);
        when(positionService.ersetzePositionen(any(), any(), any())).thenReturn(1);

        assertThat(ketteMitEchtemMapper.nachlese().positionenNachlesen(607L)).isEqualTo(1);
        verify(httpClientMock).send(any(HttpRequest.class), any());
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Positionen nachlesen: nicht fuer Formulare, nicht ohne Dokument")
    void positionenNachlesenAbgelehnt() {
        LieferantDokument formular = musterDokument(605L);
        formular.setTyp(LieferantDokumentTyp.SONSTIG);
        formular.setGeschaeftsdaten(new LieferantGeschaeftsdokument());
        when(dokumentRepository.findById(605L)).thenReturn(Optional.of(formular));
        when(dokumentRepository.findById(999L)).thenReturn(Optional.empty());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ketteMitEchtemMapper.nachlese().positionenNachlesen(605L))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ketteMitEchtemMapper.nachlese().positionenNachlesen(999L))
                .isInstanceOf(java.util.NoSuchElementException.class);
        verifyNoInteractions(positionService);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Positionen nachlesen: Datei-Fehler verraten keinen Serverpfad")
    void positionenNachlesenOhneServerpfadImFehler() throws Exception {
        LieferantDokument dokument = musterDokument(606L);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setGeschaeftsdaten(new LieferantGeschaeftsdokument());
        dokument.setGespeicherterDateiname("gibt-es-nicht.pdf");
        when(dokumentRepository.findById(606L)).thenReturn(Optional.of(dokument));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ketteMitEchtemMapper.nachlese().positionenNachlesen(606L))
                .isInstanceOf(PositionenNichtLesbarException.class)
                .hasMessageNotContaining(tempUploadRoot.toString());
        verifyNoInteractions(positionService, httpClientMock);
    }
}
