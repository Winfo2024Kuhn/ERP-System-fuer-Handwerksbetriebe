package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.controller.advice.RestExceptionHandler;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.DokumentAnalyseService;
import org.example.kalkulationsprogramm.service.LieferantDokumentService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien;
import org.example.kalkulationsprogramm.service.offeneposten.FreigegebeneRechnungSperre;
import org.example.kalkulationsprogramm.service.offeneposten.RechnungsGenehmigungRecht;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import tools.jackson.databind.json.JsonMapper;

/**
 * Die Sperre nach der Freigabe an allen Schreibwegen auf die Rechnungsdaten: speichern, neu auslesen,
 * Doppel löschen – mit der echten {@link FreigegebeneRechnungSperre}.
 */
class FreigegebeneRechnungSperreControllerTest {

    private static final String DOKUMENT = "/api/lieferant-dokumente/1";
    /** Der Bearbeiten-Dialog schickt immer alle Felder mit: Brutto, Zahlungsart, bezahlt. */
    private static final String DIALOG = """
            {"typ": "RECHNUNG", "geschaeftsdaten": {"dokumentNummer": "RE-1", "dokumentDatum": "2026-12-01",
             "liefertermin": null, "referenzNummer": null, "bestellnummer": null,
             "betragNetto": 100, "betragBrutto": %s, "mwstSatz": 0.19, "zahlungsangabenVollstaendig": true,
             "zahlungsziel": "2026-12-31", "nettoTage": 30, "skontoTage": 8, "skontoProzent": 2,
             "zahlungsart": %s, "bezahlt": %s, "bezahltAm": null, "mitSkonto": false,
             "tatsaechlichGezahlt": null}}
            """;

    private final LieferantDokumentRepository dokumentRepository = mock(LieferantDokumentRepository.class);
    private final LieferantGeschaeftsdokumentRepository gdRepository =
            mock(LieferantGeschaeftsdokumentRepository.class);
    private final DokumentAnalyseService analyse = mock(DokumentAnalyseService.class);
    private final RechnungsGenehmigungRecht recht = mock(RechnungsGenehmigungRecht.class);
    private final ERechnungBelegDateien belegDateien = mock(ERechnungBelegDateien.class);
    private MockMvc mockMvc;
    private LieferantDokument rechnung;

