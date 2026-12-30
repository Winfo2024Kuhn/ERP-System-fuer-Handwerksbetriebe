package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.config.NurAdminEndpunkte.freiOhneAdmin;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.controller.OrganigrammController;
import org.example.kalkulationsprogramm.controller.OrganigrammStandController;
import org.example.kalkulationsprogramm.controller.PositionController;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.OrganigrammAusrichtung;
import org.example.kalkulationsprogramm.domain.OrganigrammFormat;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammSpeichernDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammStandZeile;
import org.example.kalkulationsprogramm.dto.Position.PositionDto;
import org.example.kalkulationsprogramm.dto.Position.PositionSpeichernDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.PositionService;
import org.example.kalkulationsprogramm.service.ZeiterfassungSichtbarkeitService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammService;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammStandService;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammStandService.StandPdf;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammVeraltetException;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

/** Organigramm und Positionen: ansehen jeder am PC, ändern nur Admins, Handy-App gar nicht. */
@WebMvcTest(controllers = { OrganigrammController.class, OrganigrammStandController.class, PositionController.class },
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({ SecurityConfig.class, OrganigrammSecurityTest.FilterBeans.class })
class OrganigrammSecurityTest {

    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";

    @Retention(RetentionPolicy.RUNTIME)
    @ParameterizedTest
    @CsvSource({ "PUT,/api/organigramm", "GET,/api/organigramm/bausteine", "POST,/api/organigramm/pdf",
            "GET,/api/organigramm/staende", "POST,/api/organigramm/staende", "GET,/api/organigramm/staende/5",
            "GET,/api/organigramm/staende/5/pdf", "POST,/api/organigramm/staende/5/wiederherstellen",
            "POST,/api/positionen", "PUT,/api/positionen/4", "DELETE,/api/positionen/4" })
    @interface JederAdminEndpunkt { }

    @Retention(RetentionPolicy.RUNTIME)
    @ParameterizedTest
    @CsvSource({ "GET,/api/organigramm", "GET,/api/organigramm/pdf", "GET,/api/positionen" })
    @interface JederLeseEndpunkt { }

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private AnmeldeCodes anmeldeCodes;
    @MockitoBean private ZeiterfassungSichtbarkeitService zeiterfassung;
    @MockitoBean private OrganigrammService organigramm;
    @MockitoBean private OrganigrammStandService staende;
    @MockitoBean private PositionService positionen;

    @TestConfiguration
    static class FilterBeans {
        @Bean CloudflareAccessJwtFilter cloudflareAccessJwtFilter() { return new CloudflareAccessJwtFilter(); }
    }

    @BeforeEach
    void grunddaten() {
        SitzungsRechteImTest.rechteUnveraendert(users);
        Mitarbeiter handy = new Mitarbeiter();
        handy.setId(7L);
        given(anmeldeCodes.findeAktiven(TOKEN)).willReturn(Optional.of(handy));
        OrganigrammStandZeile zeile = new OrganigrammStandZeile(5L, 3, LocalDateTime.of(2026, 12, 30, 9, 0),
                "Max Mustermann", null, 2, OrganigrammFormat.A3, OrganigrammAusrichtung.QUER);
        given(staende.liste(anyInt(), anyInt())).willReturn(new Seite<>(List.of(zeile), 1, 0, 25));
        given(staende.festhalten(any(), any())).willReturn(zeile);
        given(staende.pdf(anyLong())).willReturn(new StandPdf(3, "%PDF-1.7".getBytes()));
        given(organigramm.pdf()).willReturn("%PDF-1.7".getBytes());
        given(organigramm.pdfEntwurf(any())).willReturn("%PDF-1.7".getBytes());
        given(positionen.erstelle(any())).willReturn(new PositionDto(4L, "Bauleiter", null, 0));
    }

    private static RequestPostProcessor pc(FrontendUserRole rolle) {
        return user(new FrontendUserPrincipal(70L, "max", "Max Mustermann", "", true, Set.of(rolle)));
    }

    private static RequestPostProcessor admin() {
        return pc(FrontendUserRole.ADMIN);
    }

    private static MockHttpServletRequestBuilder aufruf(String methode, String pfad) {
        return request(HttpMethod.valueOf(methode), pfad).contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    @JederAdminEndpunkt
    @DisplayName("Ohne Admin-Recht 403 mit Satz, nichts wird gelesen oder geändert")
    void ohneAdmin(String methode, String pfad) throws Exception {
        mvc.perform(aufruf(methode, pfad).with(pc(FrontendUserRole.USER)).with(csrf())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("nur Admins")));
        verifyNoInteractions(organigramm, staende, positionen);
    }

    @JederAdminEndpunkt
    @DisplayName("Admin darf alles")
    void adminDarf(String methode, String pfad) throws Exception {
        mvc.perform(aufruf(methode, pfad).with(admin()).with(csrf())).andExpect(status().is2xxSuccessful());
    }

    @JederAdminEndpunkt
    @DisplayName("Schreiben ohne CSRF-Token 403")
    void csrfPflicht(String methode, String pfad) throws Exception {
        if (!"GET".equals(methode)) {
            mvc.perform(aufruf(methode, pfad).with(admin())).andExpect(status().isForbidden());
            verifyNoInteractions(organigramm, staende, positionen);
        }
    }

    @JederAdminEndpunkt
    @JederLeseEndpunkt
    @DisplayName("Ohne Anmeldung und mit dem Handy-Code 401")
    void anonymUndHandy(String methode, String pfad) throws Exception {
        mvc.perform(aufruf(methode, pfad).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(aufruf(methode, pfad).header("X-Auth-Token", TOKEN).with(csrf())).andExpect(status().isUnauthorized());
        assertThat(MobileApiPolicy.allows(methode, pfad)).isFalse();
        verifyNoInteractions(organigramm, staende, positionen);
    }

    @JederLeseEndpunkt
    @DisplayName("Ansehen darf jeder am PC")
    void lesenDarfJeder(String methode, String pfad) throws Exception {
        mvc.perform(aufruf(methode, pfad).with(pc(FrontendUserRole.USER))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Wächter: ohne Admin-Rolle frei sind nur diese lesenden Endpunkte, auch wenn neue dazukommen")
    void waechter() {
        assertThat(freiOhneAdmin(List.of(OrganigrammController.class, OrganigrammStandController.class,
                PositionController.class))).containsExactlyInAnyOrder("OrganigrammController.lade",
                        "OrganigrammController.pdf", "PositionController.liste");
    }

    @Test
    @DisplayName("Der Dienst erfährt, ob ein Admin fragt; davon hängen die Änderungen ab")
    void adminKennung() throws Exception {
        mvc.perform(get("/api/organigramm").with(pc(FrontendUserRole.USER)));
        verify(organigramm).lade(false);
        mvc.perform(get("/api/organigramm").with(admin()));
        verify(organigramm).lade(true);
    }

    @Test
    @DisplayName("PDF inline, nie im Zwischenspeicher, mit sprechendem Namen")
    void pdf() throws Exception {
        mvc.perform(get("/api/organigramm/pdf").with(admin())).andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Cache-Control", "no-cache, private"))
                .andExpect(header().string("Content-Disposition", containsString("inline")))
                .andExpect(header().string("Content-Disposition", containsString("Organigramm.pdf")));
        mvc.perform(get("/api/organigramm/staende/5/pdf").with(admin()))
                .andExpect(header().string("Content-Disposition", containsString("Organigramm-Stand-3.pdf")));
    }

    @Test
    @DisplayName("Festhalten antwortet 201 mit der Zeile, auch ganz ohne Body")
    void festhalten() throws Exception {
        mvc.perform(post("/api/organigramm/staende").with(admin()).with(csrf())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.nummer").value(3)).andExpect(jsonPath("$.format").value("A3"));
        verify(staende).festhalten(null, "Max Mustermann");
    }

    @Test
    @DisplayName("Fehler der Dienste kommen als {message} an")
    void fehler() throws Exception {
        for (HttpStatus s : List.of(HttpStatus.NOT_FOUND, HttpStatus.CONFLICT)) {
            willThrow(new ResponseStatusException(s, "Klartext.")).given(organigramm).speichere(any(), any());
            mvc.perform(aufruf("PUT", "/api/organigramm").with(admin()).with(csrf())).andExpect(status().is(s.value()))
                    .andExpect(jsonPath("$.message").value("Klartext."));
        }
        willThrow(new UngueltigeEingabeException("Zu groß.")).given(organigramm).speichere(any(), any());
        mvc.perform(aufruf("PUT", "/api/organigramm").with(admin()).with(csrf())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Zu groß."));
        willThrow(new PessimisticLockingFailureException("lock")).given(organigramm).speichere(any(), any());
        mvc.perform(aufruf("PUT", "/api/organigramm").with(admin()).with(csrf())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("gleich noch einmal")));
    }

    @ParameterizedTest
    @CsvSource({ "PUT,/api/organigramm", "POST,/api/organigramm/staende/5/wiederherstellen" })
    @DisplayName("409 sagt per code, ob neu laden (VERALTET) oder nochmal senden (BELEGT) hilft")
    void konfliktCode(String methode, String pfad) throws Exception {
        for (var fall : Map.of("VERALTET", new OrganigrammVeraltetException(), "BELEGT",
                new PessimisticLockingFailureException("lock")).entrySet()) {
            willThrow(fall.getValue()).given(organigramm).speichere(any(), any());
            willThrow(fall.getValue()).given(staende).stelleWiederHer(any(), any(), any());
            mvc.perform(aufruf(methode, pfad).with(admin()).with(csrf())).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(fall.getKey())).andExpect(jsonPath("$.message").isNotEmpty());
        }
    }

    @Test
    @DisplayName("Unsinn als ID, Seite oder Inhalt ergibt 400 mit Satz")
    void unsinn() throws Exception {
        for (String id : List.of("1' OR 1=1 --", "<script>")) {
            mvc.perform(get("/api/organigramm/staende/{id}", id).with(admin())).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isNotEmpty());
            mvc.perform(put("/api/positionen/{id}", id).with(admin()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content("{}")).andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/organigramm/staende?seite=x").with(admin())).andExpect(status().isBadRequest());
        for (String body : List.of("", "{", "{\"inhalt\":{\"format\":\"A0\"}}", "{\"inhalt\":{\"karten\":[{\"x\":\"drei\"}]}}",
                "{\"inhalt\":{\"karten\":[{\"stil\":\"AUTO\"}]}}", "{\"inhalt\":{\"karten\":[{\"stil\":\"<script>\"}]}}",
                "{\"bekannt\":{\"mitarbeiterIds\":[\"1' OR 1=1 --\"]}}")) {
            mvc.perform(put("/api/organigramm").with(admin()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
        }
        verifyNoInteractions(organigramm, positionen);
    }

    @Test
    @DisplayName("XSS- und SQL-Zeichen in Texten gehen unverändert als Text an den Dienst, zusätzliche Felder stören nicht")
    void textBleibtText() throws Exception {
        String boese = "<script>alert(1)</script>'; DROP TABLE organigramm; --";
        mvc.perform(post("/api/positionen").with(admin()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + boese + "\",\"id\":99}")).andExpect(status().isCreated());
        verify(positionen).erstelle(new PositionSpeichernDto(boese, null));

        given(organigramm.speichere(any(), any())).willReturn(new OrganigrammDto(true, 1, null, null, null, null, null));
        mvc.perform(put("/api/organigramm").with(admin()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                "{\"version\":0,\"inhalt\":{\"titel\":\"" + boese + "\",\"stammName\":1,\"karten\":[{\"id\":\"k\",\"offen\":true}]}}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        verify(organigramm).speichere(org.mockito.ArgumentMatchers.<OrganigrammSpeichernDto>argThat(
                d -> d.inhalt().titel().equals(boese) && d.inhalt().karten().getFirst().id().equals("k")), eq("Max Mustermann"));
    }
}
