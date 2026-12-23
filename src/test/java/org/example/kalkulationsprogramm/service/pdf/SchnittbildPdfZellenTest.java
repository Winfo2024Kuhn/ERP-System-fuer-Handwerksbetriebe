package org.example.kalkulationsprogramm.service.pdf;

import org.example.kalkulationsprogramm.domain.Schnittbilder;
import org.example.kalkulationsprogramm.repository.SchnittbilderRepository;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Paragraph;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.springframework.core.io.ByteArrayResource;

import java.awt.Color;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Zelle „Form“ in Bestell-PDF und Stückliste: Symbol, Ersatztext und Zwischenspeicher. */
@ExtendWith(MockitoExtension.class)
class SchnittbildPdfZellenTest {

    private static final Font SCHRIFT = PdfBerichtBausteine.schrift(8, Font.NORMAL, Color.BLACK);
    private static final Color GRAU = new Color(245, 245, 245);

    @Mock
    private SchnittbilderRepository schnittbilderRepository;
    @Mock
    private DateiSpeicherService dateiSpeicherService;
    @InjectMocks
    private SchnittbildPdfZellen zellen;

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void ohneFormBleibtDieZelleLeerUndNichtsWirdGeladen(String form) {
        PdfPCell zelle = zellen.zelle(form, SCHRIFT, GRAU);

        assertThat(zelle.getPhrase().getContent()).isEmpty();
        assertThat(zelle.getBackgroundColor()).isEqualTo(GRAU);
        verifyNoInteractions(schnittbilderRepository, dateiSpeicherService);
    }

    @Test
    void mitBildStehtDasSymbolMittigUeberDerForm() {
        hinterlegt("C1", "c1.png");
        when(dateiSpeicherService.ladeBildAlsResource("c1.png")).thenReturn(bild());

        PdfPCell zelle = zellen.zelle("C1", SCHRIFT, GRAU);

        List<Element> inhalt = zelle.getCompositeElements();
        assertThat(inhalt).hasSize(2);
        // OpenPDF legt ein Bild in einer Zelle in eine eigene kleine Tabelle, so breit wie das Bild
        PdfPTable symbol = (PdfPTable) inhalt.get(0);
        assertThat(symbol.getHorizontalAlignment()).isEqualTo(Element.ALIGN_CENTER);
        assertThat(symbol.getTotalWidth()).isEqualTo(26f);
        assertThat(((Paragraph) inhalt.get(1)).getContent()).isEqualTo("Form C1");
        assertThat(zelle.getBackgroundColor()).isEqualTo(GRAU);
    }

    @ParameterizedTest
    @CsvSource({
            "c1.png,                                   c1.png",
            "/api/images/c1.png,                       c1.png",
            "https://example.com/bilder/c1.png?v=3,    c1.png",
            "/api/images/c1.png?pfad=/x/y.png,         c1.png"
    })
    void dateinameKommtAusDerAdresseOhneOrdnerUndAnhang(String adresse, String dateiname) {
        hinterlegt("C1", adresse);
        when(dateiSpeicherService.ladeBildAlsResource(dateiname)).thenReturn(bild());

        assertThat(zellen.zelle("C1", SCHRIFT, GRAU).getCompositeElements()).hasSize(2);
    }

    @Test
    void unbekannteFormZeigtNurDenText() {
        assertNurText("Z9");
        verifyNoInteractions(dateiSpeicherService);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {" ", "?v=1", "/api/images/"})
    void ohneDateinameZeigtNurDenText(String adresse) {
        hinterlegt("C1", adresse);

        assertNurText("C1");
        verifyNoInteractions(dateiSpeicherService);
    }

    @Test
    void unlesbareBilddateiZeigtNurDenText() {
        hinterlegt("C1", "c1.png");
        when(dateiSpeicherService.ladeBildAlsResource("c1.png")).thenReturn(new ByteArrayResource(new byte[]{1, 2, 3}));

        assertNurText("C1");
    }

    @Test
    void bildWirdNurEinmalGeladen() {
        hinterlegt("C1", "c1.png");
        when(dateiSpeicherService.ladeBildAlsResource("c1.png")).thenReturn(bild());

        zellen.zelle("C1", SCHRIFT, GRAU);
        PdfPCell zweite = zellen.zelle("C1", SCHRIFT, Color.WHITE);

        assertThat(zweite.getCompositeElements()).hasSize(2);
        verify(schnittbilderRepository, times(1)).findByForm("C1");
        verify(dateiSpeicherService, times(1)).ladeBildAlsResource("c1.png");
    }

    @Test
    void auchEinFehlendesBildWirdNurEinmalGesucht() {
        hinterlegt("C1", "weg.png");
        when(dateiSpeicherService.ladeBildAlsResource("weg.png")).thenThrow(new RuntimeException("Datei nicht gefunden"));

        assertNurText("C1");
        assertNurText("C1");

        verify(schnittbilderRepository, times(1)).findByForm("C1");
        verify(dateiSpeicherService, times(1)).ladeBildAlsResource("weg.png");
    }

    private void assertNurText(String form) {
        PdfPCell zelle = zellen.zelle(form, SCHRIFT, GRAU);
        assertThat(zelle.getCompositeElements()).isNull();
        assertThat(zelle.getPhrase().getContent()).isEqualTo("Form " + form);
        assertThat(zelle.getBackgroundColor()).isEqualTo(GRAU);
    }

    private void hinterlegt(String form, String adresse) {
        Schnittbilder schnittbild = new Schnittbilder();
        schnittbild.setForm(form);
        schnittbild.setBildUrlSchnittbild(adresse);
        when(schnittbilderRepository.findByForm(form)).thenReturn(schnittbild);
    }

    private static ByteArrayResource bild() {
        return new ByteArrayResource(PdfDesignPruefung.testBild());
    }
}
