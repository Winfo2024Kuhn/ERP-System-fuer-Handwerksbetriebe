package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.domain.Textbaustein;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.service.RechnungPdfService.ContentBlockDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.RechnungDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/** Skonto auf der automatischen Auftragsbestätigung: von selbst oder über den Platzhalter, nie doppelt (Issue #472). */
@ExtendWith(MockitoExtension.class)
class AutoAuftragsbestaetigungSkontoTest {

    private static final Skonto ZWEI_PROZENT = new Skonto(new BigDecimal("2"), 10);
    private static final String SATZ = "2 % Skonto bei Zahlung innerhalb von 10 Tagen nach Rechnungsdatum";

    @Mock
    private RechnungPdfService pdf;
    @Mock
    private AusgangsGeschaeftsDokumentRepository dokumente;
    @Mock
    private FormularTemplateService vorlagen;
    @Mock
    private FormularTextbausteinDefaultService standardtexte;
    @InjectMocks
    private AutoAuftragsbestaetigungVersandService service;

    private final AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();

    /** Setzt die Standardtexte ein wie nach der Annahme und gibt zurück, was ans PDF geht. */
    private RechnungDto gedruckt(Skonto skonto, String nachtext) {
        ab.setId(7L);
        ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        ab.setDokumentNummer("AB-2027-001");
        ab.uebernimmSkonto(skonto);
        ab.setPositionenJson("{\"blocks\":[{\"type\":\"SERVICE\",\"title\":\"Geländer\",\"quantity\":1,\"price\":100}]}");
        Textbaustein baustein = new Textbaustein();
        baustein.setId(1L);
        baustein.setHtml(nachtext);
        when(dokumente.findById(7L)).thenReturn(Optional.of(ab));
        when(vorlagen.getPreferredTemplateForDokumenttyp("Auftragsbestätigung", null))
                .thenReturn(Optional.of("briefpapier"));
        when(standardtexte.loadForDokumenttyp("briefpapier", "Auftragsbestätigung"))
                .thenReturn(new FormularTextbausteinDefaultService.DefaultsForDokumenttyp(List.of(), List.of(baustein)));
        when(pdf.generatePdfBytes(any())).thenReturn(new byte[] { 1 });

        service.materialisiereStandardtexte(7L);
        ReflectionTestUtils.invokeMethod(service, "generierePdfFuerAB", ab);

        ArgumentCaptor<RechnungDto> daten = ArgumentCaptor.forClass(RechnungDto.class);
        verify(pdf).generatePdfBytes(daten.capture());
        return daten.getValue();
    }

    private static List<String> texte(RechnungDto daten) {
        return daten.contentBlocks().stream().filter(b -> "TEXT".equals(b.type())).map(ContentBlockDto::text).toList();
    }

    @Test
    void ohnePlatzhalterDrucktDasPdfDenSatzSelbst() {
        RechnungDto daten = gedruckt(ZWEI_PROZENT, "<p>Mit freundlichen Grüßen</p>");

        assertThat(daten.kopfdaten().skonto()).isEqualTo(ZWEI_PROZENT);
        assertThat(daten.kopfdaten().skontoImText()).isFalse();
    }

    @Test
    void platzhalterBleibtGespeichertUndStehtAufgeloestImPdf() {
        RechnungDto daten = gedruckt(ZWEI_PROZENT, "<p>{{SKONTO}}</p>");

        assertThat(ab.getPositionenJson()).contains("{{SKONTO}}").doesNotContain(SATZ);
        assertThat(texte(daten)).containsExactly("<p>" + SATZ + "</p>");
        assertThat(daten.kopfdaten().skontoImText()).isTrue();
    }

    @Test
    void ohneSkontoBleibtVomPlatzhalterNichtsStehen() {
        assertThat(texte(gedruckt(Skonto.KEINES, "<p>{{SKONTO}}</p>"))).isEmpty();
    }
}
