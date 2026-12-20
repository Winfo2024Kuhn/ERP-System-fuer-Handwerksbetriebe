package org.example.kalkulationsprogramm.controller;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelVorschlagDto;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelnummerIgnorierenRequest;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelnummerZuordnenRequest;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelnummerZuordnungErgebnisDto;
import org.example.kalkulationsprogramm.dto.Lieferant.OffeneArtikelnummerDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.example.kalkulationsprogramm.service.preisuebernahme.ArtikelnummerZuordnung;
import org.example.kalkulationsprogramm.service.preisuebernahme.OffeneArtikelnummern;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisQuellen;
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
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

/**
 * „Neue Artikelnummern“ beim Lieferanten über die echte {@link SecurityConfig}: Anmeldung, CSRF,
 * Handy-Token, ungültige IDs, Antwortformat, Fehler als {@code {message}}.
 */
@WebMvcTest(LieferantOffeneArtikelnummernController.class)
@Import({ SecurityConfig.class, LieferantOffeneArtikelnummernControllerTest.EchteFilterBeans.class })
class LieferantOffeneArtikelnummernControllerTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String BASIS = "/api/lieferanten/7/offene-artikelnummern";
    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";
    private static final AtomicInteger NAECHSTE_IP = new AtomicInteger();

    @Autowired MockMvc mvc;

    @MockitoBean OffeneArtikelnummern liste;
    @MockitoBean ArtikelnummerZuordnung zuordnung;
    @MockitoBean LieferantDokumentZugriffService zugriff;
    @MockitoBean AnmeldeCodes anmeldeCodes;
    @MockitoBean FrontendUserDetailsService frontendUserDetailsService;

    @BeforeEach
    void setUp() {
        SitzungsRechteImTest.rechteUnveraendert(frontendUserDetailsService);
        given(zugriff.sichtbareTypen(any(), any())).willReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)));
    }

    private static RequestPostProcessor buero() {
        return user(new FrontendUserPrincipal(1L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.USER)));
    }

    private static RequestPostProcessor handyToken() {
        int n = NAECHSTE_IP.incrementAndGet();
        return request -> {
            request.setRemoteAddr("127.2." + (n / 250) + "." + (n % 250 + 1));
            request.setParameter("token", TOKEN);
            return request;
        };
    }

    private static String json(String nummer) {
        return "{\"externeArtikelnummer\":\"" + nummer + "\",\"artikelId\":3}";
    }

    @Test
    @DisplayName("Ohne Anmeldung → 401, ohne CSRF-Token → 403")
    void anmeldungUndCsrf() throws Exception {
        mvc.perform(get(BASIS)).andExpect(status().isUnauthorized());
        mvc.perform(post(BASIS + "/zuordnen").with(buero()).contentType(MediaType.APPLICATION_JSON).content(json("N-1")))
                .andExpect(status().isForbidden());
        mvc.perform(post(BASIS + "/ignorieren").with(buero()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"externeArtikelnummer\":\"N-1\"}")).andExpect(status().isForbidden());
        verifyNoInteractions(liste, zuordnung);
    }

    @Test
    @DisplayName("Handy-App-Token darf die Liste nicht aufrufen")
    void handyGesperrt() throws Exception {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(5L);
        m.setAktiv(true);
        given(anmeldeCodes.findeAktiven(TOKEN)).willReturn(Optional.of(m));

        mvc.perform(get(BASIS).with(handyToken())).andExpect(status().isForbidden());
        mvc.perform(post(BASIS + "/zuordnen").with(handyToken()).contentType(MediaType.APPLICATION_JSON)
                .content(json("N-1"))).andExpect(status().isForbidden());
        verifyNoInteractions(liste, zuordnung);
    }

    @Test
    @DisplayName("Liste liefert Seite<OffeneArtikelnummerDto> mit Vorschlag; Parameter gehen unverändert an den Dienst")
    void liste() throws Exception {
        OffeneArtikelnummerDto eintrag = new OffeneArtikelnummerDto("N-1", "Flachstahl 50x5", new BigDecimal("2.50"),
                "1 kg", "kg", "RE-1", LocalDate.of(2026, 10, 1), 42L, 2,
                new ArtikelVorschlagDto(3L, "Flachstahl 50x5", "ALT-1", new BigDecimal("2.00"), "KILOGRAMM"));
        given(liste.seite(7L, PreisQuellen.PREIS_TYPEN, -1, 100000)).willReturn(new Seite<>(List.of(eintrag), 1, 0, 100));

        mvc.perform(get(BASIS).param("seite", "-1").param("groesse", "100000").with(buero()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gesamt").value(1))
                .andExpect(jsonPath("$.seitenGroesse").value(100))
                .andExpect(jsonPath("$.eintraege[0].externeArtikelnummer").value("N-1"))
                .andExpect(jsonPath("$.eintraege[0].einzelpreis").value(2.5))
                .andExpect(jsonPath("$.eintraege[0].belegDatum").value("2026-10-01"))
                .andExpect(jsonPath("$.eintraege[0].dokumentId").value(42))
                .andExpect(jsonPath("$.eintraege[0].anzahlBelege").value(2))
                .andExpect(jsonPath("$.eintraege[0].vorschlag.artikelId").value(3))
                .andExpect(jsonPath("$.eintraege[0].vorschlag.verrechnungseinheit").value("KILOGRAMM"));

        given(liste.seite(7L, PreisQuellen.PREIS_TYPEN, 0, 25)).willReturn(new Seite<>(List.of(), 0, 0, 25));
        mvc.perform(get(BASIS).with(buero())).andExpect(status().isOk()).andExpect(jsonPath("$.seitenGroesse").value(25));
    }

    @Test
    @DisplayName("Zuordnen → 200 mit Ergebnis; Ignorieren → 204")
    void zuordnenUndIgnorieren() throws Exception {
        given(zuordnung.zuordnen(eq(7L), any(), any())).willReturn(new ArtikelnummerZuordnungErgebnisDto(true, false, null,
                "Die Rechnung nennt einen Stückpreis, der Artikel wird in Kilogramm geführt. Der Preis bleibt unverändert."));

        mvc.perform(post(BASIS + "/zuordnen").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("N-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.zugeordnet").value(true))
                .andExpect(jsonPath("$.preisUebernommen").value(false))
                .andExpect(jsonPath("$.neuerPreis").doesNotExist())
                .andExpect(jsonPath("$.hinweis").value(
                        "Die Rechnung nennt einen Stückpreis, der Artikel wird in Kilogramm geführt. Der Preis bleibt unverändert."));
        verify(zuordnung).zuordnen(7L, PreisQuellen.PREIS_TYPEN, new ArtikelnummerZuordnenRequest("N-1", 3L));

        mvc.perform(post(BASIS + "/ignorieren").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"externeArtikelnummer\":\"N-1\"}"))
                .andExpect(status().isNoContent());
        verify(zuordnung).ignorieren(7L, PreisQuellen.PREIS_TYPEN, new ArtikelnummerIgnorierenRequest("N-1"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-1", "abc" })
    @DisplayName("Ungültige IDs → 400, ohne den Dienst zu fragen")
    void ungueltigeIds(String id) throws Exception {
        String basis = "/api/lieferanten/" + id + "/offene-artikelnummern";
        mvc.perform(get(basis).with(buero())).andExpect(status().isBadRequest());
        mvc.perform(post(basis + "/zuordnen").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json("N-1"))).andExpect(status().isBadRequest());
        mvc.perform(post(basis + "/ignorieren").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"externeArtikelnummer\":\"N-1\"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(liste, zuordnung);
    }

    @Test
    @DisplayName("Fachliche Fehler kommen als {message}: 400 nicht offen / SQL-Text, 404 unbekannter Lieferant")
    void fehlerAlsMeldung() throws Exception {
        given(zuordnung.zuordnen(eq(7L), any(), any()))
                .willThrow(new UngueltigeEingabeException("Diese Artikelnummer ist nicht offen."));
        mvc.perform(post(BASIS + "/zuordnen").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("'; DROP TABLE lieferanten; --")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Diese Artikelnummer ist nicht offen."));

        given(liste.seite(eq(Long.MAX_VALUE), any(), anyInt(), anyInt()))
                .willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Lieferant nicht gefunden."));
        mvc.perform(get("/api/lieferanten/" + Long.MAX_VALUE + "/offene-artikelnummern").with(buero()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Lieferant nicht gefunden."));

        willThrow(new UngueltigeEingabeException("Bitte eine Artikelnummer angeben."))
                .given(zuordnung).ignorieren(anyLong(), any(), any());
        mvc.perform(post(BASIS + "/ignorieren").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"externeArtikelnummer\":\"<script>alert(1)</script>" + "x".repeat(10_001) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte eine Artikelnummer angeben."));
    }

    @Test
    @DisplayName("Preiszeilen gerade gesperrt (zweiter Klick, Zeitlimit) → 409 mit verständlicher Meldung")
    void sperreAbgelaufen() throws Exception {
        given(zuordnung.zuordnen(eq(7L), any(), any()))
                .willThrow(new CannotAcquireLockException("lock timeout"));
        mvc.perform(post(BASIS + "/zuordnen").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("N-1")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(LieferantOffeneArtikelnummernController.GERADE_GESPERRT));
    }

    @Test
    @DisplayName("Rechte: Dienst bekommt nur sichtbare Preis-Belegarten; ohne ermittelbare Rechte → 401 wie /statistik")
    void rechte() throws Exception {
        given(zugriff.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.ANGEBOT, LieferantDokumentTyp.LIEFERSCHEIN)));
        given(liste.seite(7L, Set.of(LieferantDokumentTyp.ANGEBOT), 0, 25)).willReturn(new Seite<>(List.of(), 0, 0, 25));
        mvc.perform(get(BASIS).with(buero())).andExpect(status().isOk());
        verify(liste).seite(7L, Set.of(LieferantDokumentTyp.ANGEBOT), 0, 25);

        given(zugriff.sichtbareTypen(any(), any())).willReturn(Optional.empty());
        mvc.perform(get(BASIS).with(buero())).andExpect(status().isUnauthorized());
        mvc.perform(post(BASIS + "/zuordnen").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json("N-1"))).andExpect(status().isUnauthorized());
        mvc.perform(post(BASIS + "/ignorieren").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"externeArtikelnummer\":\"N-1\"}")).andExpect(status().isUnauthorized());
        verifyNoInteractions(zuordnung);
    }
}
