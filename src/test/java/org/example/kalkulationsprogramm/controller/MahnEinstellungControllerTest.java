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

import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.SkontoModus;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnEinstellungService;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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

/** Fristen der Mahnungen lesen und speichern, mit echter Prüfung über nachgebauter Tabelle. */
@WebMvcTest(controllers = MahnEinstellungController.class)
@Import({ SecurityConfig.class, MahnEinstellungService.class, MahnEinstellungControllerTest.EchteFilterBeans.class })
class MahnEinstellungControllerTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String PFAD = "/api/firma/mahnverfahren";
    private static final String MELDUNG = "Trag bei jedem Schritt 1 bis 365 Tage ein.";
    private static final String GUELTIG = json("3", "10", "14", "365");

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FirmeninformationRepository firmen;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private MitarbeiterRepository mitarbeiterRepository;

    private final Firmeninformation firma = new Firmeninformation();

    @BeforeEach
    void setUp() {
        given(firmen.findFirmeninformation()).willReturn(Optional.of(firma));
        given(firmen.getOrCreate()).willReturn(firma);
        given(firmen.save(any())).willAnswer(a -> a.getArgument(0));
    }

    private static String json(String bisErinnerung, String erinnerung, String erste, String zweite) {
        return "{\"aktiv\":true,\"tageBisZahlungserinnerung\":" + bisErinnerung + ",\"fristZahlungserinnerung\":"
                + erinnerung + ",\"fristErsteMahnung\":" + erste + ",\"fristZweiteMahnung\":" + zweite + "}";
    }

    private ResultActions speichere(String json) throws Exception {
        return mockMvc.perform(put(PFAD).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ausgeliefertIstAusMitSiebenTagen() throws Exception {
        String erwartet = "{\"aktiv\":false,\"tageBisZahlungserinnerung\":7,\"fristZahlungserinnerung\":7,"
                + "\"fristErsteMahnung\":7,\"fristZweiteMahnung\":7}";
        mockMvc.perform(get(PFAD)).andExpect(status().isOk()).andExpect(content().string(erwartet));

        given(firmen.findFirmeninformation()).willReturn(Optional.empty());
        mockMvc.perform(get(PFAD)).andExpect(status().isOk()).andExpect(content().string(erwartet));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminSpeichertJedeFristAmRichtigenSchreiben() throws Exception {
        speichere(GUELTIG).andExpect(status().isOk()).andExpect(content().string(GUELTIG));

        assertThat(firma.isMahnverfahrenAktiv()).isTrue();
        assertThat(firma.getTageBisZahlungserinnerung()).isEqualTo(3);
        assertThat(firma.mahnfristTage(Mahnstufe.ZAHLUNGSERINNERUNG)).isEqualTo(10);
        assertThat(firma.mahnfristTage(Mahnstufe.ERSTE_MAHNUNG)).isEqualTo(14);
        assertThat(firma.mahnfristTage(Mahnstufe.ZWEITE_MAHNUNG)).isEqualTo(365);
        mockMvc.perform(get(PFAD)).andExpect(content().string(GUELTIG));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void andereFirmenfelderBleiben() throws Exception {
        firma.setFirmenname("Musterbetrieb");
        firma.setIban("DE02120300000000202051");
        firma.setSkontoModus(SkontoModus.JE_KUNDE);
        firma.setSkontoTage(10);

        speichere(GUELTIG.replace("}", ",\"firmenname\":\"Fremd\"}")).andExpect(status().isOk());

        Firmeninformation erwartet = new Firmeninformation();
        erwartet.setFirmenname("Musterbetrieb");
        erwartet.setIban("DE02120300000000202051");
        erwartet.setSkontoModus(SkontoModus.JE_KUNDE);
        erwartet.setSkontoTage(10);
        assertThat(firma).usingRecursiveComparison().ignoringFields("mahnverfahrenAktiv", "tageBisZahlungserinnerung",
                "tageBisErsteMahnung", "tageBisZweiteMahnung", "mahnverfahrenNeuesZahlungszielTage")
                .isEqualTo(erwartet);
    }

    /** Jede der vier Zahlen wird geprüft. */
    @ParameterizedTest
    @WithMockUser(roles = "ADMIN")
    @ValueSource(strings = { "0", "-1", "366", "null", "7.5", "99999999999", "1e999999", "\"\"",
            "\"<script>alert(1)</script>\"", "\"'; DROP TABLE firmeninformation;--\"" })
    void ungueltigeTageGeben400UndSpeichernNichts(String wert) throws Exception {
        for (String json : new String[] { json(wert, "7", "7", "7"), json("7", wert, "7", "7"),
                json("7", "7", wert, "7"), json("7", "7", "7", wert) }) {
            speichere(json).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(MELDUNG))
                    .andExpect(content().string(Matchers.not(Matchers.containsString("<script>"))));
        }
        verify(firmen, never()).save(any());
    }

    @ParameterizedTest
    @WithMockUser(roles = "ADMIN")
    @ValueSource(strings = { "{}", "", "null", "[]", "{kaputt", "{\"aktiv\":\"<b>ja</b>\"}" })
    void leeresOderUnlesbaresGibt400OhneDenInhalt(String json) throws Exception {
        speichere(json).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(MELDUNG))
                .andExpect(content().string(Matchers.not(Matchers.containsString("<b>"))));
        verify(firmen, never()).save(any());
    }

    /** Fehlt der Schalter, würde das Mahnen sonst still ausgehen. */
    @Test
    @WithMockUser(roles = "ADMIN")
    void ohneSchalterGibt400() throws Exception {
        speichere(GUELTIG.replace("\"aktiv\":true,", "")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Wähl aus, ob automatisch gemahnt werden soll."));
        verify(firmen, never()).save(any());
    }

    @Test
    @WithMockUser(roles = "USER")
    void nurAdminsLesenUndAendern() throws Exception {
        mockMvc.perform(get(PFAD)).andExpect(status().isForbidden());
        speichere(GUELTIG).andExpect(status().isForbidden());
        verify(firmen, never()).save(any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ohneCsrf403() throws Exception {
        mockMvc.perform(put(PFAD).contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isForbidden());
        verify(firmen, never()).save(any());
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        mockMvc.perform(get(PFAD)).andExpect(status().isUnauthorized());
        speichere(GUELTIG).andExpect(status().isUnauthorized());
    }
}
