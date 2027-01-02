package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.only;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.PreisQuelle;
import org.example.kalkulationsprogramm.service.dokumentanalyse.AnalyseMitKiAntwortBasis;
import org.example.kalkulationsprogramm.service.textbezug.BelegEingeordnet;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Auslesen und Speichern eines Belegs samt Meldung an die Preisübernahme, mit echter KI-Kette bis zum HTTP-Aufruf. */
class DokumentAnalyseServiceTest extends AnalyseMitKiAntwortBasis {

    @Test
    @org.junit.jupiter.api.DisplayName(
            "RECHNUNG mit Artikelpositionen -> PreisUebernahmeEvent wird nach der KI-Analyse veroeffentlicht")
    void rechnungMitArtikelpositionen_veroeffentlichtPreisUebernahmeEvent() throws Exception {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        lieferant.setLieferantenname("Musterlieferant GmbH");

        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(501L);
        dokument.setLieferant(lieferant);
        dokument.setOriginalDateiname(DATEINAME);
        dokument.setGespeicherterDateiname(DATEINAME);

        String analyseJson = """
                {
                  "dokumentTyp": "RECHNUNG",
                  "istGeschaeftsdokument": true,
                  "dokumentNummer": "RE-2026-0815",
                  "dokumentDatum": "2026-03-14",
                  "betragBrutto": 119.00,
                  "confidence": 0.95,
                  "artikelPositionen": [
                    {
                      "externeArtikelnummer": "MUSTER-001",
                      "einzelpreis": 62.00,
                      "preiseinheit": "Stück",
                      "mengeneinheit": "Stück"
                    }
                  ]
                }
                """;
        stelleKiAntwortBereit(dokument, analyseJson);

        ketteMitEchtemMapper.service().analysiereDokument(dokument);

        ArgumentCaptor<PreisUebernahmeEvent> captor = ArgumentCaptor.forClass(PreisUebernahmeEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        PreisUebernahmeEvent event = captor.getValue();

        assertThat(event.lieferant()).isSameAs(lieferant);
        assertThat(event.quelle()).isEqualTo(PreisQuelle.RECHNUNG);
        assertThat(event.belegnummer()).isEqualTo("RE-2026-0815");
        assertThat(event.positionen()).hasSize(1);
        PreisUebernahmeService.Position position = event.positionen().getFirst();
        assertThat(position.externeArtikelnummer()).isEqualTo("MUSTER-001");
        assertThat(position.einzelpreis()).isEqualByComparingTo("62.00");
    }

    @Test
    @org.junit.jupiter.api.DisplayName(
            "LIEFERSCHEIN -> analysiereDokument() veroeffentlicht KEIN PreisUebernahmeEvent")
    void lieferschein_veroeffentlichtKeinEvent() throws Exception {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(2L);
        lieferant.setLieferantenname("Musterlieferant GmbH");

        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(502L);
        dokument.setLieferant(lieferant);
        dokument.setOriginalDateiname(DATEINAME);
        dokument.setGespeicherterDateiname(DATEINAME);

        String analyseJson = """
                {
                  "dokumentTyp": "LIEFERSCHEIN",
                  "istGeschaeftsdokument": true,
                  "dokumentNummer": "LS-2026-0815",
                  "dokumentDatum": "2026-03-14",
                  "confidence": 0.9,
                  "artikelPositionen": [
                    {
                      "externeArtikelnummer": "MUSTER-001",
                      "einzelpreis": 62.00,
                      "preiseinheit": "Stück",
                      "mengeneinheit": "Stück"
                    }
                  ]
                }
                """;
        stelleKiAntwortBereit(dokument, analyseJson);

        ketteMitEchtemMapper.service().analysiereDokument(dokument);

        // Kein Preis-Ereignis – nur die Einordnung in die Dokumentenkette wird gemeldet
        verify(eventPublisher, only()).publishEvent(new BelegEingeordnet(502L));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "GUTSCHRIFT, GUTSCHRIFT, GU-2026-001",
            "GUTSCHRIFT, RECHNUNG, GU-2026-001",
            "SONSTIG, GUTSCHRIFT, RE-2026-001-KORR"
    })
    void speichertErneutAnalysierteKiGutschriftMitNegativenBetraegen(
            LieferantDokumentTyp gespeicherterTyp, String erkannterTyp, String nummer) throws Exception {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(501L);
        dokument.setTyp(gespeicherterTyp);
        dokument.setLieferant(lieferant);
        dokument.setOriginalDateiname(DATEINAME);
        dokument.setGespeicherterDateiname(DATEINAME);
        stelleKiAntwortBereit(dokument, """
                {"dokumentTyp":"%s", "dokumentNummer":"%s",
                 "betragNetto":100.00, "betragBrutto":119.00, "confidence":0.95}
                """.formatted(erkannterTyp, nummer));

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(dokument);

        assertThat(result).isNotNull();
        assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.GUTSCHRIFT);
        assertThat(result.getBetragNetto()).isEqualByComparingTo("-100.00");
        assertThat(result.getBetragBrutto()).isEqualByComparingTo("-119.00");
        ArgumentCaptor<LieferantGeschaeftsdokument> gespeichert =
                ArgumentCaptor.forClass(LieferantGeschaeftsdokument.class);
        verify(lieferantGeschaeftsdokumentRepository).saveAndFlush(gespeichert.capture());
        assertThat(gespeichert.getValue().getBetragBrutto()).isEqualByComparingTo("-119.00");
    }

    @SuppressWarnings("unchecked")
    @Test
    @org.junit.jupiter.api.DisplayName("Rechnung: alle Positionen werden nach dem Speichern abgelegt")
    void rechnungSpeichertPositionen() throws Exception {
        LieferantDokument dokument = musterDokument(601L);
        stelleKiAntwortBereit(dokument, """
                {"dokumentTyp":"RECHNUNG","dokumentNummer":"RE-2026-0901","dokumentDatum":"2026-09-01",
                 "betragNetto":145.00,"betragBrutto":172.55,"confidence":0.95,
                 "artikelPositionen":[
                   {"positionNr":1,"positionsArt":"WARE","externeArtikelnummer":"MUSTER-001",
                    "bezeichnung":"Flachstahl 50x5","menge":10,"gesamtpreisNetto":100.00},
                   {"positionNr":2,"positionsArt":"NEBENKOSTEN","bezeichnung":"Fracht","gesamtpreisNetto":45.00}]}
                """);

        ketteMitEchtemMapper.service().analysiereDokument(dokument);

        ArgumentCaptor<List<org.example.kalkulationsprogramm.domain.AusgelesenePosition>> captor =
                ArgumentCaptor.forClass(List.class);
        verify(positionService).ersetzePositionen(any(LieferantGeschaeftsdokument.class),
                org.mockito.ArgumentMatchers.eq(LieferantDokumentTyp.RECHNUNG), captor.capture());
        assertThat(captor.getValue()).hasSize(2);
        assertThat(captor.getValue().get(1).positionsArt())
                .isEqualTo(org.example.kalkulationsprogramm.domain.PositionsArt.NEBENKOSTEN);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Formular (SONSTIG): keine Geschaeftsdaten, keine Positionen")
    void formularOhnePositionen() throws Exception {
        LieferantDokument dokument = musterDokument(602L);
        stelleKiAntwortBereit(dokument, """
                {"dokumentTyp":"SONSTIG","istGeschaeftsdokument":false,"artikelPositionen":[]}""");

        ketteMitEchtemMapper.service().analysiereDokument(dokument);

        // null = "nicht ausgelesen": es wird nichts gespeichert
        verify(positionService).ersetzePositionen(any(), any(), org.mockito.ArgumentMatchers.isNull());
    }

    @SuppressWarnings("unchecked")
    @Test
    @org.junit.jupiter.api.DisplayName("Antwort am Ausgabelimit: Kopfdaten ohne Positionen, Positionen seitenweise")
    void abgeschnitteneAntwortLiestPositionenSeitenweise() throws Exception {
        LieferantDokument dokument = musterDokument(603L);
        // Echte zweiseitige PDF, damit sich das Dokument aufteilen laesst
        try (var pdf = new org.apache.pdfbox.pdmodel.PDDocument()) {
            pdf.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            pdf.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            pdf.save(tempUploadRoot.resolve("attachments").resolve(DATEINAME).toFile());
        }
        stelleRepositoriesBereit(dokument);
        String kopf = """
                {"dokumentTyp":"RECHNUNG","dokumentNummer":"RE-2026-0902","dokumentDatum":"2026-09-02",
                 "betragNetto":250.00,"betragBrutto":297.50,"confidence":0.9,"artikelPositionen":[]}""";
        String positionen = """
                {"artikelPositionen":[{"bezeichnung":"Flachstahl 50x5","gesamtpreisNetto":100},
                 {"bezeichnung":"Rundrohr 42,4x2","gesamtpreisNetto":150}]}""";
        HttpResponse<String> abgeschnitten = antwort("{\"dokumentTyp\":\"RECHNUNG\",\"artikelPos", "MAX_TOKENS");
        HttpResponse<String> kopfAntwort = antwort(kopf, "STOP");
        HttpResponse<String> positionsAntwort = antwort(positionen, "STOP");
        when(httpClientMock.<String>send(any(HttpRequest.class), any()))
                .thenReturn(abgeschnitten, kopfAntwort, positionsAntwort);

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(dokument);

        ArgumentCaptor<List<org.example.kalkulationsprogramm.domain.AusgelesenePosition>> captor =
                ArgumentCaptor.forClass(List.class);
        verify(positionService).ersetzePositionen(any(LieferantGeschaeftsdokument.class),
                org.mockito.ArgumentMatchers.eq(LieferantDokumentTyp.RECHNUNG), captor.capture());
        assertThat(captor.getValue()).extracting(org.example.kalkulationsprogramm.domain.AusgelesenePosition::bezeichnung)
                .containsExactly("Flachstahl 50x5", "Rundrohr 42,4x2");
        // Positionen stehen auch in der KI-Antwort – dort liest sie der Dokumentenabgleich
        assertThat(result.getAiRawJson()).contains("Rundrohr 42,4x2");
        assertThat(result.getDokumentNummer()).isEqualTo("RE-2026-0902");
    }

    @Test
    @org.junit.jupiter.api.DisplayName("KI-Ergebnis wird vor dem Speichern an sein Dokument gehaengt (@MapsId)")
    void kiErgebnisKenntSeinDokument() throws Exception {
        LieferantDokument dokument = musterDokument(610L);
        stelleKiAntwortBereit(dokument, """
                {"dokumentTyp":"RECHNUNG","dokumentNummer":"RE-2026-0610","confidence":0.9}""");

        ketteMitEchtemMapper.service().analysiereDokument(dokument);

        ArgumentCaptor<LieferantGeschaeftsdokument> gespeichert =
                ArgumentCaptor.forClass(LieferantGeschaeftsdokument.class);
        verify(lieferantGeschaeftsdokumentRepository).saveAndFlush(gespeichert.capture());
        assertThat(gespeichert.getValue().getDokument()).isSameAs(dokument);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Erneute KI-Analyse aktualisiert vorhandene Geschaeftsdaten statt neue anzulegen")
    void erneuteKiAnalyseAktualisiertVorhandeneGeschaeftsdaten() throws Exception {
        LieferantDokument zeugnis = musterDokument(611L);
        zeugnis.setTyp(LieferantDokumentTyp.WERKSTOFFZEUGNIS);
        LieferantGeschaeftsdokument vorhanden = new LieferantGeschaeftsdokument();
        vorhanden.setId(611L);
        vorhanden.setDokument(zeugnis);
        vorhanden.setBezahlt(true);
        vorhanden.setManuellePruefungErforderlich(true);
        zeugnis.setGeschaeftsdaten(vorhanden);
        stelleKiAntwortBereit(zeugnis, """
                {"dokumentTyp":"WERKSTOFFZEUGNIS","dokumentNummer":"ZND-0611","confidence":0.9,
                 "artikelPositionen":[{"bezeichnung":"Flachstahl","werkstoff":"S235JR","charge":"123456"}]}""");

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(zeugnis);

        assertThat(result).isSameAs(vorhanden);
        assertThat(vorhanden.getDokumentNummer()).isEqualTo("ZND-0611");
        assertThat(vorhanden.getManuellePruefungErforderlich()).isFalse();
        assertThat(vorhanden.getBezahlt()).isTrue();
        verify(lieferantGeschaeftsdokumentRepository).saveAndFlush(org.mockito.ArgumentMatchers.same(vorhanden));
        verify(positionService).ersetzePositionen(org.mockito.ArgumentMatchers.same(vorhanden),
                org.mockito.ArgumentMatchers.eq(LieferantDokumentTyp.WERKSTOFFZEUGNIS),
                org.mockito.ArgumentMatchers.argThat(positionen -> positionen != null && positionen.size() == 1));
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Reanalyse: KI ersetzt vorhandene ZUGFeRD-Daten und -Positionen nicht")
    void kiErsetztStrukturierteDatenNicht() throws Exception {
        LieferantDokument dokument = musterDokument(616L);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument vorhanden = vorhandeneDaten(dokument);
        vorhanden.setId(616L);
        vorhanden.setDokumentNummer("RE-2026-0616");
        vorhanden.setBetragBrutto(new BigDecimal("119.00"));
        vorhanden.setDatenquelle("ZUGFERD");
        stelleKiAntwortBereit(dokument, """
                {"dokumentTyp":"RECHNUNG","dokumentNummer":"FALSCH-1","betragBrutto":1.00,"confidence":0.5,
                 "artikelPositionen":[{"bezeichnung":"Flachstahl","menge":1}]}""");

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(dokument);

        assertThat(result).isSameAs(vorhanden);
        assertThat(vorhanden.getDokumentNummer()).isEqualTo("RE-2026-0616");
        assertThat(vorhanden.getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(vorhanden.getDatenquelle()).isEqualTo("ZUGFERD");
        verify(positionService).ersetzePositionen(org.mockito.ArgumentMatchers.same(vorhanden), any(),
                org.mockito.ArgumentMatchers.isNull());
    }

    private static final String SONSTIG_ANTWORT =
            "{\"dokumentTyp\":\"SONSTIG\",\"istGeschaeftsdokument\":false,\"dokumentNummer\":null}";

    private Path musterDatei() {
        return tempUploadRoot.resolve("attachments").resolve(DATEINAME);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Neuer Anhang, KI sagt Sonstiges (Widerrufsbelehrung) -> genau ein Aufruf, keine Pruefung")
    void neuerAnhangSonstigesKostetEinenAufruf() throws Exception {
        when(systemSettingsService.getGeminiApiKey()).thenReturn("dummy-test-key");
        HttpResponse<String> sonstig = antwort(SONSTIG_ANTWORT, "STOP");
        when(httpClientMock.<String>send(any(HttpRequest.class), any())).thenReturn(sonstig);

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analyzeAndReturnData(musterDatei(), DATEINAME);

        verify(httpClientMock, org.mockito.Mockito.times(1)).send(any(HttpRequest.class), any());
        assertThat(result.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.SONSTIG);
        assertThat(result.getManuellePruefungErforderlich()).isFalse();
        assertThat(result.getDatenquelle()).isNull();
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Sonstiges mit Belegnummer -> KI ist unsicher, alter Weg mit Pruefung")
    void sonstigesMitBelegnummerBleibtZurPruefung() throws Exception {
        when(systemSettingsService.getGeminiApiKey()).thenReturn("dummy-test-key");
        HttpResponse<String> unsicher = antwort(
                "{\"dokumentTyp\":\"SONSTIG\",\"dokumentNummer\":\"RE-2026-0701\"}", "STOP");
        when(httpClientMock.<String>send(any(HttpRequest.class), any())).thenReturn(unsicher);

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analyzeAndReturnData(musterDatei(), DATEINAME);

        assertThat(result.getManuellePruefungErforderlich()).isTrue();
        assertThat(result.getDatenquelle()).isEqualTo("AI_PARSE_FAILED");
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Neu analysieren: Rechnung behaelt ihre Daten, wenn die KI Sonstiges sagt")
    void reanalyseEinerRechnungVerliertNichtsDurchSonstiges() throws Exception {
        LieferantDokument dokument = musterDokument(620L);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument vorhanden = vorhandeneDaten(dokument);
        vorhanden.setId(620L);
        vorhanden.setDokumentNummer("RE-2026-0620");
        vorhanden.setManuellePruefungErforderlich(true);
        vorhanden.setAiRawJson("{\"dokumentNummer\":\"RE-2026-0620\",\"kommission\":\"Halle Muster\"}");
        stelleKiAntwortBereit(dokument, SONSTIG_ANTWORT);

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(dokument);

        assertThat(result).isSameAs(vorhanden);
        assertThat(vorhanden.getDokumentNummer()).isEqualTo("RE-2026-0620");
        assertThat(vorhanden.getManuellePruefungErforderlich()).isTrue();
        assertThat(vorhanden.getAiRawJson()).contains("Halle Muster");
        assertThat(vorhanden.getDetectedTyp()).isNotEqualTo(LieferantDokumentTyp.SONSTIG);
        assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Neu analysieren: ein Sonstiges-Dokument verliert die Pruefmarke")
    void reanalyseEinesSonstigenEntferntDiePruefmarke() throws Exception {
        LieferantDokument dokument = musterDokument(621L);
        dokument.setTyp(LieferantDokumentTyp.SONSTIG);
        LieferantGeschaeftsdokument vorhanden = vorhandeneDaten(dokument);
        vorhanden.setId(621L);
        vorhanden.setManuellePruefungErforderlich(true);
        vorhanden.setDatenquelle("AI_PARSE_FAILED");
        stelleKiAntwortBereit(dokument, SONSTIG_ANTWORT);

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(dokument);

        verify(httpClientMock, org.mockito.Mockito.times(1)).send(any(HttpRequest.class), any());
        assertThat(result.getManuellePruefungErforderlich()).isFalse();
        assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.SONSTIG);
    }
}
