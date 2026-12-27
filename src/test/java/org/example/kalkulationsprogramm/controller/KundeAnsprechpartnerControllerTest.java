package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundeAnsprechpartner;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.KundeAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.ansprechpartner.KundeAnsprechpartnerService;
import org.example.kalkulationsprogramm.service.telefon.RufnummernZuordnungService;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Ansprechpartner eines Kunden über die echte {@link SecurityConfig} und den echten
 * {@link KundeAnsprechpartnerService}: Anmeldung, CSRF, Handy-Token, ungültige IDs,
 * fremde und gesperrte Kunden, Pflichtfelder, Überlänge, SQL- und HTML-Texte.
 */
@WebMvcTest(KundeAnsprechpartnerController.class)
@Import({ SecurityConfig.class, KundeAnsprechpartnerService.class,
        KundeAnsprechpartnerControllerTest.EchteFilterBeans.class })
class KundeAnsprechpartnerControllerTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String BASIS = "/api/kunden/7/ansprechpartner";
    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";
    private static final AtomicInteger NAECHSTE_IP = new AtomicInteger();

    @Autowired MockMvc mvc;

    @MockitoBean KundeAnsprechpartnerRepository repository;
    @MockitoBean KundeRepository kundeRepository;
    @MockitoBean RufnummernZuordnungService zuordnung;
    @MockitoBean org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @MockitoBean FrontendUserDetailsService frontendUserDetailsService;

    private Kunde kunde;

    @BeforeEach
    void setUp() {
        SitzungsRechteImTest.rechteUnveraendert(frontendUserDetailsService);
        kunde = new Kunde();
        kunde.setId(7L);
        kunde.setName("Musterbau GmbH");
        given(kundeRepository.existsById(7L)).willReturn(true);
        given(kundeRepository.findeZumAendern(7L)).willReturn(Optional.of(kunde));
        given(repository.save(any())).willAnswer(a -> {
            KundeAnsprechpartner p = a.getArgument(0);
            if (p.getId() == null) {
                p.setId(11L);
            }
            return p;
        });
    }

    private static RequestPostProcessor buero() {
        return user(new FrontendUserPrincipal(1L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.USER)));
    }

    private static RequestPostProcessor handyToken() {
        int n = NAECHSTE_IP.incrementAndGet();
        return request -> {
            request.setRemoteAddr("127.1." + (n / 250) + "." + (n % 250 + 1));
            request.setParameter("token", TOKEN);
            return request;
        };
    }

    private KundeAnsprechpartner erika() {
        KundeAnsprechpartner a = new KundeAnsprechpartner();
        a.setId(3L);
        a.setKunde(kunde);
        a.setVorname("Erika");
        a.setNachname("Musterfrau");
        a.setAufgabe("Innendienst");
        return a;
    }

    @Test
    @DisplayName("Ohne Anmeldung → 401, ohne CSRF-Token → 403")
    void anmeldungUndCsrf() throws Exception {
        mvc.perform(get(BASIS)).andExpect(status().isUnauthorized());
        mvc.perform(post(BASIS).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"nachname\":\"Mustermann\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(BASIS).with(buero()).contentType(MediaType.APPLICATION_JSON).content("{\"nachname\":\"Mustermann\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put(BASIS + "/3").with(buero()).contentType(MediaType.APPLICATION_JSON).content("{\"nachname\":\"Mustermann\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(BASIS + "/3").with(buero())).andExpect(status().isForbidden());
        verify(repository, never()).save(any());
        verify(repository, never()).delete(any());
    }

    @Test
    @DisplayName("Handy-App-Token darf die Ansprechpartner-Pflege nicht aufrufen")
    void handyGesperrt() throws Exception {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(5L);
        m.setAktiv(true);
        given(anmeldeCodes.findeAktiven(TOKEN)).willReturn(Optional.of(m));

        mvc.perform(get(BASIS).with(handyToken())).andExpect(status().isForbidden());
        mvc.perform(post(BASIS).with(handyToken()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nachname\":\"Mustermann\"}")).andExpect(status().isForbidden());
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("Liste liefert die DTO-Felder")
    void liste() throws Exception {
        given(repository.findeFuerKunde(eq(7L), any())).willReturn(List.of(erika()));

        mvc.perform(get(BASIS).with(buero()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(3))
                .andExpect(jsonPath("$[0].vorname").value("Erika"))
                .andExpect(jsonPath("$[0].nachname").value("Musterfrau"))
                .andExpect(jsonPath("$[0].aufgabe").value("Innendienst"))
                .andExpect(jsonPath("$[0].anrede").doesNotExist())
                .andExpect(jsonPath("$[0].hauptansprechpartner").value(false));
    }

    @Test
    @DisplayName("Anlegen → 201 mit DTO; der erste wird Hauptansprechpartner, unbekannte Felder stören nicht")
    void anlegen() throws Exception {
        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"anrede\":\"FRAU\",\"vorname\":\" Erika \",\"nachname\":\"Musterfrau\","
                                + "\"email\":\"\",\"vertreter\":\"alt\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(11))
                .andExpect(jsonPath("$.anrede").value("FRAU"))
                .andExpect(jsonPath("$.vorname").value("Erika"))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.hauptansprechpartner").value(true));
    }

    @Test
    @DisplayName("Ändern → 200, Löschen → 204")
    void aendernUndLoeschen() throws Exception {
        KundeAnsprechpartner erika = erika();
        given(repository.findByIdAndKundeId(3L, 7L)).willReturn(Optional.of(erika));

        mvc.perform(put(BASIS + "/3").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nachname\":\"Musterfrau\",\"aufgabe\":\"Buchhaltung\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aufgabe").value("Buchhaltung"))
                .andExpect(jsonPath("$.vorname").doesNotExist());
        mvc.perform(delete(BASIS + "/3").with(buero()).with(csrf())).andExpect(status().isNoContent());
        verify(repository).delete(erika);
    }

    @Test
    @DisplayName("Fremder oder unbekannter Kunde / Ansprechpartner → 404 mit Meldung")
    void nichtGefunden() throws Exception {
        Kunde anderer = new Kunde();
        anderer.setId(8L);
        given(kundeRepository.findeZumAendern(8L)).willReturn(Optional.of(anderer));
        given(repository.findByIdAndKundeId(3L, 8L)).willReturn(Optional.empty());

        mvc.perform(get("/api/kunden/" + Long.MAX_VALUE + "/ansprechpartner").with(buero()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Kunde nicht gefunden."));
        mvc.perform(put("/api/kunden/8/ansprechpartner/3").with(buero()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nachname\":\"Mustermann\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Ansprechpartner nicht gefunden."));
        mvc.perform(delete("/api/kunden/8/ansprechpartner/3").with(buero()).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-1" })
    @DisplayName("Ungültige IDs → 400, ohne die Datenbank zu fragen")
    void ungueltigeIds(String id) throws Exception {
        mvc.perform(get("/api/kunden/" + id + "/ansprechpartner").with(buero())).andExpect(status().isBadRequest());
        mvc.perform(delete(BASIS + "/" + id).with(buero()).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/kunden/abc/ansprechpartner").with(buero())).andExpect(status().isBadRequest());
        verify(repository, never()).delete(any());
        verify(repository, never()).findByIdAndKundeId(anyLong(), anyLong());
    }

    @Test
    @DisplayName("Leerer Nachname, kaputte E-Mail und Überlänge → 400 mit Handwerker-Satz")
    void eingabefehler() throws Exception {
        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nachname\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte einen Nachnamen eintragen."));
        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nachname\":\"Mustermann\",\"email\":\"kein-at\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Die E-Mail-Adresse ist ungültig."));
        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nachname\":\"Mustermann\",\"notiz\":\"" + "x".repeat(10_001) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Notiz ist zu lang."));
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("SQL- und HTML-Texte werden unverändert als Text gespeichert und geliefert")
    void sqlUndHtmlAlsText() throws Exception {
        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nachname\":\"'; DROP TABLE kunde; --\","
                                + "\"notiz\":\"<script>alert(1)</script>\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nachname").value("'; DROP TABLE kunde; --"))
                .andExpect(jsonPath("$.notiz").value("<script>alert(1)</script>"));
    }

    @Test
    @DisplayName("Zum Hauptansprechpartner machen → 200 mit der ganzen Liste; ohne Anmeldung/CSRF 401/403")
    void haupt() throws Exception {
        KundeAnsprechpartner erika = erika();
        given(repository.findByIdAndKundeId(3L, 7L)).willReturn(Optional.of(erika));
        given(repository.findeFuerKunde(eq(7L), any())).willReturn(List.of(erika));

        mvc.perform(put(BASIS + "/3/haupt").with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(put(BASIS + "/3/haupt").with(buero())).andExpect(status().isForbidden());
        mvc.perform(put(BASIS + "/0/haupt").with(buero()).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(put(BASIS + "/4/haupt").with(buero()).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(put(BASIS + "/3/haupt").with(buero()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(3))
                .andExpect(jsonPath("$[0].hauptansprechpartner").value(true));
    }

    @Test
    @DisplayName("Kunde aus Datenschutzgründen gesperrt → 409 mit Meldung bei jeder Änderung")
    void gesperrterKunde() throws Exception {
        kunde.setGesperrtAm(java.time.LocalDateTime.of(2026, 1, 1, 0, 0));

        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nachname\":\"Mustermann\"}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(put(BASIS + "/3").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nachname\":\"Mustermann\"}")).andExpect(status().isConflict());
        mvc.perform(put(BASIS + "/3/haupt").with(buero()).with(csrf())).andExpect(status().isConflict());
        mvc.perform(delete(BASIS + "/3").with(buero()).with(csrf())).andExpect(status().isConflict());
        verify(repository, never()).save(any());
        verify(repository, never()).delete(any());
    }
}
