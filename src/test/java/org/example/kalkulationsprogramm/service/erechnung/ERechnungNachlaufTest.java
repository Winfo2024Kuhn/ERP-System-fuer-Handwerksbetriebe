package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.PlatformTransactionManager;

@ExtendWith(MockitoExtension.class)
class ERechnungNachlaufTest {

    @Mock
    private LieferantDokumentRepository dokumentRepository;
    @Mock
    private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Mock
    private EmailAttachmentRepository anhangRepository;
    @Mock
    private LieferantDokumentDateiService dokumentDateiService;
    @Mock
    private ERechnungBelegDateien belegDateien;
    @Mock
    private PlatformTransactionManager transactionManager;

    @TempDir
    Path temp;

    private ERechnungNachlauf nachlauf;
    private Function<EmailAttachment, Path> anhangPfad;
    private Email email;

    @BeforeEach
    void setUp() {
        nachlauf = new ERechnungNachlauf(dokumentRepository, geschaeftsdokumentRepository, anhangRepository,
                dokumentDateiService, belegDateien, transactionManager);
        anhangPfad = anhang -> temp.resolve(anhang.getStoredFilename());
        email = new Email();
        email.setId(1L);
        email.setAttachments(new ArrayList<>());
        lenient().when(anhangRepository.findIdsXmlAnhaengeOhneVermerk(anyLong(), any(Pageable.class)))
                .thenReturn(List.of());
    }

    private EmailAttachment anhang(long id, String name, boolean dateiAnlegen) throws Exception {
        EmailAttachment anhang = new EmailAttachment();
        anhang.setId(id);
        anhang.setOriginalFilename(name);
        anhang.setStoredFilename("uuid_" + id + "_" + name);
        anhang.setInlineAttachment(false);
        anhang.setEmail(email);
        email.getAttachments().add(anhang);
        if (dateiAnlegen) {
            Files.writeString(temp.resolve(anhang.getStoredFilename()), name.endsWith(".pdf") ? "%PDF-1.7" : "<x/>");
        }
        return anhang;
    }

