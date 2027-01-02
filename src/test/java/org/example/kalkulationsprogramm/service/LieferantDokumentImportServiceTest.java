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
import java.time.LocalDate;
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
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentVorschau;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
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
    DokumentVorschau vorschau;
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
    @Mock
    org.example.kalkulationsprogramm.service.fassung.NummernPruefung nummernPruefung;
    @InjectMocks
    LieferantDokumentImportService service;

    private final MockMultipartFile pdf = new MockMultipartFile("datei", "../Rechnung_Muster.pdf", "application/pdf",
            "%PDF-1.4".getBytes());

    @Test
    void analyseOhneErgebnisLiefertStandardwerteUndRaeumtAuf() throws Exception {
        var tempPfad = ArgumentCaptor.forClass(Path.class);
        when(vorschau.analyzeFileForMultipleInvoices(tempPfad.capture(), eq("Rechnung_Muster.pdf")))
                .thenReturn(new ArrayList<>());

        var ergebnis = service.analysiere(pdf);

        assertThat(ergebnis).singleElement().satisfies(e -> {
            assertThat(e.getPageRange()).isEqualTo("alle");
            assertThat(e.getAnalyzeResponse().getDokumentTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            assertThat(e.getAnalyzeResponse().getAnalyseQuelle()).isEqualTo("KEINE");
            assertThat(e.getAnalyzeResponse().getAiConfidence()).isZero();
            // Nicht Erkanntes bleibt leer, es wird nichts erfunden.
            assertThat(e.getAnalyzeResponse().getDokumentDatum()).isNull();
            assertThat(e.getAnalyzeResponse().getBereitsGezahlt()).isNull();
        });
        assertThat(tempPfad.getValue().getParent()).isEqualTo(Path.of(System.getProperty("java.io.tmpdir")));
        assertThat(Files.exists(tempPfad.getValue())).isFalse();
    }

    /** Der Name vom Gerät kommt nie in den Pfad der Zwischendatei, nur die geprüfte Endung. */
    @ParameterizedTest
    @ValueSource(strings = { "Rechnung..pdf", "../../etc/passwd.pdf", "..\\..\\boese.PDF", "<script>alert(1)</script>.pdf",
            "'; DROP TABLE lieferanten; --.pdf" })
    void nameVomGeraetKommtNieInDenPfad(String name) throws Exception {
        var tempPfad = ArgumentCaptor.forClass(Path.class);
        when(vorschau.analyzeFileForMultipleInvoices(tempPfad.capture(), any())).thenReturn(new ArrayList<>());

        service.analysiere(new MockMultipartFile("datei", name, "application/pdf", "%PDF-1.7".getBytes()));

        assertThat(tempPfad.getValue().getParent()).isEqualTo(Path.of(System.getProperty("java.io.tmpdir")));
        assertThat(tempPfad.getValue().getFileName().toString()).matches("[0-9a-f-]{36}\\.pdf");
    }

    @Test
    void leereOderFremdeDateiWirdNichtGelesen() {
        for (var falsch : List.of(new MockMultipartFile("datei", "a.pdf", "application/pdf", new byte[0]),
                new MockMultipartFile("datei", "a.exe", "application/pdf", "%PDF-1.7".getBytes()))) {
            assertThatThrownBy(() -> service.analysiere(falsch)).isInstanceOf(UngueltigeEingabeException.class);
        }
        verifyNoInteractions(vorschau);
    }

    @Test
    void nichtLesbarerEintragIstNieNull() throws Exception {
        when(vorschau.analyzeFileForMultipleInvoices(any(), any())).thenReturn(new ArrayList<>(List.of(
                LieferantDokumentDto.MultiInvoiceAnalyzeResponse.builder().pageRange("1-2").splitPdfBase64("QQ==").build(),
                LieferantDokumentDto.MultiInvoiceAnalyzeResponse.builder().pageRange("3").analyzeResponse(
                        LieferantDokumentDto.AnalyzeResponse.builder().dokumentNummer("RE-3").analyseQuelle("KI").build())
                        .build())));

        var ergebnis = service.analysiere(pdf);

        assertThat(ergebnis.get(0).getPageRange()).isEqualTo("1-2");
        assertThat(ergebnis.get(0).getSplitPdfBase64()).isEqualTo("QQ==");
        assertThat(ergebnis.get(0).getAnalyzeResponse().getAnalyseQuelle()).isEqualTo("KEINE");
        assertThat(ergebnis.get(0).getAnalyzeResponse().getDokumentTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
        assertThat(ergebnis.get(1).getAnalyzeResponse().getDokumentNummer()).isEqualTo("RE-3");
    }

    /** Was im Fenster geprüft und gespeichert wurde, fasst kein späteres Auslesen mehr an. */
    @Test
    void importGiltAlsVonHandGeprueft() throws Exception {
        assertThat(importierePdf(false).istVonHandGeprueft()).isTrue();
    }

    @ParameterizedTest
    @CsvSource(value = { "null, false", "false, false", "true, true" }, nullValues = "null")
    void bezahltNurMitHaken(Boolean haken, boolean bezahlt) throws Exception {
        var request = new LieferantDokumentDto.ImportRequest();
        request.setBetragBrutto(new BigDecimal("191.00"));
        request.setBereitsGezahlt(haken);

        var daten = importiereMit(request, LieferantDokumentTyp.RECHNUNG).getGeschaeftsdaten();

        assertThat(Boolean.TRUE.equals(daten.getBezahlt())).isEqualTo(bezahlt);
        assertThat(daten.getBezahltAm() != null).isEqualTo(bezahlt);
    }

    /** Auf dem Papier steht eine Gutschrift meist mit Plus; im Programm zählt sie immer als Minderung. */
    @Test
    void gutschriftStehtMitMinus() throws Exception {
        var request = new LieferantDokumentDto.ImportRequest();
        request.setBetragNetto(new BigDecimal("100.00"));
        request.setBetragBrutto(new BigDecimal("119.00"));

        var daten = importiereMit(request, LieferantDokumentTyp.GUTSCHRIFT).getGeschaeftsdaten();

        assertThat(daten.getBetragNetto()).isEqualByComparingTo("-100.00");
        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("-119.00");
    }

    /** Datum, Beträge und Liefertermin der Eingabe entscheiden, ob es eine neue Fassung ist. */
    @Test
    void nummerVergebenPrueftDieGanzeEingabe() {
        var eingabe = new LieferantDokumentDto.ImportRequest();
        eingabe.setDokumentNummer("1184");
        eingabe.setDokumentDatum(LocalDate.of(2026, 10, 1));
        eingabe.setBetragNetto(new BigDecimal("980.00"));
        eingabe.setBetragBrutto(new BigDecimal("1166.20"));
        eingabe.setLiefertermin(LocalDate.of(2026, 10, 22));
        when(nummernPruefung.istVergeben(7L, "1184", new org.example.kalkulationsprogramm.service.fassung.FassungsVergleich.Stand(
                LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, LocalDate.of(2026, 10, 1), new BigDecimal("980.00"),
                new BigDecimal("1166.20"), LocalDate.of(2026, 10, 22), null))).thenReturn(true);

        assertThat(service.nummerVergeben(7L, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, eingabe)).isTrue();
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

        LieferantDokument dokument = service.importiere(lieferant(), LieferantDokumentTyp.RECHNUNG, pdf, request, null);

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
                new LieferantDokumentDto.ImportRequest(), null);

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
                new LieferantDokumentDto.ImportRequest(), null).getGeschaeftsdaten();
    }

    @Test
    void importFehlerWirdZu500() throws Exception {
        when(belegDateien.speichereUpload(7L, pdf)).thenThrow(new java.io.IOException("/geheim/pfad"));

        assertThatThrownBy(() -> service.importiere(lieferant(), LieferantDokumentTyp.RECHNUNG, pdf,
                new LieferantDokumentDto.ImportRequest(), null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(500));
        verify(dokumentRepository, never()).save(any());
    }

    private LieferantDokument importiereMit(BankkontoDto konto) throws Exception {
        var request = new LieferantDokumentDto.ImportRequest();
        request.setBankkonto(konto);
        return importiereMit(request, LieferantDokumentTyp.RECHNUNG);
    }

    private LieferantDokument importiereMit(LieferantDokumentDto.ImportRequest request, LieferantDokumentTyp typ)
            throws Exception {
        when(belegDateien.speichereUpload(7L, pdf)).thenReturn(
                new ERechnungBelegDateien.Upload("Rechnung.pdf", "uuid.pdf", null, false, null, null));
        when(dokumentRepository.save(any())).thenAnswer(a -> a.getArgument(0));
        when(geschaeftsdokumentRepository.saveAndFlush(any())).thenAnswer(a -> a.getArgument(0));
        return service.importiere(lieferant(), typ, pdf, request, null);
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
