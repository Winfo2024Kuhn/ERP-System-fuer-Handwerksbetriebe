package org.example.kalkulationsprogramm.service.mahnwesen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.service.FormularTemplateService;
import org.example.kalkulationsprogramm.service.FormularTextbausteinDefaultService;
import org.example.kalkulationsprogramm.service.RechnungPdfService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Fallback-Kette der Briefvorlage: Inhaber weisen ihr Briefpapier meist nur der "Rechnung" zu. Ohne den
 * Rückfall käme das Mahn-PDF ohne Vor- und Nachtexte heraus, obwohl sie gepflegt sind.
 */
@ExtendWith(MockitoExtension.class)
class MahnungPdfBauTest
{
    @Mock AusgangsGeschaeftsDokumentRepository ausgangsGeschaeftsDokumentRepository;
    @Mock RechnungPdfService rechnungPdfService;
    @Mock FormularTemplateService formularTemplateService;
    @Mock FormularTextbausteinDefaultService formularTextbausteinDefaultService;
    @InjectMocks MahnungPdfBau pdfBau;

    @Test
    void ladeTemplateName_expliziteMahnstufenZuordnungWirdBevorzugt()
    {
        when(formularTemplateService.getPreferredTemplateForDokumenttyp("1. Mahnung", null))
                .thenReturn(Optional.of("Mahn-Vorlage"));

        assertThat(pdfBau.ladeTemplateName("1. Mahnung")).contains("Mahn-Vorlage");
    }

    @Test
    void ladeTemplateName_falltAufRechnungsvorlageZurueckWennMahnstufeNichtZugewiesen()
    {
        when(formularTemplateService.getPreferredTemplateForDokumenttyp("Zahlungserinnerung", null))
                .thenReturn(Optional.empty());
        when(formularTemplateService.getPreferredTemplateForDokumenttyp("Rechnung", null))
                .thenReturn(Optional.of("standard-briefpapier"));

        assertThat(pdfBau.ladeTemplateName("Zahlungserinnerung")).contains("standard-briefpapier");
    }

    @Test
    void ladeTemplateName_ohneJeglicheZuordnungLiefertEmpty()
    {
        when(formularTemplateService.getPreferredTemplateForDokumenttyp("2. Mahnung", null))
                .thenReturn(Optional.empty());
        when(formularTemplateService.getPreferredTemplateForDokumenttyp("Rechnung", null))
                .thenReturn(Optional.empty());

        assertThat(pdfBau.ladeTemplateName("2. Mahnung")).isEmpty();
    }

    private String schlusstext(boolean brief)
    {
        ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
        rechnung.setDokumentid("RE-2026/12/0001");
        rechnung.setBruttoBetrag(java.math.BigDecimal.TEN);
        rechnung.setFaelligkeitsdatum(LocalDate.of(2026, 12, 1));
        MahnungAngaben angaben = MahnungAngaben.fuer(rechnung, Mahnstufe.ZAHLUNGSERINNERUNG,
                new Firmeninformation(), LocalDate.of(2026, 12, 28));
        pdfBau.pdf(pdfBau.entwurf(brief ? angaben.alsBrief() : angaben));
        ArgumentCaptor<RechnungPdfService.RechnungDto> dto = ArgumentCaptor.forClass(RechnungPdfService.RechnungDto.class);
        verify(rechnungPdfService, atLeastOnce()).generatePdfBytes(dto.capture());
        return dto.getValue().contentBlocks().getLast().text();
    }

    @Test
    void briefSprichtNichtVonEinerEmail()
    {
        assertThat(schlusstext(true)).contains("betrachten Sie dieses Schreiben bitte").doesNotContain("E-Mail");
        // Der Wortlaut der E-Mail-Mahnung bleibt.
        assertThat(schlusstext(false)).contains("betrachten Sie diese E-Mail bitte");
    }
}
