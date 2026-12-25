package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.Bestellung.BelegZuordnungDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.beleg.BelegkostenZuordnung;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Anmeldung, CSRF, Rechte und Eingaben bei „Belegkosten zuordnen“. */
@WebMvcTest(controllers = BelegkostenController.class)
@Import({ SecurityConfig.class, BelegkostenSecurityTest.EchteFilterBeans.class })
class BelegkostenSecurityTest {

    private static final String BASIS = "/api/bestellungen-uebersicht";
    private static final String OFFENE = BASIS + "/belege-offen";
    private static final String ZUORDNEN = BASIS + "/beleg-zuordnen";

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;

    @MockitoBean private BelegkostenZuordnung belegkosten;
    @MockitoBean private BelegZugriff belegZugriff;
    @MockitoBean private LieferantDokumentZuordnungService zuordnungService;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private FrontendUserProfileRepository frontendUserProfileRepository;

    @ParameterizedTest
    @ValueSource(strings = { "/belege-offen", "/belegdaten/5", "/beleg-zuordnungen/5" })
    void ohneAnmeldung401(String pfad) throws Exception {
        mockMvc.perform(get(BASIS + pfad)).andExpect(status().isUnauthorized());
        verifyNoInteractions(belegkosten);
    }

    @Test
    void zuordnenOhneAnmeldung401() throws Exception {
        mockMvc.perform(post(ZUORDNEN).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(belegkosten);
    }

    @Test
    @WithMockUser
    void zuordnenOhneCsrf403() throws Exception {
        berechtigt(true, true);
        mockMvc.perform(post(ZUORDNEN).contentType(MediaType.APPLICATION_JSON).content("{\"belegId\":5}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(belegkosten);
    }

    @ParameterizedTest
    @ValueSource(strings = { "/belege-offen", "/belegdaten/5", "/beleg-zuordnungen/5" })
    @WithMockUser
    void ohneBelegrecht403(String pfad) throws Exception {
        berechtigt(false, false);
        mockMvc.perform(get(BASIS + pfad)).andExpect(status().isForbidden());
        verifyNoInteractions(belegkosten);
    }

    @Test
    @WithMockUser
    void nurLesen_darfNichtZuordnen() throws Exception {
        berechtigt(true, false);
        mockMvc.perform(post(ZUORDNEN).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"belegId\":5}")).andExpect(status().isForbidden());
        verifyNoInteractions(belegkosten);
    }

    @Test
    @WithMockUser
    void offeneBelege_seiteMitVorschlag_undStandardwerte() throws Exception {
        berechtigt(true, false);
        BelegZuordnungDto zeile = new BelegZuordnungDto();
        zeile.id = 5L;
        zeile.vorschlagKostenstelle = BelegDto.VorschlagDto.builder().id(3L).bezeichnung("Fuhrpark").quelle("KI")
                .begruendung("Tankquittung").build();
        given(belegkosten.offene(0, 20, null)).willReturn(new Seite<>(List.of(zeile), 41, 0, 20));

        mockMvc.perform(get(OFFENE)).andExpect(status().isOk())
                .andExpect(jsonPath("$.gesamt").value(41))
                .andExpect(jsonPath("$.seite").value(0))
                .andExpect(jsonPath("$.seitenGroesse").value(20))
                .andExpect(jsonPath("$.eintraege[0].id").value(5))
                .andExpect(jsonPath("$.eintraege[0].vorschlagKostenstelle.id").value(3))
                .andExpect(jsonPath("$.eintraege[0].vorschlagKostenstelle.quelle").value("KI"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "' OR 1=1 --", "<script>alert(1)</script>", "100%_\\" })
    @WithMockUser
    void sucheWirdNurDurchgereicht(String suche) throws Exception {
        berechtigt(true, false);
        given(belegkosten.offene(anyInt(), anyInt(), any())).willReturn(new Seite<>(List.of(), 0, 0, 20));

        mockMvc.perform(get(OFFENE).param("suche", suche)).andExpect(status().isOk());

        verify(belegkosten).offene(0, 20, suche);
    }

    @Test
    @WithMockUser
    void ungueltigeWerte400_unbekannterBeleg404() throws Exception {
        berechtigt(true, true);
        given(belegkosten.daten(999L)).willReturn(Optional.empty());
        given(belegkosten.ordneZu(anyLong(), any(), any()))
                .willThrow(new IllegalArgumentException("Beleg nicht gefunden"));

        mockMvc.perform(get(OFFENE).param("seite", "abc")).andExpect(status().isBadRequest());
        mockMvc.perform(get(BASIS + "/belegdaten/abc")).andExpect(status().isBadRequest());
        mockMvc.perform(get(BASIS + "/belegdaten/999")).andExpect(status().isNotFound());
        mockMvc.perform(post(ZUORDNEN).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("Beleg-ID fehlt"));
        mockMvc.perform(post(ZUORDNEN).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"belegId\":999}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Beleg nicht gefunden"));
        verify(belegkosten).ordneZu(eq(999L), any(), any());
    }

    @Test
    @WithMockUser
    void belegInzwischenGeaendert_409MitMeldung() throws Exception {
        berechtigt(true, true);
        given(belegkosten.ordneZu(anyLong(), any(), any())).willThrow(new ResponseStatusException(HttpStatus.CONFLICT,
                "Dieser Beleg wurde storniert und trägt keine Kosten mehr."));

        mockMvc.perform(post(ZUORDNEN).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"belegId\":7}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Dieser Beleg wurde storniert und trägt keine Kosten mehr."));
    }

    private void berechtigt(boolean sehen, boolean scannen) {
        Mitarbeiter max = new Mitarbeiter();
        given(belegZugriff.aufrufer(any(), any())).willReturn(max);
        given(belegZugriff.darfSehen(max)).willReturn(sehen);
        given(belegZugriff.darfScannen(max)).willReturn(scannen);
    }
}
