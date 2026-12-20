package org.example.kalkulationsprogramm.service.preisuebernahme;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Liest den TypeCode, den eine gespeicherte E-Rechnung selbst ausweist. Dummy-Dateien im Temp-Ordner. */
@ExtendWith(MockitoExtension.class)
class AusgewiesenerBelegTypTest {

    @Mock private LieferantDokumentDateiService dateien;
    @Mock private ZugferdExtractorService zugferd;
    @TempDir Path ordner;

    private AusgewiesenerBelegTyp leser;
    private LieferantDokument dokument;

    @BeforeEach
    void setUp() {
        leser = new AusgewiesenerBelegTyp(dateien, zugferd);
        dokument = new LieferantDokument();
        dokument.setId(1L);
        dokument.setOriginalDateiname("beleg.pdf");
        lenient().when(dateien.liegtInAblage(any())).thenReturn(true);
    }

    private Path xml(String typeCode) throws IOException {
        Path datei = ordner.resolve("e-rechnung.xml");
        Files.writeString(datei, "<?xml version=\"1.0\" encoding=\"UTF-8\"?><rsm:CrossIndustryInvoice "
                + "xmlns:rsm=\"urn:rsm\" xmlns:ram=\"urn:ram\"><rsm:ExchangedDocument><ram:ID>RE-1</ram:ID>"
                + "<ram:TypeCode>" + typeCode + "</ram:TypeCode></rsm:ExchangedDocument>"
                + "<ram:ApplicableTradeTax><ram:TypeCode>VAT</ram:TypeCode></ram:ApplicableTradeTax>"
                + "</rsm:CrossIndustryInvoice>", StandardCharsets.UTF_8);
        return datei;
    }

    @Test
    @DisplayName("Original-XML mit TypeCode 380 → Rechnung; 270 → Lieferschein")
    void ausOriginalXml() throws IOException {
        when(dateien.findeOriginalXml(dokument)).thenReturn(Optional.of(xml("380")));
        assertThat(leser.lese(dokument)).contains(LieferantDokumentTyp.RECHNUNG);

        when(dateien.findeOriginalXml(dokument)).thenReturn(Optional.of(xml("270")));
        assertThat(leser.lese(dokument)).contains(LieferantDokumentTyp.LIEFERSCHEIN);
    }

    private Path ubl(String wurzel, String typeCode) throws IOException {
        Path datei = ordner.resolve("xrechnung-ubl.xml");
        Files.writeString(datei, "<?xml version=\"1.0\" encoding=\"UTF-8\"?><" + wurzel
                + " xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:" + wurzel + "-2\" "
                + "xmlns:cbc=\"urn:cbc\" xmlns:cac=\"urn:cac\"><cbc:ID>RE-1</cbc:ID>"
                + "<cbc:IssueDate>2026-12-01</cbc:IssueDate>"
                + "<cbc:" + wurzel + "TypeCode>" + typeCode + "</cbc:" + wurzel + "TypeCode>"
                + "<cac:AdditionalDocumentReference><cbc:DocumentTypeCode>130</cbc:DocumentTypeCode>"
                + "</cac:AdditionalDocumentReference></" + wurzel + ">", StandardCharsets.UTF_8);
        return datei;
    }

    @Test
    @DisplayName("XRechnung-UBL: InvoiceTypeCode 380 → Rechnung, CreditNoteTypeCode 381 → Gutschrift")
    void ausUblXml() throws IOException {
        when(dateien.findeOriginalXml(dokument)).thenReturn(Optional.of(ubl("Invoice", "380")));
        assertThat(leser.lese(dokument)).contains(LieferantDokumentTyp.RECHNUNG);

        when(dateien.findeOriginalXml(dokument)).thenReturn(Optional.of(ubl("CreditNote", "381")));
        assertThat(leser.lese(dokument)).contains(LieferantDokumentTyp.GUTSCHRIFT);
    }

    @Test
    @DisplayName("UBL ohne InvoiceTypeCode: DocumentTypeCode einer Anlage zählt nicht → leer")
    void ublOhneTypeCode() throws IOException {
        Path datei = Files.writeString(ordner.resolve("ohne.xml"), "<Invoice xmlns:cbc=\"urn:cbc\" "
                + "xmlns:cac=\"urn:cac\"><cac:AdditionalDocumentReference><cbc:DocumentTypeCode>380"
                + "</cbc:DocumentTypeCode></cac:AdditionalDocumentReference></Invoice>", StandardCharsets.UTF_8);
        when(dateien.findeOriginalXml(dokument)).thenReturn(Optional.of(datei));
        assertThat(leser.lese(dokument)).isEmpty();
    }

    @Test
    @DisplayName("ZUGFeRD-PDF: TypeCode aus der eingebetteten XML (310 → Angebot)")
    void ausZugferdPdf() throws IOException {
        Path pdf = Files.writeString(ordner.resolve("beleg.pdf"), "%PDF-1.7");
        when(dateien.findeOriginalXml(dokument)).thenReturn(Optional.empty());
        when(dateien.findeDatei(dokument)).thenReturn(Optional.of(pdf));
        ZugferdDaten daten = new ZugferdDaten();
        daten.setTypeCode("310");
        when(zugferd.extract(anyString(), anyString())).thenReturn(daten);

        assertThat(leser.lese(dokument)).contains(LieferantDokumentTyp.ANGEBOT);
    }

    @Test
    @DisplayName("Ohne TypeCode in der Datei (nur aus dem Dateinamen geraten) → leer")
    void ohneTypeCode() throws IOException {
        Path pdf = Files.writeString(ordner.resolve("beleg.pdf"), "%PDF-1.7");
        when(dateien.findeOriginalXml(dokument)).thenReturn(Optional.empty());
        when(dateien.findeDatei(dokument)).thenReturn(Optional.of(pdf));
        ZugferdDaten daten = new ZugferdDaten();
        daten.setGeschaeftsdokumentart("Rechnung");
        when(zugferd.extract(anyString(), anyString())).thenReturn(daten);

        assertThat(leser.lese(dokument)).isEmpty();
    }

    @Test
    @DisplayName("Datei fehlt, liegt außerhalb der Ablage oder ist unlesbar → leer, ohne Ausnahme")
    void dateiFehltOderUnsicher() throws IOException {
        when(dateien.findeOriginalXml(dokument)).thenReturn(Optional.empty());
        when(dateien.findeDatei(dokument)).thenReturn(Optional.empty());
        assertThat(leser.lese(dokument)).isEmpty();

        when(dateien.findeOriginalXml(dokument)).thenReturn(Optional.of(xml("380")));
        when(dateien.liegtInAblage(any())).thenReturn(false);
        assertThat(leser.lese(dokument)).isEmpty();

        when(dateien.liegtInAblage(any())).thenReturn(true);
        when(dateien.findeOriginalXml(dokument)).thenReturn(Optional.of(ordner.resolve("gibt-es-nicht.xml")));
        assertThat(leser.lese(dokument)).isEmpty();
        verify(zugferd, never()).extract(anyString(), anyString());
    }
}
