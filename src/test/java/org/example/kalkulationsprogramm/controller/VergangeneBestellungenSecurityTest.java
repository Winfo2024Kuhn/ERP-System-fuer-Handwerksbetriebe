package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.dto.Bestellung.KettenAbschluss;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.VergangeneBestellungenService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.VergangeneBestellungenService.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Rechte, Grenzen und Fehlermeldungen von {@code GET /api/bestellungen-uebersicht/vergangene}. */
@WebMvcTest(controllers = VergangeneBestellungenController.class)
@Import({ SecurityConfig.class, VergangeneBestellungenSecurityTest.EchteFilterBeans.class })
class VergangeneBestellungenSecurityTest {

    private static final String PFAD = "/api/bestellungen-uebersicht/vergangene";

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private VergangeneBestellungenService service;
    @MockitoBean private LieferantDokumentZugriffService zugriffService;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private FrontendUserProfileRepository frontendUserProfileRepository;

    @BeforeEach
    void allesSichtbar() {
        given(zugriffService.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)));
        given(service.lade(any(), any(), any())).willReturn(new Seite<>(List.of(), 0, 0, 25));
    }

    @Test
    @DisplayName("Ohne Anmeldung: 401, nichts wird geladen")
    void ohneAnmeldung() throws Exception {
        mockMvc.perform(get(PFAD)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    @DisplayName("Angemeldet, aber ohne gültigen Zugang: 401 wie bei der Übersicht")
    void ohneZugang() throws Exception {
        given(zugriffService.sichtbareTypen(eq("unbekannt"), any())).willReturn(Optional.empty());

        mockMvc.perform(get(PFAD).param("token", "unbekannt")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    @DisplayName("Nur die Dokumentarten des Aufrufers kommen beim Service an")
    void nurSichtbareArten() throws Exception {
        Set<LieferantDokumentTyp> lieferscheine = EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN);
        given(zugriffService.sichtbareTypen(any(), any())).willReturn(Optional.of(lieferscheine));

        mockMvc.perform(get(PFAD)).andExpect(status().isOk());

        verify(service).lade(eq(lieferscheine), eq(Filter.OHNE), any());
    }

    @Test
    @WithMockUser
    @DisplayName("Antwort: Seite mit Ketten, Abschlüssen, Artikelzahl und Bezahlt")
    void antwort() throws Exception {
        DokumentRef rechnung = new DokumentRef();
        rechnung.id = 7L;
        rechnung.typ = LieferantDokumentTyp.RECHNUNG;
        rechnung.bezahlt = true;
        rechnung.positionenAnzahl = 4;
        DokumentenKette kette = new DokumentenKette("7", 3L, "Muster Stahl GmbH", List.of(rechnung), List.of())
                .mitAbschluessen(List.of(KettenAbschluss.BEZAHLT, KettenAbschluss.ZUGEORDNET));
        given(service.lade(any(), any(), any())).willReturn(new Seite<>(List.of(kette), 26, 1, 25));

        mockMvc.perform(get(PFAD).param("seite", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.gesamt").value(26))
                .andExpect(jsonPath("$.seite").value(1))
                .andExpect(jsonPath("$.seitenGroesse").value(25))
                .andExpect(jsonPath("$.eintraege[0].id").value("7"))
                .andExpect(jsonPath("$.eintraege[0].abschluesse[0]").value("BEZAHLT"))
                .andExpect(jsonPath("$.eintraege[0].abschluesse[1]").value("ZUGEORDNET"))
                .andExpect(jsonPath("$.eintraege[0].dokumente[0].positionenAnzahl").value(4))
                .andExpect(jsonPath("$.eintraege[0].dokumente[0].bezahlt").value(true));
    }

    @Test
    @WithMockUser
    @DisplayName("Alle Filter kommen an; ein Zeichen Suche gilt als ohne Suche")
    void filter() throws Exception {
        mockMvc.perform(get(PFAD).param("suche", "'; DROP TABLE x; --").param("von", "2026-10-01")
                .param("bis", "2026-12-31").param("lieferantId", "3").param("abschluss", "BEZAHLT"))
                .andExpect(status().isOk());
        verify(service).lade(any(), eq(new Filter("'; DROP TABLE x; --", LocalDate.of(2026, 10, 1),
                LocalDate.of(2026, 12, 31), 3L, KettenAbschluss.BEZAHLT)), any());

        mockMvc.perform(get(PFAD).param("suche", " x ").param("von", "").param("bis", "").param("abschluss", ""))
                .andExpect(status().isOk());
        verify(service).lade(any(), eq(Filter.OHNE), any());
    }

    @Test
    @WithMockUser
    @DisplayName("Standard 25 je Seite, höchstens 100, nie eine negative Seite")
    void seitengrenzen() throws Exception {
        mockMvc.perform(get(PFAD)).andExpect(status().isOk());
        mockMvc.perform(get(PFAD).param("groesse", "100000").param("seite", "-1")).andExpect(status().isOk());

        ArgumentCaptor<Pageable> seiten = ArgumentCaptor.forClass(Pageable.class);
        verify(service, org.mockito.Mockito.times(2)).lade(any(), any(), seiten.capture());
        assertThat(seiten.getAllValues()).extracting(Pageable::getPageSize).containsExactly(25, 100);
        assertThat(seiten.getAllValues()).extracting(Pageable::getPageNumber).containsOnly(0);
    }

    @ParameterizedTest
    @WithMockUser
    @CsvSource(delimiter = '|', value = {
            "von | 31.12.2026 | Das Von-Datum ist ungültig. Bitte ein Datum wie 2026-12-31 angeben.",
            "bis | 2026-02-30 | Das Bis-Datum ist ungültig. Bitte ein Datum wie 2026-12-31 angeben.",
            "bis | +99999999-01-01 | Das Bis-Datum ist ungültig. Bitte ein Datum wie 2026-12-31 angeben.",
            "von | <script>alert(1)</script> | Das Von-Datum ist ungültig. Bitte ein Datum wie 2026-12-31 angeben.",
            "abschluss | bezahlt'; -- | Bitte nach bezahlt, zugeordnet oder abgelegt filtern.",
            "lieferantId | 0 | Dieser Lieferant ist ungültig.",
            "lieferantId | -5 | Dieser Lieferant ist ungültig." })
    @DisplayName("Ungültige Filter: 400 mit verständlicher Meldung, ohne die Eingabe zu wiederholen")
    void ungueltigeFilter(String name, String wert, String meldung) throws Exception {
        mockMvc.perform(get(PFAD).param(name, wert)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(meldung))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("script"))));
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    @DisplayName("Von nach Bis und zu lange Suche: 400")
    void vonNachBisUndLangeSuche() throws Exception {
        mockMvc.perform(get(PFAD).param("von", "2026-12-31").param("bis", "2026-10-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Das Von-Datum liegt nach dem Bis-Datum."));
        mockMvc.perform(get(PFAD).param("suche", "x".repeat(201))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Der Suchbegriff ist zu lang (höchstens 200 Zeichen)."));
        verifyNoInteractions(service);
        mockMvc.perform(get(PFAD).param("von", "2026-10-01").param("bis", "2026-10-01")).andExpect(status().isOk());
    }
}
