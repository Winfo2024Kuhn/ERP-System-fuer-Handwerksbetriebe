package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungNachlauf;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * E-Rechnung im Mail-Eingang: XML und PDF einer Mail werden EIN Beleg, eine XML allein bekommt
 * eine Lesefassung, und ein später eintreffendes PDF ersetzt die Lesefassung.
 */
@ExtendWith(MockitoExtension.class)
class EmailAttachmentERechnungTest {

    private static final Long LIEFERANT_ID = 10L;
    private static final String NUMMER = "RE-2026-0814";
    private static final byte[] LESEFASSUNG_PDF = "%PDF-1.7 Lesefassung".getBytes();

    @Mock private EmailRepository emailRepository;
    @Mock private EmailAttachmentRepository emailAttachmentRepository;
    @Mock private LieferantDokumentRepository lieferantDokumentRepository;
    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Mock private DokumentAnalyseService dokumentAnalyseService;
    @Mock private LieferantStandardKostenstelleAutoAssigner standardKostenstelleAutoAssigner;
    @Mock private LieferantVorauskasseAutoAssigner vorauskasseAutoAssigner;
    @Mock private BelegZuordnungService belegZuordnungService;
    @Mock private LieferantDokumentPositionService positionService;
    @Mock private ERechnungLesefassung lesefassung;
    @Mock private ERechnungNachlauf nachlauf;

    @TempDir
    Path tempDir;

    private EmailAttachmentProcessingService service;
    private Email email;
    private long naechsteAnhangId = 1;

    @BeforeEach
    void setUp() {
        var belegDateien = new ERechnungBelegDateien(lesefassung, new LieferantDateiablage(tempDir.resolve("uploads").toString()),
                        geschaeftsdokumentRepository, lieferantDokumentRepository,
                        org.mockito.Mockito.mock(LieferantDokumentDateiService.class));
        service = new EmailAttachmentProcessingService(emailRepository, emailAttachmentRepository,
                lieferantDokumentRepository, lieferantenRepository, EmailTestBausteine.doppel(geschaeftsdokumentRepository, belegDateien, lieferantDokumentRepository, belegZuordnungService),
                dokumentAnalyseService, standardKostenstelleAutoAssigner, vorauskasseAutoAssigner,
                belegZuordnungService, positionService,
                belegDateien,
                nachlauf, org.mockito.Mockito.mock(
                        org.example.kalkulationsprogramm.service.preisuebernahme.PreisUebernahmeNachBelegSpeichern.class),
                org.mockito.Mockito.mock(org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern.class));
        ReflectionTestUtils.setField(service, "attachmentDir", tempDir.toString());

        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(LIEFERANT_ID);
        lieferant.setLieferantenname("Musterlieferant GmbH");
        email = new Email();
        email.setId(1L);
        email.setFromAddress("rechnung@musterlieferant.example");
        email.setDirection(EmailDirection.IN);
        email.assignToLieferant(lieferant);
        email.setAttachments(new ArrayList<>());
        lenient().when(emailRepository.findById(1L)).thenReturn(Optional.of(email));
        lenient().when(lieferantenRepository.findById(LIEFERANT_ID)).thenReturn(Optional.of(lieferant));
        lenient().when(lieferantDokumentRepository.saveAndFlush(any(LieferantDokument.class)))
                .thenAnswer(aufruf -> aufruf.getArgument(0));
        lenient().when(lieferantDokumentRepository.save(any(LieferantDokument.class)))
                .thenAnswer(aufruf -> aufruf.getArgument(0));
    }

    private EmailAttachment anhang(String dateiname) {
        EmailAttachment anhang = new EmailAttachment();
        anhang.setId(naechsteAnhangId++);
        anhang.setOriginalFilename(dateiname);
        anhang.setStoredFilename("uuid" + anhang.getId() + "_" + dateiname);
        anhang.setInlineAttachment(false);
        anhang.setAiProcessed(false);
        anhang.setEmail(email);
        email.getAttachments().add(anhang);
        return anhang;
    }

    private EmailAttachment xmlAnhang(String dateiname) throws IOException {
        EmailAttachment anhang = anhang(dateiname);
        Files.copy(Path.of("src/test/resources/erechnung/xrechnung-cii.xml"),
                tempDir.resolve(anhang.getStoredFilename()));
        return anhang;
    }

