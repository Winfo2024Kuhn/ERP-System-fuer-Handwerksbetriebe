package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.example.kalkulationsprogramm.service.dokumentanalyse.AnalyseKette;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.json.JsonMapper;

/**
 * Erneutes Auslesen eines Belegs mit E-Rechnung: Gelesen wird immer die Original-XML, nie die
 * daraus erzeugte Lesefassung – weder als ZUGFeRD-PDF noch per KI.
 */
@ExtendWith(MockitoExtension.class)
class DokumentAnalyseERechnungTest {

    @Mock private LieferantDokumentRepository dokumentRepository;
    @Mock private ZugferdExtractorService zugferdExtractorService;
    @Mock private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Mock private KiDienst kiDienst;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private LieferantDokumentVerknuepfungSperreRepository sperreRepository;
    @Mock private LieferantDokumentPositionService positionService;
    @Mock private BankverbindungAbgleich bankverbindungAbgleich;

    @TempDir
    Path ablage;

    private AnalyseKette kette;
    private Path lieferantenOrdner;

    @BeforeEach
    void setUp() throws Exception {
        JsonMapper mapper = JsonMapper.builderWithJackson2Defaults().build();
        kette = AnalyseKette.baue(mapper, dokumentRepository,
                zugferdExtractorService, geschaeftsdokumentRepository, kiDienst, eventPublisher,
                new LieferantDokumentAbgleich(mapper,
                        mock(GespeichertePositionen.class)), sperreRepository, positionService,
                new LieferantDokumentPositionLeser(mapper),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                new LieferantDokumentDateiService(ablage.toString(), ablage.toString(),
                        ablage.resolve("attachments").toString(),
                        ablage.resolve("attachments").resolve("lieferanten").toString(),
                        mock(EmailAttachmentRepository.class)),
                bankverbindungAbgleich);
        lieferantenOrdner = Files.createDirectories(ablage.resolve("lieferanten").resolve("7"));
        lenient().when(geschaeftsdokumentRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
        lenient().when(geschaeftsdokumentRepository.saveAndFlush(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
        lenient().when(dokumentRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    }

    private LieferantDokument belegMitLesefassung() throws Exception {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(7L);
        lieferant.setLieferantenname("Musterlieferant GmbH");
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(1L);
        dokument.setLieferant(lieferant);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setOriginalDateiname("e-rechnung.pdf");
        dokument.setGespeicherterDateiname("0b6f-uuid_e-rechnung.pdf");
        dokument.setOriginalXmlDateiname("0b6f-uuid_e-rechnung.xml");
        dokument.setLesefassung(true);
        Files.writeString(lieferantenOrdner.resolve("0b6f-uuid_e-rechnung.pdf"), "%PDF-1.7 Lesefassung");
        when(dokumentRepository.findById(1L)).thenReturn(Optional.of(dokument));
        return dokument;
    }

    @Test
    @DisplayName("Liest die Original-XML – die Lesefassung geht weder an ZUGFeRD noch an die KI")
    void liestDieOriginalXml() throws Exception {
        LieferantDokument dokument = belegMitLesefassung();
        Files.copy(Path.of("src/test/resources/erechnung/xrechnung-cii.xml"),
                lieferantenOrdner.resolve("0b6f-uuid_e-rechnung.xml"));

        LieferantGeschaeftsdokument daten = kette.service().analysiereDokument(dokument);

        assertThat(daten).isNotNull();
        assertThat(daten.getDatenquelle()).isEqualTo("XML");
        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("357.00");
        // CII: die Rechnungsnummer steht in ExchangedDocument/ID – nicht die Profil-Kennung davor.
        assertThat(daten.getDokumentNummer()).isEqualTo("RE-2026-0814");
        assertThat(daten.getBetragNetto()).isEqualByComparingTo("300.00");
        // Nie als ZUGFeRD-PDF gelesen, nie an die KI gegeben.
        verify(zugferdExtractorService, never()).extract(any(), any());
        verifyNoInteractions(kiDienst);
    }

    @Test
    @DisplayName("Die IBAN der XRechnung geht an den Bankverbindungs-Abgleich")
    void ibanGehtAnDenAbgleich() throws Exception {
        LieferantDokument dokument = belegMitLesefassung();
        Files.copy(Path.of("src/test/resources/erechnung/xrechnung-cii.xml"),
                lieferantenOrdner.resolve("0b6f-uuid_e-rechnung.xml"));

        LieferantGeschaeftsdokument daten = kette.service().analysiereDokument(dokument);

        verify(bankverbindungAbgleich).gleicheAb(eq(daten), any(LieferantDokument.class),
                eq(new GelesenesBankkonto("DE02120300000000202051", null, "Musterlieferant GmbH",
                        BankverbindungQuelle.XRECHNUNG)));
    }

    @Test
    @DisplayName("UBL: Nummer, Beträge und Datum kommen aus der XML")
    void liestUblXml() throws Exception {
        LieferantDokument dokument = belegMitLesefassung();
        Files.copy(Path.of("src/test/resources/erechnung/xrechnung-ubl.xml"),
                lieferantenOrdner.resolve("0b6f-uuid_e-rechnung.xml"));

        LieferantGeschaeftsdokument daten = kette.service().analysiereDokument(dokument);

        assertThat(daten).isNotNull();
        assertThat(daten.getDokumentNummer()).isEqualTo("RE-2026-0915");
        assertThat(daten.getBetragNetto()).isEqualByComparingTo("300.00");
        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("357.00");
        verify(positionService, never()).meldeAuslesenGescheitert(any());
    }

    @Test
    @DisplayName("Fehlt die XML, wird die Lesefassung nicht ersatzweise ausgelesen")
    void ohneXmlKeineAnalyseDerLesefassung() throws Exception {
        LieferantDokument dokument = belegMitLesefassung();

        assertThat(kette.service().analysiereDokument(dokument)).isNull();

        verifyNoInteractions(zugferdExtractorService, kiDienst, geschaeftsdokumentRepository);
        verify(positionService).meldeAuslesenGescheitert(dokument.getId());
    }

    private LieferantGeschaeftsdokument liesMitXml(String xml) throws Exception {
        LieferantDokument dokument = belegMitLesefassung();
        Files.writeString(lieferantenOrdner.resolve("0b6f-uuid_e-rechnung.xml"), xml);
        return kette.service().analysiereDokument(dokument);
    }

    private static String muster(String datei) throws Exception {
        return Files.readString(Path.of("src/test/resources/erechnung", datei));
    }

    @Test
    @DisplayName("Skonto aus der XML (UBL, #SKONTO#-Zeile): 2 % bei 7 Tagen landen in den Geschäftsdaten")
    void skontoAusUbl() throws Exception {
        LieferantGeschaeftsdokument daten = liesMitXml(muster("xrechnung-ubl-werkstatt.xml"));

        assertThat(daten.getSkontoTage()).isEqualTo(7);
        assertThat(daten.getSkontoProzent()).isEqualByComparingTo("2");
        assertThat(daten.getZahlungsziel()).isEqualTo(java.time.LocalDate.of(2026, 12, 16));
    }

    @Test
    @DisplayName("Skonto 0 % / 0 Tage ist kein Skonto: die Felder bleiben leer")
    void leeresSkontoBleibtLeer() throws Exception {
        LieferantGeschaeftsdokument daten = liesMitXml(muster("xrechnung-ubl-werkstatt.xml")
                .replace("#SKONTO#TAGE=7#PROZENT=2.00#", "#SKONTO#TAGE=0#PROZENT=0.00#"));

        assertThat(daten.getDokumentNummer()).isEqualTo("WS-2026-0042");
        assertThat(daten.getSkontoTage()).isNull();
        assertThat(daten.getSkontoProzent()).isNull();
    }

    @Test
    @DisplayName("Skonto aus CII: #SKONTO#-Zeile in der Beschreibung; mehrere Stufen → die mit der kürzesten Frist")
    void skontoAusCiiBeschreibung() throws Exception {
        LieferantGeschaeftsdokument daten = liesMitXml(muster("xrechnung-cii.xml").replace(
                "<ram:Description>Zahlbar innerhalb von 14 Tagen ohne Abzug.</ram:Description>",
                "<ram:Description>#SKONTO#TAGE=14#PROZENT=2.00#\n#SKONTO#TAGE=7#PROZENT=3.00#\nSonst 30 Tage netto.</ram:Description>"));

        assertThat(daten.getSkontoTage()).isEqualTo(7);
        assertThat(daten.getSkontoProzent()).isEqualByComparingTo("3");
    }

    @Test
    @DisplayName("Skonto aus CII: strukturierte Angabe (ApplicableTradePaymentDiscountTerms)")
    void skontoAusCiiStrukturiert() throws Exception {
        LieferantGeschaeftsdokument daten = liesMitXml(muster("xrechnung-cii.xml").replace(
                "<ram:Description>Zahlbar innerhalb von 14 Tagen ohne Abzug.</ram:Description>",
                "<ram:Description>Zahlbar innerhalb von 14 Tagen ohne Abzug.</ram:Description>"
                        + "<ram:ApplicableTradePaymentDiscountTerms>"
                        + "<ram:BasisPeriodMeasure unitCode=\"DAY\">10</ram:BasisPeriodMeasure>"
                        + "<ram:CalculationPercent>2.50</ram:CalculationPercent>"
                        + "</ram:ApplicableTradePaymentDiscountTerms>"));

        assertThat(daten.getSkontoTage()).isEqualTo(10);
        assertThat(daten.getSkontoProzent()).isEqualByComparingTo("2.5");
    }

    @Test
    @DisplayName("Ohne Skonto-Angabe bleiben die Felder leer")
    void ohneSkonto() throws Exception {
        LieferantGeschaeftsdokument daten = liesMitXml(muster("xrechnung-ubl.xml"));

        assertThat(daten.getSkontoTage()).isNull();
        assertThat(daten.getSkontoProzent()).isNull();
    }

    @Test
    @DisplayName("Import-Vorschau (CII): Rechnungsnummer statt Profilkennung, Skonto aus der XML")
    void vorschauLiestNummerUndSkonto() throws Exception {
        Path xml = lieferantenOrdner.resolve("vorschau.xml");
        Files.writeString(xml, muster("xrechnung-cii.xml").replace(
                "<ram:Description>Zahlbar innerhalb von 14 Tagen ohne Abzug.</ram:Description>",
                "<ram:Description>#SKONTO#TAGE=7#PROZENT=2.00#</ram:Description>"));

        var vorschau = kette.vorschau().analyzeFile(xml, "vorschau.xml");

        assertThat(vorschau.getAnalyseQuelle()).isEqualTo("XML");
        assertThat(vorschau.getDokumentNummer()).isEqualTo("RE-2026-0814");
        assertThat(vorschau.getSkontoTage()).isEqualTo(7);
        assertThat(vorschau.getSkontoProzent()).isEqualByComparingTo("2");
        verifyNoInteractions(kiDienst);
    }

    @Test
    @DisplayName("CII: Rechnungsdatum und Zahlungsziel aus den verschachtelten DateTimeStrings, Netto-Tage aus dem Text")
    void ciiDatumUndZahlungsziel() throws Exception {
        LieferantGeschaeftsdokument daten = liesMitXml(muster("xrechnung-cii.xml"));

        assertThat(daten.getDokumentDatum()).isEqualTo(java.time.LocalDate.of(2026, 12, 1));
        assertThat(daten.getZahlungsziel()).isEqualTo(java.time.LocalDate.of(2026, 12, 15));
        assertThat(daten.getNettoTage()).isEqualTo(14);
    }

    @Test
    @DisplayName("CII: Fälligkeit = Rechnungsdatum bei „30 Tage netto“ → Rechnungsdatum + 30, Freitext-Skonto")
    void ciiUnplausibleFaelligkeit() throws Exception {
        LieferantGeschaeftsdokument daten = liesMitXml(muster("xrechnung-cii.xml")
                .replace("Zahlbar innerhalb von 14 Tagen ohne Abzug.", "  8 Tage/  2% Skonto/ 30 Tage netto")
                .replace("20261215", "20261201"));

        assertThat(daten.getZahlungsziel()).isEqualTo(java.time.LocalDate.of(2026, 12, 31));
        assertThat(daten.getNettoTage()).isEqualTo(30);
        assertThat(daten.getSkontoTage()).isEqualTo(8);
        assertThat(daten.getSkontoProzent()).isEqualByComparingTo("2");
    }

    @Test
    @DisplayName("Import-Vorschau (CII): Rechnungsdatum, Zahlungsziel und Netto-Tage aus der XML")
    void vorschauLiestZahlungsbedingungen() throws Exception {
        Path xml = lieferantenOrdner.resolve("vorschau.xml");
        Files.writeString(xml, muster("xrechnung-cii.xml"));

        var vorschau = kette.vorschau().analyzeFile(xml, "vorschau.xml");

        assertThat(vorschau.getDokumentDatum()).isEqualTo(java.time.LocalDate.of(2026, 12, 1));
        assertThat(vorschau.getZahlungsziel()).isEqualTo(java.time.LocalDate.of(2026, 12, 15));
        assertThat(vorschau.getNettoTage()).isEqualTo(14);
    }
}
