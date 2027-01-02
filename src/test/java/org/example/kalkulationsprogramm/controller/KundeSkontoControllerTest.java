package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenSkontoRegel;
import org.example.kalkulationsprogramm.domain.SkontoModus;
import org.example.kalkulationsprogramm.dto.Kunde.KundeDuplikatResponseDto;
import org.example.kalkulationsprogramm.mapper.KundeMapper;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.KundeNotizRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.service.KundeDatenschutzService;
import org.example.kalkulationsprogramm.service.KundeDuplikatService;
import org.example.kalkulationsprogramm.service.KundenDetailService;
import org.example.kalkulationsprogramm.service.KundennummerService;
import org.example.kalkulationsprogramm.service.skonto.SkontoVorgaben;
import org.example.kalkulationsprogramm.service.skonto.SkontoZusagen;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Skonto beim Anlegen und Ändern eines Kunden, mit echter Sperre je nach Einstellung. */
@WebMvcTest(KundeController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ SkontoVorgaben.class, KundeMapper.class })
class KundeSkontoControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FirmeninformationRepository firmen;
    @MockitoBean private SkontoZusagen zusagen;
    @MockitoBean private KundeRepository kunden;
    @MockitoBean private KundenDetailService kundenDetailService;
    @MockitoBean private ApplicationEventPublisher eventPublisher;
    @MockitoBean private KundennummerService kundennummerService;
    @MockitoBean private KundeDuplikatService kundeDuplikatService;
    @MockitoBean private KundeNotizRepository kundeNotizRepository;
    @MockitoBean private KundeDatenschutzService kundeDatenschutzService;

    private final Firmeninformation firma = new Firmeninformation();
    private final Kunde kunde = new Kunde();

    @BeforeEach
    void setUp() {
        given(firmen.findFirmeninformation()).willReturn(Optional.of(firma));
        given(kundeDuplikatService.findeDuplikate(any(), any(), any(), any(), any(), any()))
                .willReturn(new KundeDuplikatResponseDto(List.of(), false));
        given(kunden.findByKundennummerIgnoreCase(any())).willReturn(Optional.empty());
        given(kunden.save(any(Kunde.class))).willAnswer(a -> a.getArgument(0));
        kunde.setId(12L);
        kunde.setKundennummer("K-12");
        kunde.setName("Max Mustermann");
        kunde.setSkontoRegel(KundenSkontoRegel.EIGENES);
        kunde.setSkontoProzent(new BigDecimal("3.00"));
        kunde.setSkontoTage(14);
        given(kunden.findById(12L)).willReturn(Optional.of(kunde));
    }

    private static String json(String skonto) {
        return "{\"kundennummer\":\"K-12\",\"name\":\"Max Mustermann\"" + skonto + "}";
    }

    private ResultActions aendere(String skonto) throws Exception {
        return mockMvc.perform(put("/api/kunden/12").contentType(MediaType.APPLICATION_JSON).content(json(skonto)));
    }

    private ResultActions lege(String skonto) throws Exception {
        return mockMvc.perform(post("/api/kunden").contentType(MediaType.APPLICATION_JSON).content(json(skonto)));
    }

    @Test
    void jeKundeLaesstSichEigenesSkontoAnlegenUndAbschalten() throws Exception {
        firma.setSkontoModus(SkontoModus.JE_KUNDE);

        lege(",\"skontoRegel\":\"EIGENES\",\"skontoProzent\":2.5,\"skontoTage\":8").andExpect(status().isCreated())
                .andExpect(jsonPath("$.skontoRegel").value("EIGENES"))
                .andExpect(jsonPath("$.skontoProzent").value(2.5))
                .andExpect(jsonPath("$.skontoTage").value(8));
        aendere(",\"skontoRegel\":\"KEIN\",\"skontoProzent\":3,\"skontoTage\":14").andExpect(status().isOk())
                .andExpect(jsonPath("$.skontoRegel").value("KEIN"));
        assertThat(kunde.getSkontoProzent()).isNull();
        assertThat(kunde.getSkontoTage()).isNull();
    }

    @ParameterizedTest
    @EnumSource(SkontoModus.class)
    void ohneSkontoAenderungGehtSpeichernImmer(SkontoModus modus) throws Exception {
        firma.setSkontoModus(modus);

        aendere("").andExpect(status().isOk());
        aendere(",\"skontoRegel\":\"EIGENES\",\"skontoProzent\":3,\"skontoTage\":14").andExpect(status().isOk());
        lege("").andExpect(status().isCreated()).andExpect(jsonPath("$.skontoRegel").value("STANDARD"));
        lege(",\"skontoRegel\":\"STANDARD\",\"skontoProzent\":null,\"skontoTage\":null")
                .andExpect(status().isCreated());
        assertThat(kunde.getSkontoProzent()).isEqualByComparingTo("3");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "AUS | Skonto ist in den Einstellungen ausgeschaltet. Einschalten kann es nur ein Admin.",
            "FUER_ALLE | Das Skonto ist in den Einstellungen für alle Kunden festgelegt. Ändern kann es dort nur ein Admin." })
    void sonstIstDasSkontoDesKundenGesperrt(SkontoModus modus, String meldung) throws Exception {
        firma.setSkontoModus(modus);

        aendere(",\"skontoRegel\":\"KEIN\"").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(meldung));
        lege(",\"skontoRegel\":\"EIGENES\",\"skontoProzent\":2,\"skontoTage\":8").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(meldung));
        verify(kunden, never()).save(any(Kunde.class));
    }

    @Test
    void unvollstaendigesSkontoGibt400() throws Exception {
        firma.setSkontoModus(SkontoModus.JE_KUNDE);

        lege(",\"skontoRegel\":\"EIGENES\",\"skontoProzent\":2").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte beim Skonto Prozent und Tage eintragen."));
        lege(",\"skontoRegel\":\"<script>\"").andExpect(status().isBadRequest());
        verify(kunden, never()).save(any(Kunde.class));
    }
}