    private EmailAttachment pdfAnhang(String dateiname, String text) throws IOException {
        EmailAttachment anhang = anhang(dateiname);
        try (PDDocument pdf = new PDDocument()) {
            PDPage seite = new PDPage();
            pdf.addPage(seite);
            try (PDPageContentStream inhalt = new PDPageContentStream(pdf, seite)) {
                inhalt.beginText();
                inhalt.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                inhalt.newLineAtOffset(60, 700);
                inhalt.showText(text);
                inhalt.endText();
            }
            pdf.save(tempDir.resolve(anhang.getStoredFilename()).toFile());
        }
        return anhang;
    }

    private static LieferantGeschaeftsdokument daten(String nummer, String quelle) {
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokumentNummer(nummer);
        daten.setDetectedTyp(LieferantDokumentTyp.RECHNUNG);
        daten.setDatenquelle(quelle);
        return daten;
    }

    private List<LieferantDokument> gespeicherteDokumente() {
        ArgumentCaptor<LieferantDokument> dokumente = ArgumentCaptor.forClass(LieferantDokument.class);
        verify(lieferantDokumentRepository, atLeastOnce()).saveAndFlush(dokumente.capture());
        return dokumente.getAllValues();
    }

    @Test
    @DisplayName("2 PDFs + 1 XML, Nummer nur im PDF-Text: die XML wird EIN Beleg mit ihrem PDF – nichts wird als Duplikat verworfen")
    void zweiPdfsEineXmlNummerNurImText() throws Exception {
        EmailAttachment agb = pdfAnhang("Anlage.pdf", "Allgemeine Lieferbedingungen");
        EmailAttachment rechnungPdf = pdfAnhang("Dokument.pdf", "Rechnung Nr. " + NUMMER + " vom 14.08.2026");
        EmailAttachment xml = xmlAnhang("xrechnung.xml");
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("xrechnung.xml")))
                .thenReturn(daten(NUMMER, "XML"));

        service.processLieferantAttachments(email);

        // Zwei Belege: die E-Rechnung (XML + ihr PDF) und die Anlage – kein dritter, kein Duplikat.
        List<LieferantDokument> belege = gespeicherteDokumente();
        assertThat(belege).hasSize(2);
        LieferantDokument beleg = belege.stream().filter(d -> d.getOriginalXmlDateiname() != null).findFirst()
                .orElseThrow();
        assertThat(beleg.getGespeicherterDateiname()).isEqualTo(rechnungPdf.getStoredFilename());
        assertThat(beleg.getOriginalXmlDateiname()).isEqualTo(xml.getStoredFilename());
        assertThat(beleg.isLesefassung()).isFalse();
        assertThat(rechnungPdf.getLieferantDokument()).isSameAs(beleg);
        assertThat(xml.getLieferantDokument()).isSameAs(beleg);
        // Das PDF der Rechnung geht nie in die Auswertung: sonst entstünde ein zweiter Beleg oder ein „Duplikat“.
        verify(dokumentAnalyseService, never()).analyzeAndReturnData(any(Path.class), eq("Dokument.pdf"));
        verify(lesefassung, never()).erzeuge(any(Path.class));
        // Die Anlage bleibt ein eigener Anhang und wird normal ausgewertet.
        verify(dokumentAnalyseService).analyzeAndReturnData(any(Path.class), eq("Anlage.pdf"));
        assertThat(agb.getLieferantDokument()).isNotSameAs(beleg);
        assertThat(agb.getLieferantDokument().getOriginalXmlDateiname()).isNull();
    }

    @Test
    @DisplayName("XML ohne PDF: der Beleg zeigt die Lesefassung, die XML bleibt als Original vermerkt")
    void xmlAlleinBekommtLesefassung() throws Exception {
        EmailAttachment xml = xmlAnhang("xrechnung.xml");
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("xrechnung.xml")))
                .thenReturn(daten(NUMMER, "XML"));
        when(lesefassung.erzeuge(any(Path.class))).thenReturn(LESEFASSUNG_PDF);

        service.processLieferantAttachments(email);

        LieferantDokument beleg = gespeicherteDokumente().getFirst();
        assertThat(beleg.isLesefassung()).isTrue();
        assertThat(beleg.getOriginalXmlDateiname()).isEqualTo(xml.getStoredFilename());
        assertThat(beleg.getOriginalDateiname()).isEqualTo("xrechnung.pdf");
        Path lesefassungDatei = tempDir.resolve("uploads").resolve("lieferanten").resolve("10")
                .resolve(beleg.getGespeicherterDateiname());
        assertThat(lesefassungDatei).hasBinaryContent(LESEFASSUNG_PDF);
        // Die XML liegt unverändert da; ausgewertet wurde genau einmal – und zwar sie.
        assertThat(tempDir.resolve(xml.getStoredFilename())).exists();
        verify(dokumentAnalyseService).analyzeAndReturnData(any(Path.class), eq("xrechnung.xml"));
    }

    @Test
    @DisplayName("Umwandlung scheitert: der Beleg entsteht trotzdem, mit der XML als Datei")
    void belegEntstehtAuchOhneLesefassung() throws Exception {
        EmailAttachment xml = xmlAnhang("xrechnung.xml");
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("xrechnung.xml")))
                .thenReturn(daten(NUMMER, "XML"));
        when(lesefassung.erzeuge(any(Path.class))).thenThrow(new IllegalStateException("FOP"));

        service.processLieferantAttachments(email);

        LieferantDokument beleg = gespeicherteDokumente().getFirst();
        assertThat(beleg.isLesefassung()).isFalse();
        assertThat(beleg.getGespeicherterDateiname()).isEqualTo(xml.getStoredFilename());
        assertThat(beleg.getOriginalXmlDateiname()).isEqualTo(xml.getStoredFilename());
    }

    @Test
    @DisplayName("PDF kommt später per Mail: es ersetzt die Lesefassung, statt als Duplikat verworfen zu werden")
    void spaeteresPdfErsetztLesefassung() throws IOException {
        Lieferanten lieferant = email.getLieferant();
        LieferantDokument beleg = new LieferantDokument();
        beleg.setId(77L);
        beleg.setLieferant(lieferant);
        beleg.setTyp(LieferantDokumentTyp.RECHNUNG);
        beleg.setOriginalDateiname("xrechnung.pdf");
        beleg.setGespeicherterDateiname("uuid_xrechnung.pdf");
        beleg.setOriginalXmlDateiname("uuid_xrechnung.xml");
        beleg.setLesefassung(true);
        LieferantGeschaeftsdokument vorhandeneDaten = daten(NUMMER, "XML");
        vorhandeneDaten.setDokument(beleg);
        beleg.setGeschaeftsdaten(vorhandeneDaten);
        Path alteLesefassung = Files.createDirectories(tempDir.resolve("uploads").resolve("lieferanten").resolve("10"))
                .resolve("uuid_xrechnung.pdf");
        Files.write(alteLesefassung, LESEFASSUNG_PDF);

        EmailAttachment pdf = pdfAnhang("Rechnung.pdf", "Rechnung Nr. " + NUMMER);
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("Rechnung.pdf")))
                .thenReturn(daten(NUMMER, "AI"));
        when(geschaeftsdokumentRepository.existsByLieferantIdAndDokumentNummer(LIEFERANT_ID, NUMMER)).thenReturn(true);
        when(geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(LIEFERANT_ID, NUMMER))
                .thenReturn(List.of(vorhandeneDaten));

        service.processLieferantAttachments(email);

        assertThat(beleg.isLesefassung()).isFalse();
        assertThat(beleg.getGespeicherterDateiname()).isEqualTo(pdf.getStoredFilename());
        assertThat(beleg.getOriginalDateiname()).isEqualTo("Rechnung.pdf");
        // XML und Geschäftsdaten bleiben, wie sie sind.
        assertThat(beleg.getOriginalXmlDateiname()).isEqualTo("uuid_xrechnung.xml");
        assertThat(beleg.getGeschaeftsdaten().getDatenquelle()).isEqualTo("XML");
        assertThat(pdf.getLieferantDokument()).isSameAs(beleg);
        verify(lieferantDokumentRepository).save(beleg);
        verify(lieferantDokumentRepository, never()).saveAndFlush(any(LieferantDokument.class));
        // Die Auftragsnummer steht vielleicht nur im PDF – die Bestellung wird noch einmal gesucht.
        verify(belegZuordnungService).ordneEin(beleg);
        // Ohne laufende Transaktion (wie hier) wird die erzeugte Lesefassung sofort gelöscht.
        assertThat(alteLesefassung).doesNotExist();
    }

    @Test
    @DisplayName("Gleiche Nummer, aber der Beleg hat schon ein echtes PDF: weiterhin Duplikat, nichts wird ersetzt")
    void echtesPdfWirdNichtErsetzt() throws IOException {
        LieferantDokument beleg = new LieferantDokument();
        beleg.setId(77L);
        beleg.setTyp(LieferantDokumentTyp.RECHNUNG);
        beleg.setGespeicherterDateiname("uuid_original.pdf");
        LieferantGeschaeftsdokument vorhandeneDaten = daten(NUMMER, "XML");
        vorhandeneDaten.setDokument(beleg);

        EmailAttachment pdf = pdfAnhang("Rechnung.pdf", "Rechnung Nr. " + NUMMER);
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("Rechnung.pdf")))
                .thenReturn(daten(NUMMER, "AI"));
        when(geschaeftsdokumentRepository.existsByLieferantIdAndDokumentNummer(LIEFERANT_ID, NUMMER)).thenReturn(true);
        when(geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(LIEFERANT_ID, NUMMER))
                .thenReturn(List.of(vorhandeneDaten));

        service.processLieferantAttachments(email);

        assertThat(beleg.getGespeicherterDateiname()).isEqualTo("uuid_original.pdf");
        assertThat(pdf.getAiProcessed()).isTrue();
        verify(lieferantDokumentRepository, never()).save(any(LieferantDokument.class));
        verify(lieferantDokumentRepository, never()).saveAndFlush(any(LieferantDokument.class));
    }

    /**
     * Beim Lieferanten steht dieselbe Nummer schon aus einem Scan. Nur dasselbe Papier ist ein Duplikat, sonst ginge
     * z. B. die Rechnung verloren, weil die Auftragsbestätigung dieselbe Nummer trägt.
     */
    @ParameterizedTest(name = "Scan {0} {1} (voll {2}), Mail {3} {4} -> neues Dokument {5}")
    @CsvSource({
            "AUFTRAGSBESTAETIGUNG,119.00,119.00, RECHNUNG,119.00,    true",
            "LIEFERSCHEIN,,,                     RECHNUNG,119.00,    true",
            "RECHNUNG,119.00,119.00,             GUTSCHRIFT,-119.00, true",
            "RECHNUNG,50.00,50.00,               RECHNUNG,100.00,    true",
            "RECHNUNG,119.00,119.00,             RECHNUNG,119.00,    false",
            "RECHNUNG,59.50,119.00,              RECHNUNG,119.00,    false",
            "GUTSCHRIFT,-119.00,119.00,          GUTSCHRIFT,119.00,  false",
            "RECHNUNG,119.00,119.00,             RECHNUNG,,          false",
            "RECHNUNG,119.00,119.00,             SONSTIG,119.00,     false",
            "RECHNUNG,119.00,119.00,             ,119.00,            false",
            "AUFTRAGSBESTAETIGUNG,119.00,119.00, AUFTRAGSBESTAETIGUNG,119.00, false",
    })
    void nummerGibtEsSchonAusEinemScan(LieferantDokumentTyp scanArt, String amDokument, String aufDemPapier,
            LieferantDokumentTyp mailArt, String mailBrutto, boolean neu) throws Exception {
        LieferantDokument scan = new LieferantDokument();
        scan.setId(77L);
        scan.setTyp(scanArt);
        scan.setGespeicherterDateiname("uuid_scan.pdf");
        Beleg beleg = new Beleg();
        beleg.setBetragBrutto(betrag(aufDemPapier));
        scan.setBeleg(beleg);
        LieferantGeschaeftsdokument scanDaten = daten("123", "AI");
        scanDaten.setBetragBrutto(betrag(amDokument));
        scanDaten.setDokument(scan);
        scan.setGeschaeftsdaten(scanDaten);
        EmailAttachment pdf = pdfAnhang("Dokument.pdf", "Nr. 123");
        LieferantGeschaeftsdokument ausDerMail = daten("123", "AI");
        ausDerMail.setDetectedTyp(mailArt);
        ausDerMail.setBetragBrutto(betrag(mailBrutto));
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("Dokument.pdf"))).thenReturn(ausDerMail);
        when(geschaeftsdokumentRepository.existsByLieferantIdAndDokumentNummer(LIEFERANT_ID, "123")).thenReturn(true);
        lenient().when(geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(LIEFERANT_ID, "123"))
                .thenReturn(List.of(scanDaten));

        assertThat(service.processLieferantAttachments(email)).isEqualTo(neu ? 1 : 0);

        assertThat(pdf.getAiProcessed()).isTrue();
        if (neu) {
            assertThat(gespeicherteDokumente()).singleElement().satisfies(d -> {
                assertThat(d.getTyp()).isEqualTo(mailArt);
                assertThat(pdf.getLieferantDokument()).isSameAs(d);
            });
        } else {
            verify(lieferantDokumentRepository, never()).saveAndFlush(any(LieferantDokument.class));
        }
    }

    @Test
    void geaenderteAbMitGleicherNummerWirdNeuesDokument() throws Exception {
        LieferantDokument alt = new LieferantDokument();
        alt.setId(70L);
        alt.setTyp(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        LieferantGeschaeftsdokument alteDaten = daten("AB-1184", "AI");
        alteDaten.setId(70L);
        alteDaten.setBetragBrutto(betrag("1190.00"));
        alteDaten.setDokument(alt);
        EmailAttachment pdf = pdfAnhang("AB.pdf", "AB-1184");
        LieferantGeschaeftsdokument neueDaten = daten("AB-1184", "AI");
        neueDaten.setDetectedTyp(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        neueDaten.setBetragBrutto(betrag("1166.20"));
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("AB.pdf"))).thenReturn(neueDaten);
        when(geschaeftsdokumentRepository.existsByLieferantIdAndDokumentNummer(LIEFERANT_ID, "AB-1184")).thenReturn(true);
        when(geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(LIEFERANT_ID, "AB-1184"))
                .thenReturn(List.of(alteDaten));

        assertThat(service.processLieferantAttachments(email)).isEqualTo(1);

        assertThat(gespeicherteDokumente()).singleElement().satisfies(d -> {
            assertThat(d.getTyp()).isEqualTo(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
            assertThat(pdf.getLieferantDokument()).isSameAs(d);
            verify(belegZuordnungService).ordneEin(d);
        });
    }

    private static BigDecimal betrag(String wert) {
        return wert == null ? null : new BigDecimal(wert);
    }

    private LieferantGeschaeftsdokument vorhandenerPdfBeleg(String originalXml) {
        LieferantDokument beleg = new LieferantDokument();
        beleg.setId(77L);
        beleg.setLieferant(email.getLieferant());
        beleg.setTyp(LieferantDokumentTyp.RECHNUNG);
        beleg.setOriginalDateiname("Rechnung.pdf");
        beleg.setGespeicherterDateiname("uuid_Rechnung.pdf");
        beleg.setOriginalXmlDateiname(originalXml);
        LieferantGeschaeftsdokument vorhandeneDaten = daten(NUMMER, "AI");
        vorhandeneDaten.setBetragBrutto(new java.math.BigDecimal("111.11"));
        vorhandeneDaten.setDokument(beleg);
        beleg.setGeschaeftsdaten(vorhandeneDaten);
        when(geschaeftsdokumentRepository.existsByLieferantIdAndDokumentNummer(LIEFERANT_ID, NUMMER)).thenReturn(true);
        lenient().when(geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(LIEFERANT_ID, NUMMER))
                .thenReturn(List.of(vorhandeneDaten));
        return vorhandeneDaten;
    }

    @Test
    @DisplayName("Erst PDF, später XML: die XML wird am vorhandenen Beleg als Original vermerkt – kein zweiter Beleg, Daten bleiben")
    void spaetereXmlWirdAmBelegVermerkt() throws Exception {
        LieferantGeschaeftsdokument vorhandeneDaten = vorhandenerPdfBeleg(null);
        LieferantDokument beleg = vorhandeneDaten.getDokument();
        EmailAttachment xml = xmlAnhang("xrechnung.xml");
        LieferantGeschaeftsdokument ausXml = daten(NUMMER, "XML");
        ausXml.setBetragBrutto(new java.math.BigDecimal("357.00"));
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("xrechnung.xml"))).thenReturn(ausXml);

        service.processLieferantAttachments(email);

        assertThat(beleg.getOriginalXmlDateiname()).isEqualTo(xml.getStoredFilename());
        assertThat(beleg.getGespeicherterDateiname()).isEqualTo("uuid_Rechnung.pdf");
        assertThat(beleg.isLesefassung()).isFalse();
        // Die Geschäftsdaten kann der Nutzer schon bearbeitet haben – sie bleiben unangetastet.
        assertThat(beleg.getGeschaeftsdaten()).isSameAs(vorhandeneDaten);
        assertThat(vorhandeneDaten.getBetragBrutto()).isEqualByComparingTo("111.11");
        assertThat(vorhandeneDaten.getDatenquelle()).isEqualTo("AI");
        assertThat(xml.getLieferantDokument()).isSameAs(beleg);
        assertThat(tempDir.resolve(xml.getStoredFilename())).exists();
        verify(lieferantDokumentRepository).save(beleg);
        verify(lieferantDokumentRepository, never()).saveAndFlush(any(LieferantDokument.class));
        verify(lesefassung, never()).erzeuge(any(Path.class));
    }

    @Test
    @DisplayName("XML zu einem Beleg, der schon eine XML hat: weiterhin Duplikat, nichts wird geändert")
    void zweiteXmlBleibtDuplikat() throws Exception {
        LieferantDokument beleg = vorhandenerPdfBeleg("uuid_erste.xml").getDokument();
        EmailAttachment xml = xmlAnhang("xrechnung.xml");
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("xrechnung.xml")))
                .thenReturn(daten(NUMMER, "XML"));

        service.processLieferantAttachments(email);

        assertThat(beleg.getOriginalXmlDateiname()).isEqualTo("uuid_erste.xml");
        assertThat(xml.getAiProcessed()).isTrue();
        assertThat(xml.getLieferantDokument()).isNull();
        verify(lieferantDokumentRepository, never()).save(any(LieferantDokument.class));
        verify(lieferantDokumentRepository, never()).saveAndFlush(any(LieferantDokument.class));
    }

    @Test
    @DisplayName("Speichern des Belegs scheitert, die Transaktion wird trotzdem festgeschrieben: keine verwaiste Lesefassung")
    void keineVerwaisteLesefassung() throws Exception {
        xmlAnhang("xrechnung.xml");
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("xrechnung.xml")))
                .thenReturn(daten(NUMMER, "XML"));
        when(lesefassung.erzeuge(any(Path.class))).thenReturn(LESEFASSUNG_PDF);
        when(lieferantDokumentRepository.saveAndFlush(any(LieferantDokument.class)))
                .thenThrow(new IllegalStateException("Speichern scheitert"));
        Path ordner = tempDir.resolve("uploads").resolve("lieferanten").resolve("10");

        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.processLieferantAttachments(email);
            try (var dateien = Files.list(ordner)) {
                assertThat(dateien).as("Lesefassung liegt bis zum Ende der Transaktion da").hasSize(1);
            }
            org.springframework.transaction.support.TransactionSynchronizationUtils.invokeAfterCompletion(
                    org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations(),
                    org.springframework.transaction.support.TransactionSynchronization.STATUS_COMMITTED);
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }

        try (var dateien = Files.list(ordner)) {
            assertThat(dateien).isEmpty();
        }
    }

    @Test
    @DisplayName("Beleg gespeichert und Transaktion festgeschrieben: die Lesefassung bleibt")
    void lesefassungBleibtNachCommit() throws Exception {
        xmlAnhang("xrechnung.xml");
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("xrechnung.xml")))
                .thenReturn(daten(NUMMER, "XML"));
        when(lesefassung.erzeuge(any(Path.class))).thenReturn(LESEFASSUNG_PDF);
        when(lieferantDokumentRepository.saveAndFlush(any(LieferantDokument.class))).thenAnswer(aufruf -> {
            LieferantDokument gespeichert = aufruf.getArgument(0);
            gespeichert.setId(500L);
            return gespeichert;
        });
        Path ordner = tempDir.resolve("uploads").resolve("lieferanten").resolve("10");

        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.processLieferantAttachments(email);
            org.springframework.transaction.support.TransactionSynchronizationUtils.invokeAfterCompletion(
                    org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations(),
                    org.springframework.transaction.support.TransactionSynchronization.STATUS_COMMITTED);
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }

        try (var dateien = Files.list(ordner)) {
            assertThat(dateien).hasSize(1);
        }
    }
}
