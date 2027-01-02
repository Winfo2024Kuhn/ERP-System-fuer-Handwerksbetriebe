package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenSkontoRegel;
import org.example.kalkulationsprogramm.domain.SkontoModus;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.skonto.SkontoEingabe;
import org.example.kalkulationsprogramm.service.skonto.SkontoEinstellungService;
import org.example.kalkulationsprogramm.service.skonto.SkontoVorgaben;
import org.example.kalkulationsprogramm.service.skonto.SkontoZusagen;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Skonto-Vorgabe der Firma und was für einen Kunden gilt, mit echter Regel über nachgebauten Tabellen. */
@WebMvcTest(controllers = SkontoController.class)
@Import({ SecurityConfig.class, SkontoEinstellungService.class, SkontoVorgaben.class,
        SkontoControllerTest.EchteFilterBeans.class })
class SkontoControllerTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String JE_KUNDE = "{\"modus\":\"JE_KUNDE\",\"prozent\":2,\"tage\":10}";

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FirmeninformationRepository firmen;
    @MockitoBean private SkontoZusagen zusagen;
    @MockitoBean private KundeRepository kunden;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private MitarbeiterRepository mitarbeiterRepository;

    private final Firmeninformation firma = new Firmeninformation();

    @BeforeEach
    void setUp() {
        given(firmen.findFirmeninformation()).willReturn(Optional.of(firma));
        given(firmen.getOrCreate()).willReturn(firma);
        given(firmen.save(any())).willAnswer(a -> a.getArgument(0));
    }

    private ResultActions speichere(String json) throws Exception {
        return mockMvc.perform(put("/api/firma/skonto").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    @Test
    @WithMockUser(roles = "USER")
    void jederAngemeldeteLiest_ausgeliefertIstSkontoAus() throws Exception {
        mockMvc.perform(get("/api/firma/skonto")).andExpect(status().isOk())
                .andExpect(jsonPath("$.modus").value("AUS"))
                .andExpect(jsonPath("$.prozent").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.tage").value(Matchers.nullValue()));

        given(firmen.findFirmeninformation()).willReturn(Optional.empty());
        mockMvc.perform(get("/api/firma/skonto")).andExpect(jsonPath("$.modus").value("AUS"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminSpeichertUndBekommtDenStandZurueck() throws Exception {
        speichere(JE_KUNDE).andExpect(status().isOk())
                .andExpect(jsonPath("$.modus").value("JE_KUNDE"))
                .andExpect(jsonPath("$.prozent").value(2))
                .andExpect(jsonPath("$.tage").value(10));
        assertThat(firma.getSkontoModus()).isEqualTo(SkontoModus.JE_KUNDE);

        speichere("{\"modus\":\"AUS\",\"prozent\":2.5,\"tage\":14}").andExpect(status().isOk())
                .andExpect(jsonPath("$.modus").value("AUS"))
                .andExpect(jsonPath("$.prozent").value(2.5));
        speichere("{\"modus\":\"JE_KUNDE\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.prozent").value(Matchers.nullValue()));
        assertThat(firma.getSkontoProzent()).isNull();
    }

    @ParameterizedTest
    @WithMockUser(roles = "ADMIN")
    @CsvSource(quoteCharacter = '`', value = {
            "`{\"modus\":\"FUER_ALLE\"}`, UNVOLLSTAENDIG",
            "`{\"modus\":\"JE_KUNDE\",\"prozent\":2}`, UNVOLLSTAENDIG",
            "`{\"modus\":\"JE_KUNDE\",\"prozent\":0,\"tage\":10}`, PROZENT",
            "`{\"modus\":\"JE_KUNDE\",\"prozent\":20.01,\"tage\":10}`, PROZENT",
            "`{\"modus\":\"JE_KUNDE\",\"prozent\":2.555,\"tage\":10}`, PROZENT",
            "`{\"modus\":\"JE_KUNDE\",\"prozent\":1e999999,\"tage\":10}`, PROZENT",
            "`{\"modus\":\"AUS\",\"prozent\":2,\"tage\":366}`, TAGE",
            "`{\"modus\":\"AUS\",\"prozent\":2,\"tage\":-1}`, TAGE",
            "`{\"modus\":\"'; DROP TABLE kunde;--\"}`, MODUS", "`{}`, MODUS" })
    void ungueltigesGibt400UndSpeichertNichts(String json, String grund) throws Exception {
        String meldung = switch (grund) {
            case "UNVOLLSTAENDIG" -> SkontoEingabe.UNVOLLSTAENDIG;
            case "PROZENT" -> SkontoEingabe.PROZENT_UNGUELTIG;
            case "TAGE" -> SkontoEingabe.TAGE_UNGUELTIG;
            default -> "Bitte auswählen, für wen das Skonto gilt.";
        };
        speichere(json).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(meldung));
        verify(firmen, never()).save(any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void unlesbaresKommtNichtZurueck() throws Exception {
        speichere("{\"modus\":\"AUS\",\"prozent\":\"<script>alert(1)</script>\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Prozent oder Tage stimmen nicht. Prüf die Angaben."))
                .andExpect(content().string(Matchers.not(Matchers.containsString("script"))));
    }

    @Test
    @WithMockUser(roles = "USER")
    void nurAdminsAendernDieVorgabe() throws Exception {
        speichere(JE_KUNDE).andExpect(status().isForbidden());
        verify(firmen, never()).save(any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ohneCsrf403() throws Exception {
        mockMvc.perform(put("/api/firma/skonto").contentType(MediaType.APPLICATION_JSON).content(JE_KUNDE))
                .andExpect(status().isForbidden());
        verify(firmen, never()).save(any());
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        mockMvc.perform(get("/api/firma/skonto")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/kunden/5/skonto")).andExpect(status().isUnauthorized());
        speichere(JE_KUNDE).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void kundenSkontoNenntWerteUndHerkunft() throws Exception {
        Kunde kunde = new Kunde();
        kunde.setSkontoRegel(KundenSkontoRegel.EIGENES);
        kunde.setSkontoProzent(new BigDecimal("3.00"));
        kunde.setSkontoTage(14);
        given(kunden.findById(5L)).willReturn(Optional.of(kunde));
        firma.setSkontoModus(SkontoModus.JE_KUNDE);
        mockMvc.perform(get("/api/kunden/5/skonto")).andExpect(status().isOk())
                .andExpect(jsonPath("$.prozent").value(3))
                .andExpect(jsonPath("$.tage").value(14))
                .andExpect(jsonPath("$.herkunft").value("KUNDE"));

        firma.setSkontoModus(SkontoModus.AUS);
        mockMvc.perform(get("/api/kunden/5/skonto")).andExpect(status().isOk())
                .andExpect(jsonPath("$.prozent").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.herkunft").value("EINSTELLUNGEN"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void unbekannterKundeGibt404() throws Exception {
        given(kunden.findById(any())).willReturn(Optional.empty());
        mockMvc.perform(get("/api/kunden/" + Long.MAX_VALUE + "/skonto")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Kunde wurde nicht gefunden."));
    }

    @ParameterizedTest
    @WithMockUser(roles = "USER")
    @ValueSource(strings = { "0", "-1", "abc" })
    void ungueltigeKundenIdGibt400(String id) throws Exception {
        mockMvc.perform(get("/api/kunden/" + id + "/skonto")).andExpect(status().isBadRequest());
    }
}
