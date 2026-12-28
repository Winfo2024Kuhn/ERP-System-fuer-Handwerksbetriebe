package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Textbaustein;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.service.RechnungPdfService.RechnungDto;
import org.example.kalkulationsprogramm.service.leistungsdatum.Leistungszeitraum;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungAngaben;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungPdfBau;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * {@code {{LEISTUNGSDATUM}}} in automatisch verschickten Dokumenten: Auftragsbestätigung und Mahnung
 * drucken den Wert oder nichts, nie den rohen Platzhalter.
 */
@ExtendWith(MockitoExtension.class)
class AutoVersandLeistungsdatumTest {

    private static final LocalDate VON = LocalDate.of(2026, 12, 1);
    private static final LocalDate BIS = LocalDate.of(2026, 12, 15);
    private static final String BAUSTEIN = "<p>Ausgeführt: [{{LEISTUNGSDATUM}}]</p>";

    @Mock private AusgangsGeschaeftsDokumentRepository dokumentRepository;
    @Mock private FirmeninformationRepository firmaRepository;
    @Mock private FormularTemplateService formularTemplateService;
    @Mock private FormularTextbausteinDefaultService textbausteinDefaults;
    @Mock private RechnungPdfService rechnungPdfService;

    @InjectMocks private AutoAuftragsbestaetigungVersandService abVersand;
    @InjectMocks private MahnungPdfBau mahnungPdf;

    private static AusgangsGeschaeftsDokument dokument(AusgangsGeschaeftsDokumentTyp typ, LocalDate von, LocalDate bis) {
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setId(7L);
        d.setTyp(typ);
        d.setDokumentNummer("DOK-7");
        d.setPositionenJson("{\"blocks\":[{\"type\":\"SERVICE\",\"title\":\"Geländer\",\"quantity\":1,\"price\":100}]}");
        d.setLeistungsdatum(von);
        d.setLeistungsdatumBis(bis);
        return d;
    }

    private void vorlageMitBaustein(String dokumenttyp) {
        Textbaustein baustein = new Textbaustein();
        baustein.setId(1L);
        baustein.setName("Leistungsdatum");
        baustein.setHtml(BAUSTEIN);
        when(formularTemplateService.getPreferredTemplateForDokumenttyp(dokumenttyp, null))
                .thenReturn(Optional.of("standard-briefpapier"));
        when(textbausteinDefaults.loadForDokumenttyp("standard-briefpapier", dokumenttyp)).thenReturn(
                new FormularTextbausteinDefaultService.DefaultsForDokumenttyp(List.of(baustein), List.of()));
    }

    private String abText(LocalDate von, LocalDate bis) {
        AusgangsGeschaeftsDokument ab = dokument(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, von, bis);
        when(dokumentRepository.findById(7L)).thenReturn(Optional.of(ab));
        vorlageMitBaustein("Auftragsbestätigung");
        abVersand.materialisiereStandardtexte(7L);
        return ab.getPositionenJson();
    }

    private RechnungDto mahnung(AusgangsGeschaeftsDokument rechnung) {
        ProjektGeschaeftsdokument offen = new ProjektGeschaeftsdokument();
        offen.setId(23L);
        offen.setDokumentid("DOK-7");
        offen.setGeschaeftsdokumentart("Rechnung");
        offen.setBruttoBetrag(BigDecimal.TEN);
        offen.setFaelligkeitsdatum(LocalDate.of(2026, 12, 1));
        offen.setProjekt(new Projekt());
        when(dokumentRepository.findByDokumentNummer("DOK-7")).thenReturn(Optional.ofNullable(rechnung));
        vorlageMitBaustein("1. Mahnung");
        when(rechnungPdfService.generatePdfBytes(any())).thenReturn(new byte[] { 1 });
        mahnungPdf.pdf(mahnungPdf.entwurf(MahnungAngaben.fuer(offen, Mahnstufe.ERSTE_MAHNUNG,
                new Firmeninformation(), LocalDate.of(2026, 12, 20))));
        ArgumentCaptor<RechnungDto> pdf = ArgumentCaptor.forClass(RechnungDto.class);
        verify(rechnungPdfService).generatePdfBytes(pdf.capture());
        return pdf.getValue();
    }

    @Test
    @DisplayName("Auftragsbestätigung: Zeitraum steht im Textbaustein")
    void auftragsbestaetigungMitZeitraum() {
        assertThat(abText(VON, BIS)).contains("Ausgeführt: [01.12.2026 bis 15.12.2026]").doesNotContain("{{");
    }

    @Test
    @DisplayName("Auftragsbestätigung ohne Leistungsdatum: leer statt Platzhalter")
    void auftragsbestaetigungOhne() {
        assertThat(abText(null, null)).contains("Ausgeführt: []").doesNotContain("{{");
    }

    @Test
    @DisplayName("Mahnung nennt das Leistungsdatum der angemahnten Rechnung")
    void mahnung() {
        RechnungDto pdf = mahnung(dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, BIS, null));
        assertThat(pdf.contentBlocks().get(0).text()).isEqualTo("<p>Ausgeführt: [15.12.2026]</p>");
        assertThat(pdf.kopfdaten().leistung()).isEqualTo(new Leistungszeitraum(BIS, null));
    }

    @Test
    @DisplayName("Mahnung zu einer Altrechnung ohne Ausgangsdokument: leer statt Platzhalter")
    void mahnungZurAltrechnung() {
        RechnungDto pdf = mahnung(null);
        assertThat(pdf.contentBlocks().get(0).text()).isEqualTo("<p>Ausgeführt: []</p>");
        assertThat(pdf.kopfdaten().leistung()).isEqualTo(Leistungszeitraum.LEER);
    }

    @Test
    @DisplayName("Gedruckte Mahnung ohne Briefvorlage: Leistungsdatum der Rechnung, ohne Eintrag gar keine Zeile")
    void gedruckteMahnungOhneVorlage() throws Exception {
        assertThat(gedruckt(mahnung(dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, BIS, null))))
                .contains("Leistungsdatum: 15.12.2026");
        clearInvocations(rechnungPdfService);
        assertThat(gedruckt(mahnung(dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, null))))
                .contains("Datum:").doesNotContain("Leistungsdatum");
    }

    @Test
    @DisplayName("Die angemahnte Rechnung wird je Mahnung nur einmal geladen")
    void rechnungNurEinmalLaden() {
        mahnung(dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, BIS, null));
        verify(dokumentRepository, times(1)).findByDokumentNummer("DOK-7");
    }

    private static String gedruckt(RechnungDto dto) throws Exception {
        try (PDDocument pdf = Loader.loadPDF(new RechnungPdfService().generatePdfBytes(dto))) {
            return new PDFTextStripper().getText(pdf);
        }
    }
}