    /** Beleg 100, dessen Anzeige-Datei die XML des Anhangs ist. */
    private LieferantDokument xmlBeleg(EmailAttachment xmlAnhang, String nummer) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(10L);
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokumentNummer(nummer);
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(100L);
        dokument.setLieferant(lieferant);
        dokument.setOriginalDateiname(xmlAnhang.getOriginalFilename());
        dokument.setGespeicherterDateiname(xmlAnhang.getStoredFilename());
        dokument.setGeschaeftsdaten(daten);
        xmlAnhang.setLieferantDokument(dokument);
        when(dokumentRepository.findIdsMitXmlAnzeigedatei(eq(0L), any(Pageable.class))).thenReturn(List.of(100L));
        when(dokumentRepository.findIdsMitXmlAnzeigedatei(eq(100L), any(Pageable.class))).thenReturn(List.of());
        when(dokumentRepository.findById(100L)).thenReturn(Optional.of(dokument));
        lenient().when(anhangRepository.findByLieferantDokumentId(100L)).thenReturn(List.of(xmlAnhang));
        return dokument;
    }

    @Test
    @DisplayName("PDF in derselben Mail: der Beleg zeigt danach die PDF, die XML ist vermerkt")
    void stelltAufPdfDerselbenMailUm() throws Exception {
        EmailAttachment pdf = anhang(1L, "ReNr. 2026-0814.pdf", true);
        EmailAttachment xml = anhang(2L, "Rechnung2026-0814.xml", true);
        LieferantDokument dokument = xmlBeleg(xml, "2026-0814");

        assertThat(nachlauf.stelleAltbestandUm(anhangPfad)).isEqualTo(1);

        assertThat(dokument.getGespeicherterDateiname()).isEqualTo(pdf.getStoredFilename());
        assertThat(dokument.getOriginalDateiname()).isEqualTo("ReNr. 2026-0814.pdf");
        assertThat(dokument.getOriginalXmlDateiname()).isEqualTo(xml.getStoredFilename());
        assertThat(dokument.isLesefassung()).isFalse();
        assertThat(pdf.getLieferantDokument()).isSameAs(dokument);
        assertThat(pdf.getAiProcessed()).isTrue();
        verify(dokumentRepository).save(dokument);
        verify(belegDateien, never()).stelleAufLesefassungUm(any(), any());
    }

    @Test
    @DisplayName("Profilkennung statt Nummer gespeichert: die Nummer kommt aus der XML, die richtige von zwei PDFs wird gefunden")
    void profilkennungZaehltWieFehlendeNummer() throws Exception {
        anhang(1L, "Lieferschein.pdf", true);
        EmailAttachment pdf = anhang(3L, "ReNr. 2026-0814.pdf", true);
        EmailAttachment xml = anhang(2L, "xrechnung.xml", true);
        Files.writeString(temp.resolve(xml.getStoredFilename()), "<Invoice><ID>2026-0814</ID></Invoice>");
        LieferantDokument dokument = xmlBeleg(xml, "URN:cen.eu:en16931:2017");

        assertThat(nachlauf.stelleAltbestandUm(anhangPfad)).isEqualTo(1);

        assertThat(dokument.getGespeicherterDateiname()).isEqualTo(pdf.getStoredFilename());
        assertThat(dokument.getOriginalXmlDateiname()).isEqualTo(xml.getStoredFilename());
        verify(belegDateien, never()).stelleAufLesefassungUm(any(), any());
    }

    @Test
    @DisplayName("Keine PDF in der Mail: der Beleg bekommt die Lesefassung")
    void lesefassungWennKeinePdf() throws Exception {
        EmailAttachment xml = anhang(2L, "Rechnung.xml", true);
        LieferantDokument dokument = xmlBeleg(xml, "RE-1");
        Path xmlPfad = temp.resolve(xml.getStoredFilename());
        when(dokumentDateiService.findeDatei(dokument)).thenReturn(Optional.of(xmlPfad));
        when(belegDateien.stelleAufLesefassungUm(dokument, xmlPfad)).thenReturn(true);

        assertThat(nachlauf.stelleAltbestandUm(anhangPfad)).isEqualTo(1);

        verify(dokumentRepository).save(dokument);
    }

    @Test
    @DisplayName("Hand-Upload ohne Mail-Anhang: Lesefassung aus der Datei im Lieferanten-Ordner")
    void handUploadOhneAnhang() throws Exception {
        EmailAttachment xml = anhang(2L, "Rechnung.xml", true);
        LieferantDokument dokument = xmlBeleg(xml, "RE-1");
        when(anhangRepository.findByLieferantDokumentId(100L)).thenReturn(List.of());
        Path xmlPfad = temp.resolve(xml.getStoredFilename());
        when(dokumentDateiService.findeDatei(dokument)).thenReturn(Optional.of(xmlPfad));
        when(belegDateien.stelleAufLesefassungUm(dokument, xmlPfad)).thenReturn(true);

        assertThat(nachlauf.stelleAltbestandUm(anhangPfad)).isEqualTo(1);
    }

    @Test
    @DisplayName("Umwandlung scheitert: zählt nicht, der Beleg wird aber gespeichert (XML vermerkt)")
    void umwandlungScheitert() throws Exception {
        EmailAttachment xml = anhang(2L, "Rechnung.xml", true);
        LieferantDokument dokument = xmlBeleg(xml, "RE-1");
        Path xmlPfad = temp.resolve(xml.getStoredFilename());
        when(dokumentDateiService.findeDatei(dokument)).thenReturn(Optional.of(xmlPfad));
        when(belegDateien.stelleAufLesefassungUm(dokument, xmlPfad)).thenReturn(false);

        assertThat(nachlauf.stelleAltbestandUm(anhangPfad)).isZero();

        verify(dokumentRepository).save(dokument);
    }

    @Test
    @DisplayName("XML-Datei fehlt auf der Platte: Beleg bleibt unberührt")
    void xmlDateiFehlt() throws Exception {
        EmailAttachment xml = anhang(2L, "Rechnung.xml", false);
        LieferantDokument dokument = xmlBeleg(xml, "RE-1");
        when(dokumentDateiService.findeDatei(dokument)).thenReturn(Optional.empty());

        assertThat(nachlauf.stelleAltbestandUm(anhangPfad)).isZero();

        assertThat(dokument.getGespeicherterDateiname()).isEqualTo(xml.getStoredFilename());
        verify(dokumentRepository, never()).save(any(LieferantDokument.class));
        verify(belegDateien, never()).stelleAufLesefassungUm(any(), any());
    }

    @Test
    @DisplayName("PDF gehört schon einem anderen Dokument: wird nicht gekapert, es gibt die Lesefassung")
    void kapertKeineFremdePdf() throws Exception {
        EmailAttachment pdf = anhang(1L, "ReNr. 2026-0814.pdf", true);
        EmailAttachment xml = anhang(2L, "Rechnung2026-0814.xml", true);
        LieferantDokument fremd = new LieferantDokument();
        fremd.setId(200L);
        pdf.setLieferantDokument(fremd);
        LieferantDokument dokument = xmlBeleg(xml, "2026-0814");
        Path xmlPfad = temp.resolve(xml.getStoredFilename());
        when(dokumentDateiService.findeDatei(dokument)).thenReturn(Optional.of(xmlPfad));
        when(belegDateien.stelleAufLesefassungUm(dokument, xmlPfad)).thenReturn(true);

        assertThat(nachlauf.stelleAltbestandUm(anhangPfad)).isEqualTo(1);

        assertThat(dokument.getGespeicherterDateiname()).isEqualTo(xml.getStoredFilename());
        assertThat(pdf.getLieferantDokument()).isSameAs(fremd);
    }

    @Test
    @DisplayName("PDF-Datei fehlt auf der Platte: nicht darauf umstellen, sondern Lesefassung")
    void pdfDateiFehlt() throws Exception {
        anhang(1L, "ReNr. 2026-0814.pdf", false);
        EmailAttachment xml = anhang(2L, "Rechnung2026-0814.xml", true);
        LieferantDokument dokument = xmlBeleg(xml, "2026-0814");
        Path xmlPfad = temp.resolve(xml.getStoredFilename());
        when(dokumentDateiService.findeDatei(dokument)).thenReturn(Optional.of(xmlPfad));
        when(belegDateien.stelleAufLesefassungUm(dokument, xmlPfad)).thenReturn(true);

        assertThat(nachlauf.stelleAltbestandUm(anhangPfad)).isEqualTo(1);

        assertThat(dokument.getGespeicherterDateiname()).isEqualTo(xml.getStoredFilename());
    }

    @Test
    @DisplayName("Idempotent: schon umgestellter Beleg wird übersprungen")
    void idempotent() throws Exception {
        EmailAttachment xml = anhang(2L, "Rechnung.xml", true);
        LieferantDokument dokument = xmlBeleg(xml, "RE-1");
        dokument.setLesefassung(true);

        assertThat(nachlauf.stelleAltbestandUm(anhangPfad)).isZero();

        verify(dokumentRepository, never()).save(any(LieferantDokument.class));
    }

    @Test
    @DisplayName("Ein Fehler bei einem Beleg hält den Lauf nicht auf, und es wird in Blöcken gelesen")
    void fehlerUndBloecke() {
        when(dokumentRepository.findIdsMitXmlAnzeigedatei(eq(0L), any(Pageable.class))).thenReturn(List.of(5L, 6L));
        when(dokumentRepository.findIdsMitXmlAnzeigedatei(eq(6L), any(Pageable.class))).thenReturn(List.of());
        when(dokumentRepository.findById(5L)).thenThrow(new IllegalStateException("Max Mustermann"));
        when(dokumentRepository.findById(6L)).thenReturn(Optional.empty());

        assertThat(nachlauf.stelleAltbestandUm(anhangPfad)).isZero();

        verify(dokumentRepository).findById(6L);
        verify(dokumentRepository).findIdsMitXmlAnzeigedatei(eq(6L), any(Pageable.class));
    }

    @Test
    @DisplayName("Altes PDF+XML-Paar: die XML wird vermerkt, wenn ihre Datei da ist")
    void vermerktXmlBeiAltemPaar() throws Exception {
        when(dokumentRepository.findIdsMitXmlAnzeigedatei(anyLong(), any(Pageable.class))).thenReturn(List.of());
        EmailAttachment xml = anhang(2L, "xrechnung.xml", true);
        EmailAttachment ohneDatei = anhang(3L, "weg.xml", false);
        LieferantDokument mitPdf = new LieferantDokument();
        mitPdf.setId(300L);
        mitPdf.setGespeicherterDateiname("uuid_rechnung.pdf");
        xml.setLieferantDokument(mitPdf);
        LieferantDokument ohne = new LieferantDokument();
        ohne.setId(301L);
        ohne.setGespeicherterDateiname("uuid_b.pdf");
        ohneDatei.setLieferantDokument(ohne);
        when(anhangRepository.findIdsXmlAnhaengeOhneVermerk(eq(0L), any(Pageable.class))).thenReturn(List.of(2L, 3L));
        when(anhangRepository.findIdsXmlAnhaengeOhneVermerk(eq(3L), any(Pageable.class))).thenReturn(List.of());
        when(anhangRepository.findById(2L)).thenReturn(Optional.of(xml));
        when(anhangRepository.findById(3L)).thenReturn(Optional.of(ohneDatei));
        when(dokumentDateiService.findeOriginalXml(mitPdf)).thenReturn(Optional.of(temp.resolve(xml.getStoredFilename())));
        when(dokumentDateiService.findeOriginalXml(ohne)).thenReturn(Optional.empty());

        nachlauf.stelleAltbestandUm(anhangPfad);

        assertThat(mitPdf.getOriginalXmlDateiname()).isEqualTo(xml.getStoredFilename());
        assertThat(mitPdf.getGespeicherterDateiname()).isEqualTo("uuid_rechnung.pdf");
        verify(dokumentRepository).save(mitPdf);
        assertThat(ohne.getOriginalXmlDateiname()).isNull();
        verify(dokumentRepository, never()).save(ohne);
    }
}
