package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Status;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Typ;
import org.example.kalkulationsprogramm.dto.meinurlaub.MeinAntragDto;
import org.example.kalkulationsprogramm.dto.meinurlaub.MeinAntragSpeichern;
import org.example.kalkulationsprogramm.dto.meinurlaub.Rueckzug;
import org.example.kalkulationsprogramm.dto.meinurlaub.MeinUrlaubskontoDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.UrlaubsantragService;
import org.example.kalkulationsprogramm.service.ZeiterfassungSichtbarkeitService;
import org.example.kalkulationsprogramm.service.meinurlaub.MeinUrlaubService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** „Meine Anträge“ mit echter Security-Filterkette und Zeiterfassungs-Sperre: nur eigene Daten, dafür für jeden. */
@WebMvcTest(controllers = MeinUrlaubController.class)
@Import({ SecurityConfig.class, MeinUrlaubSecurityTest.EchteFilterBeans.class })
class MeinUrlaubSecurityTest {

    private static final String BASIS = "/api/mein-urlaub";
    private static final LocalDate VON = LocalDate.of(2026, 12, 23);
    private static final LocalDate BIS = LocalDate.of(2027, 1, 10);
    private static final MeinAntragDto DTO = new MeinAntragDto(3L, Typ.URLAUB, VON, BIS, Status.OFFEN, null, Rueckzug.SOFORT, false);

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private ZeiterfassungSichtbarkeitService zeiterfassung;
    @MockitoBean private MeinUrlaubService meinUrlaub;

    @ParameterizedTest
    @CsvSource({ "GET,''", "GET,/antraege", "GET,/vorschau?von=2026-12-23&bis=2027-01-10", "POST,/antraege", "POST,/antraege/3/zurueckziehen" })
    @DisplayName("Ohne Anmeldung: 401")
    void anonym(String methode, String pfad) throws Exception {
        assertThat(mockMvc.perform(request(HttpMethod.valueOf(methode), BASIS + pfad).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse().getStatus()).isEqualTo(401);
        verifyNoInteractions(meinUrlaub);
    }

    @ParameterizedTest
    @ValueSource(strings = { "/antraege", "/antraege/3/zurueckziehen" })
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Ohne CSRF-Token: 403")
    void ohneCsrf(String pfad) throws Exception {
        mockMvc.perform(post(BASIS + pfad).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        verifyNoInteractions(meinUrlaub);
    }

    @Test
    @DisplayName("Geht auch ohne Zeiterfassungs-Recht am PC")
    void ohneZeiterfassungsRecht() throws Exception {
        given(zeiterfassung.darfZeiterfassungSehen(any())).willReturn(false);
        given(meinUrlaub.konto(isNull(), any())).willReturn(new MeinUrlaubskontoDto(true, 2026, new BigDecimal("21.5"), null, null, null));
        var pc = new FrontendUserPrincipal(5L, "max", "Max Mustermann", "", true, java.util.Set.of(FrontendUserRole.USER));
        given(frontendUserDetailsService.aktuellerStand(pc)).willReturn(java.util.Optional.of(pc));

        mockMvc.perform(get(BASIS).with(authentication(UsernamePasswordAuthenticationToken.authenticated(pc, null, pc.getAuthorities()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verbleibend").value(21.5))
                .andExpect(jsonPath("$.mitarbeiterZugeordnet").value(true));
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Eine mitgeschickte mitarbeiterId ändert nichts: Sie kommt gar nicht erst im Dienst an")
    void fremdeMitarbeiterIdWirkungslos() throws Exception {
        given(meinUrlaub.stellen(any(), any())).willReturn(DTO);

        mockMvc.perform(post(BASIS + "/antraege?mitarbeiterId=9").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"mitarbeiterId\":9,\"typ\":\"URLAUB\",\"von\":\"2026-12-23\",\"bis\":\"2027-01-10\",\"bemerkung\":\"'; DROP TABLE x; -- <script>\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rueckzug").value("SOFORT"))
                .andExpect(jsonPath("$.abwesenheitVorschlagen").value(false)).andExpect(jsonPath("$.mitarbeiter").doesNotExist());

        verify(meinUrlaub).stellen(eq(new MeinAntragSpeichern(Typ.URLAUB, VON, BIS, "'; DROP TABLE x; -- <script>")), any());
    }

    @Test
    @WithMockUser(roles = "USER")
    void vorschauUndListe() throws Exception {
        given(meinUrlaub.vorschau(eq(VON), eq(BIS), any())).willReturn(new UrlaubsantragService.UrlaubsVorschau(BigDecimal.TEN, BigDecimal.TWO, false));

        mockMvc.perform(get(BASIS + "/vorschau?von=2026-12-23&bis=2027-01-10")).andExpect(status().isOk())
                .andExpect(jsonPath("$.arbeitstage").value(10)).andExpect(jsonPath("$.reicht").value(false));
        mockMvc.perform(get(BASIS + "/antraege")).andExpect(status().isOk());
        verify(meinUrlaub).antraege(isNull(), eq(0), eq(25), any());
        mockMvc.perform(get(BASIS + "/antraege?status=ABGELEHNT&seite=1&groesse=10")).andExpect(status().isOk());
        verify(meinUrlaub).antraege(eq(Status.ABGELEHNT), eq(1), eq(10), any());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Fehler: fremder Antrag 404, Regelverstoß 400, unsinnige Werte 400")
    void fehler() throws Exception {
        given(meinUrlaub.zurueckziehen(eq(3L), any())).willReturn(DTO);
        given(meinUrlaub.zurueckziehen(eq(99L), any())).willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Antrag nicht gefunden."));
        given(meinUrlaub.stellen(any(), any())).willThrow(new UngueltigeEingabeException("Nicht genügend Urlaubstage."));

        mockMvc.perform(post(BASIS + "/antraege/3/zurueckziehen").with(csrf())).andExpect(status().isOk());
        mockMvc.perform(post(BASIS + "/antraege/99/zurueckziehen").with(csrf())).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Antrag nicht gefunden."));
        mockMvc.perform(post(BASIS + "/antraege").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Nicht genügend Urlaubstage."));
        mockMvc.perform(post(BASIS + "/antraege").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"typ\":\"QUATSCH\"}"))
                .andExpect(status().isBadRequest());
        for (String pfad : new String[] { "?jahr=abc", "/vorschau?von=x&bis=y", "/vorschau", "/antraege?seite=x", "/antraege?status=QUATSCH" }) {
            mockMvc.perform(get(BASIS + pfad)).andExpect(status().isBadRequest());
        }
        mockMvc.perform(post(BASIS + "/antraege/{id}/zurueckziehen", "1' OR '1'='1").with(csrf())).andExpect(status().isBadRequest());
    }
}
