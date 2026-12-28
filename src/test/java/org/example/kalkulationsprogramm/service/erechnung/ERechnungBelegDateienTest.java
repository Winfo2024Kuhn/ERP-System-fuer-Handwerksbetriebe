package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantDateiablage;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien.Datei;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung.Grund;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung.NichtUmwandelbar;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class ERechnungBelegDateienTest {

    private static final long LIEFERANT_ID = 7L;
    private static final byte[] PDF = "%PDF-1.7 Lesefassung".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] XML = "<Invoice/>".getBytes(StandardCharsets.UTF_8);

    @Mock
    private ERechnungLesefassung lesefassung;
    @Mock
    private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;

    @TempDir
    Path temp;

    private LieferantDateiablage dateiablage;
    private ERechnungBelegDateien belegDateien;

    @BeforeEach
    void setUp() {
        dateiablage = new LieferantDateiablage(temp.resolve("uploads").toString());
        belegDateien = new ERechnungBelegDateien(lesefassung, dateiablage, geschaeftsdokumentRepository,
                Mockito.mock(LieferantDokumentRepository.class), Mockito.mock(LieferantDokumentDateiService.class));
    }

    private Path lieferantOrdner() {
        return temp.resolve("uploads").resolve("lieferanten").resolve(String.valueOf(LIEFERANT_ID));
    }

    private Datei mailDatei(String name) throws Exception {
        Path pfad = temp.resolve("mail").resolve("uuid_" + name);
        Files.createDirectories(pfad.getParent());
        Files.write(pfad, name.endsWith(".xml") ? XML : PDF);
        return new Datei("uuid_" + name, name, pfad);
    }

    private static LieferantDokument dokument() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(LIEFERANT_ID);
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(11L);
        dokument.setLieferant(lieferant);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        return dokument;
    }

    private LieferantDokument lesefassungsBeleg(String nummer) throws Exception {
        LieferantDokument dokument = dokument();
        var gespeichert = dateiablage.speichereInhalt(LIEFERANT_ID, PDF, "xrechnung.pdf");
        dokument.setGespeicherterDateiname(gespeichert.gespeicherterDateiname());
        dokument.setOriginalDateiname("xrechnung.pdf");
        dokument.setOriginalXmlDateiname("uuid_xrechnung.xml");
        dokument.setLesefassung(true);
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokument(dokument);
        daten.setDokumentNummer(nummer);
        daten.setDatenquelle("XML");
        dokument.setGeschaeftsdaten(daten);
        // lenient: Ein Upload, der gar kein PDF ist, fragt den Beleg nicht erst ab.
        lenient().when(geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(LIEFERANT_ID, nummer))
                .thenReturn(List.of(daten));
        return dokument;
    }

    @Nested
    @DisplayName("Mail-Anhänge")
    class MailAnhaenge {

        @Test
        @DisplayName("Nur PDF: Anzeige ist das PDF, keine XML, keine Lesefassung")
        void nurPdf() throws Exception {
            LieferantDokument dokument = dokument();

            belegDateien.setzeDateien(dokument, LIEFERANT_ID, mailDatei("Rechnung.pdf"), null);

            assertThat(dokument.getGespeicherterDateiname()).isEqualTo("uuid_Rechnung.pdf");
            assertThat(dokument.getOriginalDateiname()).isEqualTo("Rechnung.pdf");
            assertThat(dokument.getOriginalXmlDateiname()).isNull();
            assertThat(dokument.isLesefassung()).isFalse();
            verifyNoInteractions(lesefassung);
        }

        @Test
        @DisplayName("PDF + XML: Anzeige ist das PDF des Lieferanten, die XML steht daneben")
        void pdfUndXml() throws Exception {
            LieferantDokument dokument = dokument();

            belegDateien.setzeDateien(dokument, LIEFERANT_ID, mailDatei("Rechnung.pdf"), mailDatei("xrechnung.xml"));

            assertThat(dokument.getGespeicherterDateiname()).isEqualTo("uuid_Rechnung.pdf");
            assertThat(dokument.getOriginalXmlDateiname()).isEqualTo("uuid_xrechnung.xml");
            assertThat(dokument.isLesefassung()).isFalse();
            verifyNoInteractions(lesefassung);
        }

        @Test
        @DisplayName("Nur XML: Lesefassung wird erzeugt, im Lieferanten-Ordner abgelegt und angezeigt")
        void nurXml() throws Exception {
            LieferantDokument dokument = dokument();
            Datei xml = mailDatei("xrechnung.xml");
            when(lesefassung.erzeuge(xml.pfad())).thenReturn(PDF);

            belegDateien.setzeDateien(dokument, LIEFERANT_ID, xml, xml);

            assertThat(dokument.isLesefassung()).isTrue();
            assertThat(dokument.getOriginalDateiname()).isEqualTo("xrechnung.pdf");
            assertThat(dokument.getOriginalXmlDateiname()).isEqualTo("uuid_xrechnung.xml");
            Path lesefassungsDatei = lieferantOrdner().resolve(dokument.getGespeicherterDateiname());
            assertThat(Files.readAllBytes(lesefassungsDatei)).isEqualTo(PDF);
            // Die XML bleibt unverändert liegen.
            assertThat(Files.readAllBytes(xml.pfad())).isEqualTo(XML);
        }

        @Test
        @DisplayName("Nur XML, Umwandlung scheitert: Beleg entsteht trotzdem, XML bleibt die Anzeige")
        void nurXmlUmwandlungScheitert() throws Exception {
            LieferantDokument dokument = dokument();
            Datei xml = mailDatei("xrechnung.xml");
            when(lesefassung.erzeuge(xml.pfad())).thenThrow(new NichtUmwandelbar(Grund.KEINE_E_RECHNUNG, "Test"));

            belegDateien.setzeDateien(dokument, LIEFERANT_ID, xml, xml);

            assertThat(dokument.isLesefassung()).isFalse();
            assertThat(dokument.getGespeicherterDateiname()).isEqualTo("uuid_xrechnung.xml");
            assertThat(dokument.getOriginalDateiname()).isEqualTo("xrechnung.xml");
            assertThat(dokument.getOriginalXmlDateiname()).isEqualTo("uuid_xrechnung.xml");
            assertThat(lieferantOrdner()).doesNotExist();
        }
    }

    @Nested
    @DisplayName("Hand-Upload")
    class HandUpload {

        @Test
        @DisplayName("PDF: wird gespeichert wie bisher, keine Lesefassung")
        void pdf() throws Exception {
            var upload = belegDateien.speichereUpload(LIEFERANT_ID,
                    new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", PDF));

            assertThat(upload.originalDateiname()).isEqualTo("Rechnung.pdf");
            assertThat(upload.originalXmlDateiname()).isNull();
            assertThat(upload.lesefassung()).isFalse();
            assertThat(upload.istXml()).isFalse();
            assertThat(upload.analysePfad()).isEqualTo(lieferantOrdner().resolve(upload.gespeicherterDateiname()));
            assertThat(upload.analyseName()).isEqualTo("Rechnung.pdf");
            assertThat(upload.gespeicherteNamen()).containsExactly(upload.gespeicherterDateiname());
            verifyNoInteractions(lesefassung);
        }

        @Test
        @DisplayName("XML: Original bleibt, Lesefassung ist die Anzeige, analysiert wird die XML")
        void xml() throws Exception {
            when(lesefassung.erzeuge(any(Path.class))).thenReturn(PDF);

            var upload = belegDateien.speichereUpload(LIEFERANT_ID,
                    new MockMultipartFile("datei", "XRechnung Müller.XML", "text/xml", XML));

            assertThat(upload.lesefassung()).isTrue();
            assertThat(upload.istXml()).isTrue();
            assertThat(upload.originalDateiname()).isEqualTo("XRechnung Müller.pdf");
            assertThat(Files.readAllBytes(lieferantOrdner().resolve(upload.gespeicherterDateiname()))).isEqualTo(PDF);
            assertThat(Files.readAllBytes(lieferantOrdner().resolve(upload.originalXmlDateiname()))).isEqualTo(XML);
            assertThat(upload.analysePfad()).isEqualTo(lieferantOrdner().resolve(upload.originalXmlDateiname()));
            assertThat(upload.analyseName()).isEqualTo("XRechnung Müller.XML");
            assertThat(upload.gespeicherteNamen())
                    .containsExactlyInAnyOrder(upload.gespeicherterDateiname(), upload.originalXmlDateiname());

            LieferantDokument dokument = dokument();
            upload.uebertrageAuf(dokument);
            assertThat(dokument.getGespeicherterDateiname()).isEqualTo(upload.gespeicherterDateiname());
            assertThat(dokument.getOriginalDateiname()).isEqualTo("XRechnung Müller.pdf");
            assertThat(dokument.getOriginalXmlDateiname()).isEqualTo(upload.originalXmlDateiname());
            assertThat(dokument.isLesefassung()).isTrue();
        }

        @Test
        @DisplayName("XML, Umwandlung scheitert: XML wird trotzdem gespeichert und ist die Anzeige")
        void xmlUmwandlungScheitert() throws Exception {
            when(lesefassung.erzeuge(any(Path.class))).thenThrow(new NichtUmwandelbar(Grund.ZU_GROSS, null));

            var upload = belegDateien.speichereUpload(LIEFERANT_ID,
                    new MockMultipartFile("datei", "daten.xml", "text/xml", XML));

            assertThat(upload.lesefassung()).isFalse();
            assertThat(upload.istXml()).isTrue();
            assertThat(upload.gespeicherterDateiname()).isEqualTo(upload.originalXmlDateiname()).endsWith("_daten.xml");
            assertThat(upload.originalDateiname()).isEqualTo("daten.xml");
        }

        @Test
        @DisplayName("Path Traversal im Dateinamen: XML und Lesefassung bleiben im Lieferanten-Ordner")
        void traversal() throws Exception {
            when(lesefassung.erzeuge(any(Path.class))).thenReturn(PDF);

            var upload = belegDateien.speichereUpload(LIEFERANT_ID,
                    new MockMultipartFile("datei", "../../etc/passwd.xml", "text/xml", XML));

            assertThat(upload.originalDateiname()).isEqualTo("passwd.pdf");
            try (var dateien = Files.list(lieferantOrdner())) {
                assertThat(dateien).hasSize(2);
            }
            assertThat(temp.resolve("etc")).doesNotExist();
        }
    }

    @Nested
    @DisplayName("PDF kommt später")
    class PdfKommtSpaeter {

        @Test
        @DisplayName("Mail-PDF ersetzt die Lesefassung: XML und Geschäftsdaten bleiben, Lesefassungs-Datei weg")
        void ersetztLesefassung() throws Exception {
            LieferantDokument beleg = lesefassungsBeleg("RE-2026-0814");
            Path alteLesefassung = lieferantOrdner().resolve(beleg.getGespeicherterDateiname());
            assertThat(alteLesefassung).exists();

            var ersetzt = belegDateien.ersetzeLesefassung(LIEFERANT_ID, "RE-2026-0814",
                    LieferantDokumentTyp.RECHNUNG, "uuid_Rechnung.pdf", "Rechnung.pdf");

            assertThat(ersetzt).containsSame(beleg);
            assertThat(beleg.isLesefassung()).isFalse();
            assertThat(beleg.getGespeicherterDateiname()).isEqualTo("uuid_Rechnung.pdf");
            assertThat(beleg.getOriginalDateiname()).isEqualTo("Rechnung.pdf");
            assertThat(beleg.getOriginalXmlDateiname()).isEqualTo("uuid_xrechnung.xml");
            assertThat(beleg.getGeschaeftsdaten().getDatenquelle()).isEqualTo("XML");
            assertThat(alteLesefassung).doesNotExist();
        }

        @Test
        @DisplayName("Typ unbekannt (KI hat keinen erkannt): ersetzt trotzdem")
        void ohneTyp() throws Exception {
            LieferantDokument beleg = lesefassungsBeleg("RE-1");

            assertThat(belegDateien.ersetzeLesefassung(LIEFERANT_ID, "RE-1", null, "uuid_a.pdf", "a.pdf"))
                    .containsSame(beleg);
        }

        @Test
        @DisplayName("Beleg mit echtem PDF (keine Lesefassung): bleibt ein Duplikat, nichts wird ersetzt")
        void keineLesefassung() throws Exception {
            LieferantDokument beleg = lesefassungsBeleg("RE-2");
            beleg.setLesefassung(false);
            String vorher = beleg.getGespeicherterDateiname();

            assertThat(belegDateien.ersetzeLesefassung(LIEFERANT_ID, "RE-2", LieferantDokumentTyp.RECHNUNG,
                    "uuid_a.pdf", "a.pdf")).isEmpty();
            assertThat(beleg.getGespeicherterDateiname()).isEqualTo(vorher);
            assertThat(lieferantOrdner().resolve(vorher)).exists();
        }

        @Test
        @DisplayName("Anderer Dokumenttyp mit gleicher Nummer (Lieferschein): ersetzt nicht")
        void andererTyp() throws Exception {
            LieferantDokument beleg = lesefassungsBeleg("2026-77");

            assertThat(belegDateien.ersetzeLesefassung(LIEFERANT_ID, "2026-77", LieferantDokumentTyp.LIEFERSCHEIN,
                    "uuid_ls.pdf", "ls.pdf")).isEmpty();
            assertThat(beleg.isLesefassung()).isTrue();
        }

        @Test
        @DisplayName("Ohne Nummer oder unbekannte Nummer: nichts")
        void ohneNummer() {
            assertThat(belegDateien.ersetzeLesefassung(LIEFERANT_ID, " ", null, "a.pdf", "a.pdf")).isEmpty();
            assertThat(belegDateien.ersetzeLesefassung(LIEFERANT_ID, null, null, "a.pdf", "a.pdf")).isEmpty();
            when(geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(LIEFERANT_ID, "X-1"))
                    .thenReturn(List.of());
            assertThat(belegDateien.ersetzeLesefassung(LIEFERANT_ID, "X-1", null, "a.pdf", "a.pdf")).isEmpty();
        }

        @Test
        @DisplayName("Hand-Upload eines PDFs ersetzt die Lesefassung und liegt im Lieferanten-Ordner")
        void uploadErsetzt() throws Exception {
            LieferantDokument beleg = lesefassungsBeleg("RE-3");
            String alteLesefassung = beleg.getGespeicherterDateiname();

            var ersetzt = belegDateien.ersetzeLesefassungDurchUpload(LIEFERANT_ID, "RE-3",
                    LieferantDokumentTyp.RECHNUNG,
                    new MockMultipartFile("datei", "Original Rechnung.pdf", "application/pdf", PDF));

            assertThat(ersetzt).containsSame(beleg);
            assertThat(beleg.isLesefassung()).isFalse();
            assertThat(beleg.getOriginalDateiname()).isEqualTo("Original Rechnung.pdf");
            assertThat(lieferantOrdner().resolve(beleg.getGespeicherterDateiname())).exists();
            assertThat(lieferantOrdner().resolve(alteLesefassung)).doesNotExist();
        }

        @Test
        @DisplayName("Import mit vorhandener Nummer am PC: das PDF ersetzt die Lesefassung des Belegs")
        void zuordnungAmPc() throws Exception {
            LieferantDokument beleg = lesefassungsBeleg("RE-5");

            var ergaenzt = belegDateien.ordneUploadVorhandenemBelegZu(LIEFERANT_ID, "RE-5",
                    LieferantDokumentTyp.RECHNUNG,
                    new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", PDF), false);

            assertThat(ergaenzt).containsSame(beleg);
            assertThat(beleg.isLesefassung()).isFalse();
        }

        @Test
        @DisplayName("Import mit vorhandener Nummer vom Handy: bleibt ein Doppel – kein Beleg zurück, nichts gespeichert")
        void zuordnungMobilBleibtDoppel() throws Exception {
            LieferantDokument beleg = lesefassungsBeleg("RE-6");

            var ergaenzt = belegDateien.ordneUploadVorhandenemBelegZu(LIEFERANT_ID, "RE-6",
                    LieferantDokumentTyp.RECHNUNG,
                    new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", PDF), true);

            assertThat(ergaenzt).isEmpty();
            assertThat(beleg.isLesefassung()).isTrue();
            try (var dateien = Files.list(lieferantOrdner())) {
                assertThat(dateien).hasSize(1);
            }
        }

        @Test
        @DisplayName("Hand-Upload: XML, Foto oder als PDF getarnte Datei ersetzt nichts und speichert nichts")
        void uploadKeinPdf() throws Exception {
            LieferantDokument beleg = lesefassungsBeleg("RE-4");

            for (MockMultipartFile datei : List.of(
                    new MockMultipartFile("datei", "noch.xml", "text/xml", XML),
                    new MockMultipartFile("datei", "foto.jpg", "image/jpeg", new byte[] { 1, 2, 3 }),
                    new MockMultipartFile("datei", "getarnt.pdf", "application/pdf", "<html>".getBytes()))) {
                assertThat(belegDateien.ersetzeLesefassungDurchUpload(LIEFERANT_ID, "RE-4",
                        LieferantDokumentTyp.RECHNUNG, datei)).isEmpty();
            }
            assertThat(beleg.isLesefassung()).isTrue();
            try (var dateien = Files.list(lieferantOrdner())) {
                assertThat(dateien).hasSize(1);
            }
        }
    }

    @Nested
    @DisplayName("Altbestand")
    class Altbestand {

        @Test
        @DisplayName("Beleg mit XML als Anzeige wird auf die Lesefassung umgestellt")
        void stelltUm() throws Exception {
            LieferantDokument dokument = dokument();
            Datei xml = mailDatei("alt.xml");
            dokument.setGespeicherterDateiname(xml.gespeicherterName());
            dokument.setOriginalDateiname(xml.anzeigeName());
            when(lesefassung.erzeuge(xml.pfad())).thenReturn(PDF);

            assertThat(belegDateien.stelleAufLesefassungUm(dokument, xml.pfad())).isTrue();

            assertThat(dokument.isLesefassung()).isTrue();
            assertThat(dokument.getOriginalXmlDateiname()).isEqualTo("uuid_alt.xml");
            assertThat(dokument.getOriginalDateiname()).isEqualTo("alt.pdf");
            assertThat(lieferantOrdner().resolve(dokument.getGespeicherterDateiname())).exists();
        }

        @Test
        @DisplayName("Umwandlung scheitert: nur die XML wird vermerkt, Anzeige bleibt")
        void scheitert() throws Exception {
            LieferantDokument dokument = dokument();
            Datei xml = mailDatei("alt.xml");
            dokument.setGespeicherterDateiname(xml.gespeicherterName());
            dokument.setOriginalDateiname(xml.anzeigeName());
            when(lesefassung.erzeuge(xml.pfad())).thenThrow(new NichtUmwandelbar(Grund.KEINE_E_RECHNUNG, "Test"));

            assertThat(belegDateien.stelleAufLesefassungUm(dokument, xml.pfad())).isFalse();

            assertThat(dokument.isLesefassung()).isFalse();
            assertThat(dokument.getGespeicherterDateiname()).isEqualTo("uuid_alt.xml");
            assertThat(dokument.getOriginalXmlDateiname()).isEqualTo("uuid_alt.xml");
        }

        @Test
        @DisplayName("Schon umgestellt: kein zweiter Lauf")
        void idempotent() throws Exception {
            LieferantDokument dokument = dokument();
            dokument.setLesefassung(true);
            dokument.setGespeicherterDateiname("uuid_alt.pdf");

            assertThat(belegDateien.stelleAufLesefassungUm(dokument, temp.resolve("egal.xml"))).isFalse();
            verify(lesefassung, never()).erzeuge(any(Path.class));
        }
    }

    @Nested
    @DisplayName("XML kommt später")
    class XmlKommtSpaeter {

        private LieferantDokument pdfBeleg(String nummer) {
            LieferantDokument dokument = dokument();
            dokument.setGespeicherterDateiname("uuid_Rechnung.pdf");
            dokument.setOriginalDateiname("Rechnung.pdf");
            LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
            daten.setDokument(dokument);
            daten.setDokumentNummer(nummer);
            daten.setDatenquelle("AI");
            dokument.setGeschaeftsdaten(daten);
            lenient().when(geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(LIEFERANT_ID, nummer))
                    .thenReturn(List.of(daten));
            return dokument;
        }

        @Test
        @DisplayName("Mail-XML wird am Beleg ohne XML vermerkt; Anzeige, Lesefassungs-Kennzeichen und Daten bleiben")
        void vermerktXml() {
            LieferantDokument beleg = pdfBeleg("RE-1");

            assertThat(belegDateien.vermerkeSpaetereXml(LIEFERANT_ID, "RE-1", LieferantDokumentTyp.RECHNUNG,
                    "uuid_xrechnung.xml")).containsSame(beleg);

            assertThat(beleg.getOriginalXmlDateiname()).isEqualTo("uuid_xrechnung.xml");
            assertThat(beleg.getGespeicherterDateiname()).isEqualTo("uuid_Rechnung.pdf");
            assertThat(beleg.isLesefassung()).isFalse();
            assertThat(beleg.getGeschaeftsdaten().getDatenquelle()).isEqualTo("AI");
            verifyNoInteractions(lesefassung);
        }

        @Test
        @DisplayName("Beleg hat schon eine XML, zeigt eine Lesefassung, hat einen anderen Typ oder die Nummer fehlt: nichts")
        void vermerktNichts() throws Exception {
            LieferantDokument mitXml = pdfBeleg("RE-1");
            mitXml.setOriginalXmlDateiname("uuid_erste.xml");
            assertThat(belegDateien.vermerkeSpaetereXml(LIEFERANT_ID, "RE-1", null, "uuid_zweite.xml")).isEmpty();
            assertThat(mitXml.getOriginalXmlDateiname()).isEqualTo("uuid_erste.xml");

            lesefassungsBeleg("RE-2");
            assertThat(belegDateien.vermerkeSpaetereXml(LIEFERANT_ID, "RE-2", null, "uuid_zweite.xml")).isEmpty();

            LieferantDokument lieferschein = pdfBeleg("RE-3");
            lieferschein.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
            assertThat(belegDateien.vermerkeSpaetereXml(LIEFERANT_ID, "RE-3", LieferantDokumentTyp.RECHNUNG,
                    "uuid_x.xml")).isEmpty();
            assertThat(lieferschein.getOriginalXmlDateiname()).isNull();

            LieferantDokument zeigtXml = pdfBeleg("RE-4");
            zeigtXml.setGespeicherterDateiname("uuid_alt.XML");
            assertThat(belegDateien.vermerkeSpaetereXml(LIEFERANT_ID, "RE-4", null, "uuid_x.xml")).isEmpty();

            assertThat(belegDateien.vermerkeSpaetereXml(LIEFERANT_ID, " ", null, "uuid_x.xml")).isEmpty();
            assertThat(belegDateien.vermerkeSpaetereXml(LIEFERANT_ID, "RE-1", null, null)).isEmpty();
        }

        @Test
        @DisplayName("Import mit vorhandener Nummer am PC: die passende XML wird am Beleg vermerkt, eine fremde Datei ist ein Doppel")
        void zuordnungAmPc() throws Exception {
            byte[] muster = Files.readAllBytes(Path.of("src/test/resources/erechnung/xrechnung-cii.xml"));
            LieferantDokument beleg = pdfBeleg("RE-2026-0814");

            assertThat(belegDateien.ordneUploadVorhandenemBelegZu(LIEFERANT_ID, "RE-2026-0814", null,
                    new MockMultipartFile("datei", "foto.jpg", "image/jpeg", new byte[] { 1, 2, 3 }), false))
                    .isEmpty();
            assertThat(belegDateien.ordneUploadVorhandenemBelegZu(LIEFERANT_ID, "RE-2026-0814", null,
                    new MockMultipartFile("datei", "xrechnung.xml", "application/xml", muster), true))
                    .isEmpty();
            assertThat(beleg.getOriginalXmlDateiname()).isNull();

            assertThat(belegDateien.ordneUploadVorhandenemBelegZu(LIEFERANT_ID, "RE-2026-0814", null,
                    new MockMultipartFile("datei", "xrechnung.xml", "application/xml", muster), false))
                    .containsSame(beleg);
            assertThat(beleg.getOriginalXmlDateiname()).endsWith("xrechnung.xml");
        }

        @Test
        @DisplayName("Hand-Upload: nur eine echte E-Rechnung mit genau dieser Nummer wird gespeichert und vermerkt")
        void uploadNurPassendeXml() throws Exception {
            byte[] muster = Files.readAllBytes(Path.of("src/test/resources/erechnung/xrechnung-cii.xml"));
            LieferantDokument beleg = pdfBeleg("RE-2026-0814");

            assertThat(belegDateien.vermerkeSpaetereXmlAusUpload(LIEFERANT_ID, "RE-2026-0814", null,
                    new MockMultipartFile("datei", "../../xrechnung.xml", "application/xml", muster)))
                    .containsSame(beleg);

            assertThat(beleg.getOriginalXmlDateiname()).endsWith("xrechnung.xml").doesNotContain("/", "..");
            assertThat(lieferantOrdner().resolve(beleg.getOriginalXmlDateiname())).hasBinaryContent(muster);
        }

        @Test
        @DisplayName("Hand-Upload: falsche Nummer, kein XML, DOCTYPE-Datei oder PDF mit .xml-Endung – nichts bleibt liegen")
        void uploadVerwirftUnpassendes() throws Exception {
            byte[] muster = Files.readAllBytes(Path.of("src/test/resources/erechnung/xrechnung-cii.xml"));
            LieferantDokument beleg = pdfBeleg("RE-9999");
            String xxe = "<!DOCTYPE Invoice [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
                    + "<Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"><ID>RE-9999</ID></Invoice>";

            assertThat(belegDateien.vermerkeSpaetereXmlAusUpload(LIEFERANT_ID, "RE-9999", null,
                    new MockMultipartFile("datei", "andere.xml", "application/xml", muster))).isEmpty();
            assertThat(belegDateien.vermerkeSpaetereXmlAusUpload(LIEFERANT_ID, "RE-9999", null,
                    new MockMultipartFile("datei", "xxe.xml", "application/xml", xxe.getBytes(StandardCharsets.UTF_8))))
                    .isEmpty();
            assertThat(belegDateien.vermerkeSpaetereXmlAusUpload(LIEFERANT_ID, "RE-9999", null,
                    new MockMultipartFile("datei", "getarnt.xml", "application/xml", PDF))).isEmpty();
            assertThat(belegDateien.vermerkeSpaetereXmlAusUpload(LIEFERANT_ID, "RE-9999", null,
                    new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", PDF))).isEmpty();

            assertThat(beleg.getOriginalXmlDateiname()).isNull();
            if (Files.exists(lieferantOrdner())) {
                try (var dateien = Files.list(lieferantOrdner())) {
                    assertThat(dateien).isEmpty();
                }
            }
        }
    }
}
