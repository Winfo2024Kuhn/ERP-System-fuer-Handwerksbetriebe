package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.LohnabrechnungService;
import org.example.kalkulationsprogramm.service.lohn.KeinLohnVermerk;
import org.example.kalkulationsprogramm.service.lohn.LohnSammelAblage;
import org.example.kalkulationsprogramm.service.lohn.LohnSammelVorschlag;
import org.example.kalkulationsprogramm.service.lohn.LohnZugriff;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungBearbeiten;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungFassungen;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungNachtrag;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungVorschlag;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Lohnabrechnungen sind Lohndaten: ansehen dürfen sie nur Admins, die Geschäftsführung und Abteilungen mit
 * „Löhne sehen“ ({@link LohnZugriff}, hier echt), ändern nur Admins. Nur „Darf ich Lohn sehen?“ beantwortet der Server jedem Angemeldeten.
 */
@WebMvcTest({LohnabrechnungController.class, LohnSammelController.class})
@Import({SecurityConfig.class, LohnZugriff.class, LohnabrechnungSecurityTest.Filters.class})
class LohnabrechnungSecurityTest {

    @TestConfiguration
    static class Filters {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private FrontendUserProfileRepository profiles;
    @MockitoBean private LohnabrechnungService service;
    @MockitoBean private LohnabrechnungNachtrag nachtrag;
    @MockitoBean private LohnabrechnungBearbeiten bearbeiten;
    @MockitoBean private LohnabrechnungVorschlag vorschlag;
    @MockitoBean private LohnabrechnungFassungen fassungen;
    @MockitoBean private LohnSammelVorschlag sammelVorschlag;
    @MockitoBean private LohnSammelAblage sammelAblage;
    @MockitoBean private KeinLohnVermerk keinLohn;
    @MockitoBean private AngemeldeterMitarbeiterService angemeldeter;

    @BeforeEach
    void sitzungBleibt() {
        SitzungsRechteImTest.rechteUnveraendert(users);
    }

    private static List<RequestBuilder> alleEndpunkte() {
        return alleEndpunkte(anfrage -> anfrage);
    }

    /** Alle Lohn-Endpunkte, jeweils mit {@code anmeldung} (z. B. ein echter PC-Benutzer). */
    private static List<RequestBuilder> alleEndpunkte(RequestPostProcessor anmeldung) {
        return List.of(
                get("/api/lohnabrechnungen/mitarbeiter/1").with(anmeldung),
                get("/api/lohnabrechnungen/suche").param("jahr", "2026").param("monat", "3")
                        .param("steuerberaterId", "1").with(anmeldung),
                get("/api/lohnabrechnungen/jahre").with(anmeldung),
                get("/api/lohnabrechnungen/1").with(anmeldung),
                get("/api/lohnabrechnungen/1/download").with(anmeldung),
                delete("/api/lohnabrechnungen/1").with(csrf()).with(anmeldung),
                multipart("/api/lohnabrechnungen").param("mitarbeiterId", "1").param("jahr", "2026")
                        .param("monat", "3").param("bruttolohn", "3000").with(csrf()).with(anmeldung),
                put("/api/lohnabrechnungen/kein-lohn").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mitarbeiterId\":1,\"jahr\":2026,\"monat\":3}").with(csrf()).with(anmeldung),
                delete("/api/lohnabrechnungen/kein-lohn").param("mitarbeiterId", "1").param("jahr", "2026")
                        .param("monat", "3").with(csrf()).with(anmeldung),
                multipart(HttpMethod.PUT, "/api/lohnabrechnungen/1").param("bruttolohn", "3000")
                        .with(csrf()).with(anmeldung),
                multipart("/api/lohnabrechnungen/vorschlag").file(PDF).param("mitarbeiterId", "1")
                        .with(csrf()).with(anmeldung),
                get("/api/lohnabrechnungen/1/fassungen").with(anmeldung),
                get("/api/lohnabrechnungen/fassungen/1/download").with(anmeldung),
                multipart("/api/lohnabrechnungen/sammel/vorschlag").file(PDF).with(csrf()).with(anmeldung),
                multipart("/api/lohnabrechnungen/sammel").file(PDF).param("jahr", "2026").param("monat", "3")
                        .param("zuordnungen", "[]").with(csrf()).with(anmeldung));
    }

    private static final MockMultipartFile PDF =
            new MockMultipartFile("datei", "sammel.pdf", "application/pdf", "%PDF-1.7".getBytes());

