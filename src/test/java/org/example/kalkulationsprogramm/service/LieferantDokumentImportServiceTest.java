package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.BankkontoDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class LieferantDokumentImportServiceTest {

    @Mock
    DokumentAnalyseService analyse;
    @Mock
    ERechnungBelegDateien belegDateien;
    @Mock
    LieferantDokumentRepository dokumentRepository;
    @Mock
    LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Mock
    BelegZuordnungService belegZuordnung;
    @Mock
    LieferantStandardKostenstelleAutoAssigner kostenstelle;
    @Mock
    BankverbindungNachBelegSpeichern bankverbindung;
    @Mock
    ZugferdExtractorService zugferd;
    @InjectMocks
    LieferantDokumentImportService service;

    private final MockMultipartFile pdf = new MockMultipartFile("datei", "../Rechnung_Muster.pdf", "application/pdf",
            "%PDF-1.4".getBytes());

    @Test
    void analyseOhneErgebnisLiefertStandardwerteUndRaeumtAuf() throws Exception {
        var tempPfad = ArgumentCaptor.forClass(Path.class);
        when(analyse.analyzeFileForMultipleInvoices(tempPfad.capture(), eq("Rechnung_Muster.pdf")))
                .thenReturn(new ArrayList<>());

        var ergebnis = service.analysiere(pdf);

        assertThat(ergebnis).singleElement().satisfies(e -> {
            assertThat(e.getPageRange()).isEqualTo("alle");
            assertThat(e.getAnalyzeResponse().getDokumentTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            assertThat(e.getAnalyzeResponse().getAnalyseQuelle()).isEqualTo("KEINE");
        });
        assertThat(tempPfad.getValue().getParent()).isEqualTo(Path.of(System.getProperty("java.io.tmpdir")));
        assertThat(Files.exists(tempPfad.getValue())).isFalse();
    }

    @Test
    void analyseMitPunktPunktImNamenWirdAbgelehnt() {
        var datei = new MockMultipartFile("datei", "Rechnung..pdf", "application/pdf", new byte[] { 1 });
        assertThatThrownBy(() -> service.analysiere(datei)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(analyse);
    }

    @Test
    void nummerVergebenNurMitText() {
        when(geschaeftsdokumentRepository.existsByLieferantIdAndDokumentNummer(7L, "RE-1")).thenReturn(true);
        assertThat(service.nummerVergeben(7L, "RE-1", LieferantDokumentTyp.RECHNUNG, null)).isTrue();
        assertThat(service.nummerVergeben(7L, "  ", LieferantDokumentTyp.RECHNUNG, null)).isFalse();
        assertThat(service.nummerVergeben(7L, null, LieferantDokumentTyp.RECHNUNG, null)).isFalse();
    }

    /** Die Auftragsbestätigung „123“ sperrt nicht die Rechnung „123“. */
    @Test
    void nummerIstNurFuerDieselbeArtVergeben() {
        var vorhanden = new LieferantDokument();
        vorhanden.setTyp(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        var daten = new LieferantGeschaeftsdokument();
        daten.setDokument(vorhanden);
        when(geschaeftsdokumentRepository.existsByLieferantIdAndDokumentNummer(7L, "123")).thenReturn(true);
        when(geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(7L, "123")).thenReturn(List.of(daten));

        assertThat(service.nummerVergeben(7L, "123", LieferantDokumentTyp.RECHNUNG, null)).isFalse();
        assertThat(service.nummerVergeben(7L, "123", LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, null)).isTrue();
    }

    @Test
    void ergaenzterBelegSuchtSeineBestellungErneut() {
        // Kommt das PDF zu einer XML-Rechnung später, steht die Auftragsnummer vielleicht nur dort.
        var beleg = new LieferantDokument();
        when(belegDateien.ordneUploadVorhandenemBelegZu(7L, "RE-1", LieferantDokumentTyp.RECHNUNG, pdf))
                .thenReturn(java.util.Optional.of(beleg));

        assertThat(service.ergaenzeVorhandenenBeleg(7L, "RE-1", LieferantDokumentTyp.RECHNUNG, pdf)).contains(beleg);

        verify(belegZuordnung).ordneEin(beleg);
    }

    @Test
    void ergaenzenMitSpeicherfehlerIst500() {
        when(belegDateien.ordneUploadVorhandenemBelegZu(7L, "RE-1", LieferantDokumentTyp.RECHNUNG, pdf))
                .thenThrow(new UncheckedIOException(new java.io.IOException("voll")));
        assertThatThrownBy(() -> service.ergaenzeVorhandenenBeleg(7L, "RE-1", LieferantDokumentTyp.RECHNUNG, pdf))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(500));
    }

    @Test
    void importLegtDokumentMitGeprueftenDatenAn() throws Exception {
        when(belegDateien.speichereUpload(7L, pdf)).thenReturn(
                new ERechnungBelegDateien.Upload("Rechnung.xml", "uuid.pdf", "uuid.xml", true, null, null));
        when(dokumentRepository.save(any())).thenAnswer(a -> a.getArgument(0));
        when(geschaeftsdokumentRepository.saveAndFlush(any())).thenAnswer(a -> a.getArgument(0));
        doThrow(new IllegalStateException("egal")).when(kostenstelle).applyIfApplicable(any());
        var request = new LieferantDokumentDto.ImportRequest();
        request.setDokumentNummer("RE-1");
        request.setBetragBrutto(new BigDecimal("119.00"));
        request.setMwstSatz(new BigDecimal("19"));

        LieferantDokument dokument = service.importiere(lieferant(), LieferantDokumentTyp.RECHNUNG, pdf, request);

        assertThat(dokument.getGespeicherterDateiname()).isEqualTo("uuid.pdf");
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        assertThat(daten.getDokumentNummer()).isEqualTo("RE-1");
        assertThat(daten.getMwstSatz()).isEqualByComparingTo("0.19");
        assertThat(daten.getAiConfidence()).isEqualTo(1.0);
        assertThat(daten.getDatenquelle()).isEqualTo("XML");
        assertThat(daten.getVerifiziert()).isTrue();
        verify(belegZuordnung).ordneEin(dokument);
    }

    @Test
    void importOhneLesefassung() throws Exception {
        when(belegDateien.speichereUpload(7L, pdf)).thenReturn(
                new ERechnungBelegDateien.Upload("Rechnung.pdf", "uuid.pdf", null, false, null, null));
        when(dokumentRepository.save(any())).thenAnswer(a -> a.getArgument(0));
        when(geschaeftsdokumentRepository.saveAndFlush(any())).thenAnswer(a -> a.getArgument(0));

        var dokument = service.importiere(lieferant(), LieferantDokumentTyp.LIEFERSCHEIN, pdf,
                new LieferantDokumentDto.ImportRequest());

        assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.LIEFERSCHEIN);
        assertThat(dokument.getGeschaeftsdaten().getDatenquelle()).isNotEqualTo("XML");
    }

    @Test
    void zugferdPdfWirdServerseitigErkannt() throws Exception {
        assertThat(importierePdf(true).getDatenquelle()).isEqualTo("ZUGFERD");
        assertThat(importierePdf(true).getVerifiziert()).isTrue();
    }

    @Test
    void pdfOhneEingebetteteDatenBleibtOhneDatenquelle() throws Exception {
        assertThat(importierePdf(false).getDatenquelle()).isNull();
    }

    private LieferantGeschaeftsdokument importierePdf(boolean mitDaten) throws Exception {
        Path abgelegt = Path.of("ablage", "uuid.pdf");
        when(belegDateien.speichereUpload(7L, pdf)).thenReturn(
                new ERechnungBelegDateien.Upload("Rechnung.pdf", "uuid.pdf", null, false, abgelegt, "Rechnung.pdf"));
        when(zugferd.enthaeltRechnungsdaten(abgelegt)).thenReturn(mitDaten);
        when(dokumentRepository.save(any())).thenAnswer(a -> a.getArgument(0));
        when(geschaeftsdokumentRepository.saveAndFlush(any())).thenAnswer(a -> a.getArgument(0));
        return service.importiere(lieferant(), LieferantDokumentTyp.RECHNUNG, pdf,
                new LieferantDokumentDto.ImportRequest()).getGeschaeftsdaten();
    }

    @Test
    void importFehlerWirdZu500() throws Exception {
        when(belegDateien.speichereUpload(7L, pdf)).thenThrow(new java.io.IOException("/geheim/pfad"));

        assertThatThrownBy(() -> service.importiere(lieferant(), LieferantDokumentTyp.RECHNUNG, pdf,
                new LieferantDokumentDto.ImportRequest()))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(500));
        verify(dokumentRepository, never()).save(any());
    }

    private LieferantDokument importiereMit(BankkontoDto konto) throws Exception {
        when(belegDateien.speichereUpload(7L, pdf)).thenReturn(
                new ERechnungBelegDateien.Upload("Rechnung.pdf", "uuid.pdf", null, false, null, null));
        when(dokumentRepository.save(any())).thenAnswer(a -> a.getArgument(0));
        when(geschaeftsdokumentRepository.saveAndFlush(any())).thenAnswer(a -> a.getArgument(0));
        var request = new LieferantDokumentDto.ImportRequest();
        request.setBankkonto(konto);
        return service.importiere(lieferant(), LieferantDokumentTyp.RECHNUNG, pdf, request);
    }

    @Test
    void importMeldetBankkontoNachDemSpeichernAn() throws Exception {
        var dokument = importiereMit(new BankkontoDto("DE02120300000000202051", null, "Muster Stahl KG", "ZUGFERD"));

        var reihenfolge = inOrder(geschaeftsdokumentRepository, bankverbindung);
        reihenfolge.verify(geschaeftsdokumentRepository).saveAndFlush(any());
        reihenfolge.verify(bankverbindung).meldeAn(dokument, new GelesenesBankkonto(
                "DE02120300000000202051", null, "Muster Stahl KG", BankverbindungQuelle.ZUGFERD));
    }

    @Test
    void importOhneBankkontoLaeuftNormalWeiter() throws Exception {
        assertThat(importiereMit(null).getGeschaeftsdaten()).isNotNull();
        verify(bankverbindung).meldeAn(any(), isNull());
    }

    private static Lieferanten lieferant() {
        var l = new Lieferanten();
        l.setId(7L);
        return l;
    }
}
