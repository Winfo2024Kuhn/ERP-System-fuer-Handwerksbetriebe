package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.http.HttpRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.testsupport.LogMitschnitt;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * Datenschutz beim Auslesen: Log und Fehlermeldungen nennen weder Serverpfade noch Dateinamen noch Inhalte.
 * Mitgeschnitten werden alle Klassen, auf die sich das Auslesen verteilt ({@link AnalyseKette#mitLog}).
 */
class DokumentAnalyseLogTest extends AnalyseMitKiAntwortBasis {

    @Test
    @org.junit.jupiter.api.DisplayName("Datei-Pruefung: Meldungen nennen weder Serverpfad noch Dateinamen")
    void dateiPruefungOhneServerpfadInMeldung() {
        Path ausserhalb = tempUploadRoot.getRoot().resolve("nicht-erlaubt").resolve(DATEINAME_MIT_NAMEN);
        Path fehlt = tempUploadRoot.resolve("attachments").resolve(DATEINAME_MIT_NAMEN);

        assertThat(fehlerDerDateiPruefung(ausserhalb))
                .isInstanceOf(SecurityException.class)
                .hasMessageNotContaining("nicht-erlaubt")
                .hasMessageNotContaining("Max_Mustermann");
        assertThat(fehlerDerDateiPruefung(fehlt))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining(tempUploadRoot.toString())
                .hasMessageNotContaining("Max_Mustermann");
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Datei-Pruefung: gesperrte Datei gilt als nicht lesbar")
    void dateiPruefungLehntGesperrteDateiAb() throws Exception {
        Path gesperrt = Files.write(tempUploadRoot.resolve("attachments").resolve(DATEINAME_MIT_NAMEN),
                "%PDF-1.4 Dummy-Inhalt fuer den Test".getBytes());
        assumeTrue(
                gesperrt.toFile().setReadable(false) && !Files.isReadable(gesperrt),
                "Leserechte lassen sich hier nicht entziehen (Windows oder root)");

        assertThat(fehlerDerDateiPruefung(gesperrt))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("Max_Mustermann");
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Abgelehnte Datei: Log nennt nur Dokument-ID und Fehlerart")
    void abgelehnteDateiOhneServerpfadImLog() {
        Path ausserhalb = tempUploadRoot.getRoot().resolve("nicht-erlaubt").resolve(DATEINAME_MIT_NAMEN);
        Path fehlt = tempUploadRoot.resolve("attachments").resolve(DATEINAME_MIT_NAMEN);
        LieferantDokument dokument = musterDokument(608L);
        when(dokumentRepository.findById(608L)).thenReturn(Optional.of(dokument));

        List<String> log = mitLog(() -> {
            assertThat(ketteMitEchtemMapper.vorschau().analyzeFile(ausserhalb, ORIGINALNAME_MIT_NAMEN)).isNull();
            assertThat(ketteMitEchtemMapper.vorschau().analyzeFileForMultipleInvoices(fehlt, ORIGINALNAME_MIT_NAMEN))
                    .isEmpty();
            assertThat(ketteMitEchtemMapper.service().analyzeAndReturnData(fehlt, ORIGINALNAME_MIT_NAMEN)).isNull();
            assertThat(ketteMitEchtemMapper.service().analysiereDokument(dokument, ausserhalb)).isNull();
        });

        assertThat(log).noneMatch(zeile -> zeile.contains("Max_Mustermann")
                || zeile.contains("nicht-erlaubt") || zeile.contains(tempUploadRoot.toString()));
        // Jeder Fehler steht weiter im Log, nur eben mit Fehlerart statt Pfad.
        assertThat(log).contains(
                "Fehler bei Dateianalyse: SecurityException",
                "Fehler bei Multi-Invoice-Analyse: IllegalArgumentException",
                "Fehler bei Dateianalyse: IllegalArgumentException",
                "Fehler bei analyzeAndReturnData: IllegalArgumentException",
                "Fehler bei Dokumentanalyse für Dokument 608: SecurityException");
        verifyNoInteractions(httpClientMock);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Lesefehler nach der Datei-Pruefung: Log nennt nur Dokument-ID und Fehlerart")
    void lesefehlerOhneServerpfadImLog() {
        // Zwischen Prüfung und Lesen verschwunden (z. B. aufgeräumte Temp-Datei)
        Path verschwunden = tempUploadRoot.resolve("attachments").resolve(DATEINAME_MIT_NAMEN);

        List<String> log = mitLog(() -> {
            assertThat(ketteMitEchtemMapper.kiAnalyse().analysierePerKi(verschwunden, "application/pdf", 609L, true))
                    .extracting("datenquelle").isEqualTo("AI_ERROR");
            assertThat(ketteMitEchtemMapper.vorschau().analysierePerKiFuerPreview(
                    verschwunden, ORIGINALNAME_MIT_NAMEN)).isNull();
        });

        assertThat(log).noneMatch(zeile -> zeile.contains("Max_Mustermann")
                || zeile.contains(tempUploadRoot.toString()));
        assertThat(log).contains(
                "KI-Analyse fehlgeschlagen für Dokument 609: NoSuchFileException",
                "KI-Preview fehlgeschlagen: NoSuchFileException");
        verifyNoInteractions(httpClientMock);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Datei-Suche: Log nennt Dokument-ID statt Dateinamen")
    void dateiSucheOhneDateinamenImLog() {
        LieferantDokument fehlt = musterDokument(610L);
        fehlt.setGespeicherterDateiname(DATEINAME_MIT_NAMEN);
        LieferantDokument ausserhalb = musterDokument(611L);
        ausserhalb.setGespeicherterDateiname("../../" + DATEINAME_MIT_NAMEN);
        when(dokumentRepository.findById(610L)).thenReturn(Optional.of(fehlt));
        when(dokumentRepository.findById(611L)).thenReturn(Optional.of(ausserhalb));

        Runnable aktion = () -> {
            assertThat(ketteMitEchtemMapper.service().analysiereDokument(fehlt)).isNull();
            assertThat(ketteMitEchtemMapper.service().analysiereDokument(ausserhalb)).isNull();
        };
        List<String> log = mitLog(aktion);
        log.addAll(LogMitschnitt.von(LieferantDokumentDateiService.class, aktion));

        assertThat(log).noneMatch(zeile -> zeile.contains("Max_Mustermann")
                || zeile.contains(tempUploadRoot.toString()));
        assertThat(log).contains(
                "Konnte Datei nicht finden für Dokument 610",
                "Konnte Datei nicht finden für Dokument 611");
        verifyNoInteractions(httpClientMock);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("ZUGFeRD und XML: Log nennt Dokument-ID statt Dateinamen und Inhalt")
    void strukturierteDatenOhneDateinamenImLog() {
        LieferantDokument dokument = musterDokument(612L);
        Path pdf = tempUploadRoot.resolve("attachments").resolve(DATEINAME);
        when(zugferdExtractorService.extract(anyString(), anyString()))
                .thenReturn(new ZugferdDaten())
                .thenThrow(new IllegalStateException("Nicht lesbar: " + DATEINAME_MIT_NAMEN));

        List<String> log = mitLog(() -> {
            assertThat(ketteMitEchtemMapper.eRechnung().versucheZugferdExtraktion(pdf, DATEINAME_MIT_NAMEN, dokument))
                    .isNull();
            assertThat(ketteMitEchtemMapper.eRechnung().versucheZugferdExtraktion(pdf, DATEINAME_MIT_NAMEN, dokument))
                    .isNull();
            assertThat(ketteMitEchtemMapper.eRechnung().versucheXmlExtraktion("<Lieferschein/>", dokument)).isNull();
            ketteMitEchtemMapper.eRechnung().versucheXmlExtraktion(
                    "<Invoice><Name>Max_Mustermann</Name></Invoice>", dokument);
        });

        assertThat(log).noneMatch(zeile -> zeile.contains("Max_Mustermann"));
        assertThat(log).contains(
                "Keine ZUGFeRD-Daten in PDF von Dokument 612",
                "ZUGFeRD-Extraktion fehlgeschlagen für Dokument 612: IllegalStateException",
                "XML von Dokument 612 ist keine Rechnung",
                "XML-Rechnung gefunden für Dokument 612");
    }

    @Test
    @org.junit.jupiter.api.DisplayName("KI-Fehler: Log nennt nur Laenge und Fehlerart, nie den Inhalt")
    void kiFehlerOhneInhaltImLog() throws Exception {
        String abgeschnitten = "{\"dokumentNummer\":\"RE-2026-0904\",\"lieferant\":\"Max_Mustermann\","
                + "\"betragBrutto\":";
        when(systemSettingsService.getGeminiApiKey()).thenReturn("dummy-test-key");
        when(httpClientMock.<String>send(any(HttpRequest.class), any()))
                .thenThrow(new java.io.IOException("Verbindung abgebrochen bei " + DATEINAME_MIT_NAMEN));

        List<String> log = mitLog(() -> {
            assertThat(ketteMitEchtemMapper.antwortLeser().mapJsonToData(abgeschnitten)).isNull();
            assertThat(ketteMitEchtemMapper.vorschauLeser().parseJsonToAnalyzeResponse(abgeschnitten)).isNull();
            assertThat(ketteMitEchtemMapper.kiAufruf().rufKiMitPrompt(
                    new byte[] {1, 2, 3}, "application/pdf", "Wie viele Dokumente?")).isNull();
        });

        assertThat(log).noneMatch(zeile -> zeile.contains("Max_Mustermann") || zeile.contains("RE-2026-0904"));
        assertThat(log)
                .anyMatch(zeile -> zeile.startsWith(
                        "Fehler beim Parsen der KI-Response (" + abgeschnitten.length() + " Zeichen): "))
                .anyMatch(zeile -> zeile.startsWith("Fehler beim Parsen der KI-Antwort"))
                .contains("KI-Multi-Doc-Aufruf fehlgeschlagen: KiAnbieterFehler");
        // Der Schlüssel reist im Header, nie in der URL – die steht in Fehlermeldungen.
        ArgumentCaptor<HttpRequest> anfrage = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClientMock).send(anfrage.capture(), any());
        assertThat(anfrage.getValue().uri().toString()).doesNotContain("dummy-test-key");
        assertThat(anfrage.getValue().headers().firstValue("x-goog-api-key")).hasValue("dummy-test-key");
    }

    @Test
    @org.junit.jupiter.api.DisplayName("KI-Fehler mit Wiederholung: Log nennt nur Fehlerart, Schluessel im Header")
    void kiWiederholungOhneInhaltImLog() throws Exception {
        when(systemSettingsService.getGeminiApiKey()).thenReturn("dummy-test-key");
        when(httpClientMock.<String>send(any(HttpRequest.class), any()))
                .thenThrow(new IllegalStateException("Antwort nicht lesbar: Max_Mustermann"));

        List<String> log = mitLog(() -> assertThat(ketteMitEchtemMapper.kiAufruf().rufDokumentAnalyse(
                new byte[] {1, 2, 3}, "application/pdf", false, false)).isNull());

        assertThat(log).noneMatch(zeile -> zeile.contains("Max_Mustermann"));
        assertThat(log).contains(
                "[KI] Exception bei Versuch 1/3: IllegalStateException",
                "[KI] Alle Versuche fehlgeschlagen. Letzter Fehler: IllegalStateException");
        ArgumentCaptor<HttpRequest> anfrage = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClientMock).send(anfrage.capture(), any());
        assertThat(anfrage.getValue().uri().toString()).doesNotContain("dummy-test-key");
        assertThat(anfrage.getValue().headers().firstValue("x-goog-api-key")).hasValue("dummy-test-key");
    }

    /** Fehler der Datei-Prüfung (Temp-Dateien erlaubt). */
    private Throwable fehlerDerDateiPruefung(Path pfad) {
        return catchThrowable(() -> ketteMitEchtemMapper.dateiZugriff().validiereAnalyseDateiPfad(pfad, true));
    }

    private List<String> mitLog(Runnable aktion) {
        return AnalyseKette.mitLog(aktion);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Ohne KI-Schlüssel verlässt kein Dokument den Betrieb")
    void ohneSchluesselKeinAufrufAnGemini() {
        when(systemSettingsService.getGeminiApiKey()).thenReturn("");

        String antwort = ketteMitEchtemMapper.kiAufruf().rufKiMitPrompt(
                new byte[] {1, 2, 3}, "application/pdf", "Wie viele Dokumente?");

        org.assertj.core.api.Assertions.assertThat(antwort).isNull();
        verifyNoInteractions(httpClientMock);
    }
}