    private static Authentication pc(FrontendUserRole rolle) {
        FrontendUserPrincipal p = new FrontendUserPrincipal(7L, "max", "Max Mustermann", "x", true, Set.of(rolle));
        return new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities());
    }

    private Mitarbeiter istMitarbeiter(boolean geschaeftsfuehrer) {
        Mitarbeiter max = new Mitarbeiter();
        max.setId(3L);
        max.setVorname("Max");
        max.setNachname("Mustermann");
        max.setIstGeschaeftsfuehrer(geschaeftsfuehrer);
        max.setAktiv(true);
        when(angemeldeter.handelnderMitarbeiter(any())).thenReturn(Optional.of(max));
        return max;
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        for (RequestBuilder anfrage : alleEndpunkte()) {
            mvc.perform(anfrage).andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/lohnabrechnungen/berechtigung")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service, nachtrag, bearbeiten, vorschlag, keinLohn, fassungen, sammelVorschlag,
                sammelAblage);
    }

    @Test
    @WithMockUser
    void nichtAdmin403() throws Exception {
        for (RequestBuilder anfrage : alleEndpunkte()) {
            mvc.perform(anfrage).andExpect(status().isForbidden());
        }
        verifyNoInteractions(service, nachtrag, bearbeiten, vorschlag, keinLohn, fassungen, sammelVorschlag,
                sammelAblage);
    }

    @Test
    void normalerBenutzerMitMitarbeiter403() throws Exception {
        istMitarbeiter(false);
        for (RequestBuilder anfrage : alleEndpunkte(authentication(pc(FrontendUserRole.USER)))) {
            mvc.perform(anfrage).andExpect(status().isForbidden());
        }
        verifyNoInteractions(service, nachtrag, bearbeiten, vorschlag, keinLohn, fassungen, sammelVorschlag,
                sammelAblage);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarf() throws Exception {
        mvc.perform(get("/api/lohnabrechnungen/jahre")).andExpect(status().isOk());
        mvc.perform(get("/api/lohnabrechnungen/suche").param("jahr", "2026").param("monat", "3"))
                .andExpect(status().isOk());
        verify(service).suche(2026, 3, null, 0, 25);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void sucheLehntFalscheEingabenMit400Ab() throws Exception {
        mvc.perform(get("/api/lohnabrechnungen/suche")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/lohnabrechnungen/suche").param("jahr", "'; DROP TABLE x; --"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/lohnabrechnungen/suche").param("jahr", "2026").param("monat", "abc"))
                .andExpect(status().isBadRequest());
        when(service.suche(eq(2026), eq(13), any(), anyInt(), anyInt())).thenThrow(
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte einen Monat zwischen 1 und 12 angeben."));
        mvc.perform(get("/api/lohnabrechnungen/suche").param("jahr", "2026").param("monat", "13"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte einen Monat zwischen 1 und 12 angeben."));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void sucheReichtSteuerberaterUndSeiteUnveraendertDurch() throws Exception {
        when(service.suche(anyInt(), any(), any(), anyInt(), anyInt())).thenReturn(new Seite<>(List.of(), 0, 0, 100));
        mvc.perform(get("/api/lohnabrechnungen/suche").param("jahr", "2026")
                .param("steuerberaterId", String.valueOf(Long.MAX_VALUE)).param("groesse", "100000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eintraege").isEmpty())
                .andExpect(jsonPath("$.seitenGroesse").value(100));
        verify(service).suche(2026, null, Long.MAX_VALUE, 0, 100000);
        mvc.perform(get("/api/lohnabrechnungen/suche").param("jahr", "2026").param("steuerberaterId", "-1"))
                .andExpect(status().isOk());
    }

    /** Geschäftsführer ohne Admin-Rolle und Abteilung mit „Löhne sehen“: lesen ja, ändern nein. */
    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void mitLohnrechtOhneAdminNurLesen(boolean geschaeftsfuehrer) throws Exception {
        Mitarbeiter max = istMitarbeiter(geschaeftsfuehrer);
        Abteilung buchhaltung = new Abteilung();
        buchhaltung.setDarfLohnSehen(!geschaeftsfuehrer);
        max.setAbteilungen(Set.of(buchhaltung));
        when(service.findById(1L)).thenReturn(new LohnabrechnungDto());

        int gesperrt = 0;
        for (RequestBuilder anfrage : alleEndpunkte(authentication(pc(FrontendUserRole.USER)))) {
            var antwort = mvc.perform(anfrage);
            if ("GET".equals(antwort.andReturn().getRequest().getMethod())) {
                // 404 nur, weil es zu den PDFs hier keine Datei gibt
                assertThat(antwort.andReturn().getResponse().getStatus()).isIn(200, 404);
            } else {
                antwort.andExpect(status().isForbidden()).andExpect(jsonPath("$.message")
                        .value("Lohnabrechnungen ändern nur Admins. Bitte melde dich bei einem Admin."));
                gesperrt++;
            }
        }
        assertThat(gesperrt).isEqualTo(8);
        verify(service, never()).delete(any());
        verifyNoInteractions(nachtrag, bearbeiten, vorschlag, keinLohn, sammelVorschlag, sammelAblage);
    }

    @Test
    void adminDarfAendern() throws Exception {
        RequestPostProcessor admin = authentication(pc(FrontendUserRole.ADMIN));

        mvc.perform(multipart("/api/lohnabrechnungen/vorschlag").file(PDF).param("mitarbeiterId", "1")
                .with(admin).with(csrf())).andExpect(status().isOk());
        mvc.perform(put("/api/lohnabrechnungen/kein-lohn").with(admin).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"mitarbeiterId\":1,\"jahr\":2026,\"monat\":3}"))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/lohnabrechnungen/1").with(admin).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(multipart("/api/lohnabrechnungen/sammel/vorschlag").file(PDF).with(admin).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(multipart("/api/lohnabrechnungen/sammel").file(PDF).param("jahr", "2026").param("monat", "3")
                .param("zuordnungen", "[]").with(admin).with(csrf())).andExpect(status().isCreated());
    }

    @Test
    void geaendertVonIstDerAnzeigenameDesAngemeldeten() throws Exception {
        mvc.perform(multipart(HttpMethod.PUT, "/api/lohnabrechnungen/1").param("bruttolohn", "3000")
                .with(authentication(pc(FrontendUserRole.ADMIN))).with(csrf())).andExpect(status().isOk());

        verify(bearbeiten).bearbeiten(eq(1L), any(), any(), any(), eq("Max Mustermann"));
    }

    @Test
    void schreibenOhneCsrf403() throws Exception {
        mvc.perform(put("/api/lohnabrechnungen/kein-lohn").with(authentication(pc(FrontendUserRole.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"mitarbeiterId\":1,\"jahr\":2026,\"monat\":3}"))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/lohnabrechnungen").with(authentication(pc(FrontendUserRole.ADMIN)))
                .param("mitarbeiterId", "1").param("jahr", "2026").param("monat", "3").param("bruttolohn", "3000"))
                .andExpect(status().isForbidden());
        mvc.perform(multipart(HttpMethod.PUT, "/api/lohnabrechnungen/1").with(authentication(pc(FrontendUserRole.ADMIN)))
                .param("bruttolohn", "3000"))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/lohnabrechnungen/vorschlag").file(PDF)
                .with(authentication(pc(FrontendUserRole.ADMIN))).param("mitarbeiterId", "1"))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/lohnabrechnungen/sammel/vorschlag").file(PDF)
                .with(authentication(pc(FrontendUserRole.ADMIN))))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/lohnabrechnungen/sammel").file(PDF).param("jahr", "2026").param("monat", "3")
                .param("zuordnungen", "[]").with(authentication(pc(FrontendUserRole.ADMIN))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(nachtrag, bearbeiten, vorschlag, keinLohn, sammelVorschlag, sammelAblage);
    }

    @Test
    @WithMockUser
    void berechtigungBekommtJederAngemeldeteOhne403() throws Exception {
        mvc.perform(get("/api/lohnabrechnungen/berechtigung"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.darfLohnSehen").value(false));
    }

    @Test
    void berechtigungFuerGeschaeftsfuehrerUndAdmin() throws Exception {
        istMitarbeiter(true);
        mvc.perform(get("/api/lohnabrechnungen/berechtigung").with(authentication(pc(FrontendUserRole.USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.darfLohnSehen").value(true));
        mvc.perform(get("/api/lohnabrechnungen/berechtigung").with(authentication(pc(FrontendUserRole.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.darfLohnSehen").value(true));
    }

    @Test
    void handyAnmeldungKommtNieAnLohnabrechnungen() throws Exception {
        // So meldet MobileTokenAuthenticationFilter die Handy-App an: MobilePrincipal mit ROLE_MOBILE.
        Authentication handy = new UsernamePasswordAuthenticationToken(new MobilePrincipal(3L), null,
                List.of(new SimpleGrantedAuthority("ROLE_MOBILE")));

        mvc.perform(get("/api/lohnabrechnungen/jahre").with(authentication(handy))).andExpect(status().isForbidden());
        mvc.perform(get("/api/lohnabrechnungen/1/download").with(authentication(handy)))
                .andExpect(status().isForbidden());
        // Nur das Handy-Token im Header: Die API-Kette kennt es nicht, also nicht angemeldet.
        mvc.perform(get("/api/lohnabrechnungen/jahre").header("X-Auth-Token", "token-max"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/lohnabrechnungen/1/download").header("X-Auth-Token", "token-max"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service, angemeldeter);
    }
}