    @BeforeEach
    void setUp() {
        var zugriff = mock(LieferantDokumentZugriffService.class);
        when(zugriff.sichtbareTypen(any(), any()))
                .thenReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)));
        when(zugriff.beschraenkeDokument(any(), any())).thenAnswer(a -> Optional.ofNullable(a.getArgument(0)));
        var locks = mock(DatensatzLockService.class);
        when(locks.isHeldBy(any(), anyLong(), anyLong())).thenReturn(true);
        var dokumente = mock(LieferantDokumentService.class);
        when(dokumente.getDokumentById(1L)).thenReturn(new LieferantDokumentDto.Response());
        mockMvc = MockMvcBuilders.standaloneSetup(new LieferantDokumentController(dokumentRepository, gdRepository,
                dokumente, zugriff, analyse, null, null, mock(EmailAttachmentRepository.class), locks, null,
                new FreigegebeneRechnungSperre(recht), belegDateien))
                .setControllerAdvice(new RestExceptionHandler(null))
                .setMessageConverters(new JacksonJsonHttpMessageConverter(
                        JsonMapper.builderWithJackson2Defaults().build()))
                .build();
        rechnung = rechnung(1L, true);
    }

    private LieferantDokument rechnung(long id, boolean genehmigt) {
        var dokument = new LieferantDokument();
        dokument.setId(id);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        var gd = new LieferantGeschaeftsdokument();
        gd.setId(id);
        gd.setDokument(dokument);
        gd.setGenehmigt(genehmigt);
        gd.setDokumentNummer("RE-1");
        gd.setDokumentDatum(LocalDate.of(2026, 12, 1));
        gd.setBetragNetto(new BigDecimal("100.00"));
        gd.setBetragBrutto(new BigDecimal("119.00"));
        gd.setMwstSatz(new BigDecimal("0.1900"));
        gd.setZahlungsziel(LocalDate.of(2026, 12, 31));
        gd.setNettoTage(30);
        gd.setSkontoTage(8);
        gd.setSkontoProzent(new BigDecimal("2.00"));
        gd.setZahlungsart("SEPA_LASTSCHRIFT");
        dokument.setGeschaeftsdaten(gd);
        when(dokumentRepository.findById(id)).thenReturn(Optional.of(dokument));
        return dokument;
    }

    private ResultActions speichere(String json) throws Exception {
        var principal = new FrontendUserPrincipal(42L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.USER));
        return mockMvc.perform(put(DOKUMENT)
                .principal(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String dialog(String brutto, String zahlungsart, boolean bezahlt) {
        return DIALOG.formatted(brutto, zahlungsart, bezahlt);
    }

    private void istGesperrt(ResultActions antwort) throws Exception {
        antwort.andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(FreigegebeneRechnungSperre.GESPERRT));
        verify(gdRepository, never()).save(any());
        verify(dokumentRepository, never()).save(any());
        verifyNoInteractions(analyse);
    }

    @Test
    void unveraenderterVollPutOhneRechtBleibtSpeicherbar() throws Exception {
        speichere(dialog("119", "\"SEPA_LASTSCHRIFT\"", false)).andExpect(status().isOk());

        verify(gdRepository).save(rechnung.getGeschaeftsdaten());
    }

    @Test
    void nurBezahltUndZahlungsartOhneRechtErlaubt() throws Exception {
        speichere(dialog("119", "\"KREDITKARTE\"", true)).andExpect(status().isOk());

        assertThat(rechnung.getGeschaeftsdaten().getBezahlt()).isTrue();
        assertThat(rechnung.getGeschaeftsdaten().getZahlungsart()).isEqualTo("KREDITKARTE");
    }

    @Test
    void zahlungsartEinerOffenenRechnungOhneRecht403() throws Exception {
        istGesperrt(speichere(dialog("119", "null", false)));
    }

    @Test
    void betragOhneRecht403UndNichtsGespeichert() throws Exception {
        istGesperrt(speichere(dialog("1190.00", "\"SEPA_LASTSCHRIFT\"", false)));
    }

    @Test
    void belegtypOhneRecht403() throws Exception {
        istGesperrt(speichere("{\"typ\": \"SONSTIG\"}"));
    }

    @Test
    void mitRechtDarfDieFreigegebeneRechnungGeaendertUndNeuGelesenWerden() throws Exception {
        when(recht.darfGenehmigen(any(), any())).thenReturn(true);

        speichere(dialog("1190.00", "null", false)).andExpect(status().isOk());
        mockMvc.perform(post(DOKUMENT + "/reanalyze")).andExpect(status().isOk());
    }

    @Test
    void neuAuslesenOhneRecht403() throws Exception {
        istGesperrt(mockMvc.perform(post(DOKUMENT + "/reanalyze")));
    }

    @Test
    void sammelNeuAuslesenUeberspringtFreigegebene() throws Exception {
        var offen = rechnung(2L, false);
        when(dokumentRepository.findByLieferantIdOrderByUploadDatumDesc(7L)).thenReturn(List.of(rechnung, offen));

        mockMvc.perform(post("/api/lieferant-dokumente/lieferant/7/reanalyze")).andExpect(status().isOk())
                .andExpect(jsonPath("$.gesamt").value(2)).andExpect(jsonPath("$.uebersprungen").value(1));

        verify(analyse, never()).reanalysiereDokumentById(1L);
        verify(analyse).reanalysiereDokumentById(2L);
    }

    @Test
    void doppelLoeschenLaesstFreigegebeneStehen() throws Exception {
        var bleibt = rechnung(5L, false);
        var freigegeben = rechnung(6L, true);
        var offen = rechnung(7L, false);
        when(gdRepository.findAllDuplicates()).thenReturn(List.of(
                new Object[] { 5L, "RE-1", 7L, "Muster GmbH", "RECHNUNG" }, new Object[] { 6L, "RE-1", 7L, "Muster GmbH", "RECHNUNG" },
                new Object[] { 7L, "RE-1", 7L, "Muster GmbH", "RECHNUNG" }));

        mockMvc.perform(delete("/api/lieferant-dokumente/duplicates")).andExpect(status().isOk())
                .andExpect(jsonPath("$.geloescht").value(1)).andExpect(jsonPath("$.uebersprungen").value(1));

        verify(dokumentRepository, never()).delete(freigegeben);
        verify(dokumentRepository).delete(offen);
        verify(belegDateien).uebernimmVomDoppel(bleibt, offen);
        verify(belegDateien, never()).uebernimmVomDoppel(any(), same(freigegeben));
    }
}
