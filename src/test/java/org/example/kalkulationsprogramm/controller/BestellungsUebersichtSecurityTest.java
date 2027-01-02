package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.BestellungsUebersichtService;
import org.example.kalkulationsprogramm.service.KettenVorschlagService;
import org.example.kalkulationsprogramm.service.RechnungsVorschlagService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Abhängen und Verknüpfen ändern Daten – nur angemeldet und nur mit
 * CSRF-Token.
 */
@WebMvcTest(controllers = BestellungsUebersichtController.class)
@Import({ SecurityConfig.class, BestellungsUebersichtSecurityTest.EchteFilterBeans.class })
class BestellungsUebersichtSecurityTest {

    @org.springframework.boot.test.context.TestConfiguration
    static class EchteFilterBeans {
        @org.springframework.context.annotation.Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;

    @MockitoBean private LieferantDokumentRepository dokumentRepository;
    @MockitoBean private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @MockitoBean private ProjektRepository projektRepository;
    @MockitoBean private ProjektDokumentRepository projektDokumentRepository;
    @MockitoBean private LieferantDokumentProjektAnteilRepository projektAnteilRepository;
    @MockitoBean private KostenstelleRepository kostenstelleRepository;
    @MockitoBean private BelegZugriff belegService;
    @MockitoBean private org.example.kalkulationsprogramm.service.beleg.KostenstellenVorschlag kostenstellenVorschlag;
    @MockitoBean private RechnungsVorschlagService rechnungsVorschlagService;
    @MockitoBean private KettenVorschlagService kettenVorschlagService;
    @MockitoBean private BestellungsUebersichtService bestellungsUebersichtService;
    @MockitoBean private org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService zuordnungService;
    @MockitoBean private org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService zugriffService;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;

    @org.junit.jupiter.api.BeforeEach
    void alleTypenSichtbar() {
        // Standard: angemeldet, alle Dokumenttypen sichtbar. Die Rechte-Fälle stehen weiter unten.
        given(zugriffService.sichtbareTypen(any(), any())).willReturn(java.util.Optional.of(
                java.util.EnumSet.allOf(LieferantDokumentTyp.class)));
        given(zugriffService.istSichtbar(any(), any())).willReturn(true);
    }

    @Test
    @DisplayName("Übersicht ohne Anmeldung: 401")
    void uebersichtOhneLogin() throws Exception {
        mockMvc.perform(get("/api/bestellungen-uebersicht")).andExpect(status().isUnauthorized());
        verifyNoInteractions(bestellungsUebersichtService);
    }

    @Test
    @WithMockUser
    @DisplayName("Übersicht: Standard 25 je Gruppe, Anzahl begrenzt, Suche wird durchgereicht, zu lange Suche 400")
    void uebersichtMehrLadenUndSuche() throws Exception {
        mockMvc.perform(get("/api/bestellungen-uebersicht")).andExpect(status().isOk());
        org.mockito.Mockito.verify(bestellungsUebersichtService).ladeUebersicht(any(), eq(25), eq(null));

        mockMvc.perform(get("/api/bestellungen-uebersicht").param("anzahl", "999999").param("suche", "<script>x</script>"))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(bestellungsUebersichtService).ladeUebersicht(any(), eq(1000), eq("<script>x</script>"));

        mockMvc.perform(get("/api/bestellungen-uebersicht").param("anzahl", "-5")).andExpect(status().isOk());
        org.mockito.Mockito.verify(bestellungsUebersichtService).ladeUebersicht(any(), eq(1), eq(null));

        // ein Zeichen grenzt nichts sinnvoll ein: wie ohne Suche
        mockMvc.perform(get("/api/bestellungen-uebersicht").param("suche", " x ")).andExpect(status().isOk());
        org.mockito.Mockito.verify(bestellungsUebersichtService, org.mockito.Mockito.times(2))
                .ladeUebersicht(any(), eq(25), eq(null));

        mockMvc.perform(get("/api/bestellungen-uebersicht").param("anzahl", "abc")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/bestellungen-uebersicht").param("suche", "x".repeat(201)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Der Suchbegriff ist zu lang (höchstens 200 Zeichen)."));
    }

    private static final String ABHAENGEN = "/api/bestellungen-uebersicht/abhaengen";

    @Test
    @DisplayName("Abhängen ohne Anmeldung: 401")
    void abhaengenOhneLogin() throws Exception {
        mockMvc.perform(post(ABHAENGEN).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"dokumentId\": 5}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(rechnungsVorschlagService);
    }

    @Test
    @WithMockUser
    @DisplayName("Abhängen ohne CSRF-Token: 403")
    void abhaengenOhneCsrf() throws Exception {
        mockMvc.perform(post(ABHAENGEN).contentType(MediaType.APPLICATION_JSON).content("{\"dokumentId\": 5}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(rechnungsVorschlagService);
    }

    @Test
    @WithMockUser
    @DisplayName("Abhängen angemeldet mit CSRF: 200")
    void abhaengenErlaubt() throws Exception {
        given(rechnungsVorschlagService.haengeAb(eq(5L), any())).willReturn(2);

        mockMvc.perform(post(ABHAENGEN).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"dokumentId\": 5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geloest").value(2));
    }

    @Test
    @WithMockUser
    @DisplayName("Abhängen mit ungültiger ID: 400")
    void abhaengenUngueltigeId() throws Exception {
        mockMvc.perform(post(ABHAENGEN).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"dokumentId\": -1}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(rechnungsVorschlagService);
    }

    // ------------------------------------------------------------ Dokumentrechte

    private static final String BASIS = "/api/bestellungen-uebersicht";

    private void nurSichtbar(LieferantDokumentTyp... typen) {
        given(zugriffService.sichtbareTypen(any(), any())).willReturn(java.util.Optional.of(
                java.util.EnumSet.copyOf(java.util.List.of(typen))));
    }

    @Test
    @WithMockUser
    @DisplayName("Abhängen eines nicht sichtbaren Dokuments: 404, nichts wird gelöst")
    void abhaengenNichtSichtbar() throws Exception {
        given(zugriffService.istSichtbar(eq(5L), any())).willReturn(false);

        mockMvc.perform(post(ABHAENGEN).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"dokumentId\": 5}"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(rechnungsVorschlagService);
    }

    // ------------------------------------------------- Dokument zur Kette hinzufügen

    private static final String KETTE_VERKNUEPFEN = BASIS + "/ketten-verknuepfen";
    private static final String KETTE_VORSCHLAEGE = BASIS + "/ketten-vorschlaege";

    @Test
    @DisplayName("Kette verknüpfen ohne Anmeldung: 401")
    void ketteVerknuepfenOhneLogin() throws Exception {
        mockMvc.perform(post(KETTE_VERKNUEPFEN).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"kettenDokumentId\": 10, \"dokumentId\": 20}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(kettenVorschlagService);
    }

    @Test
    @WithMockUser
    @DisplayName("Kette verknüpfen ohne CSRF-Token: 403")
    void ketteVerknuepfenOhneCsrf() throws Exception {
        mockMvc.perform(post(KETTE_VERKNUEPFEN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"kettenDokumentId\": 10, \"dokumentId\": 20}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(kettenVorschlagService);
    }

    @Test
    @WithMockUser
    @DisplayName("Kette verknüpfen: sichtbar -> 200, nicht sichtbar -> 404")
    void ketteVerknuepfenSichtbarkeit() throws Exception {
        given(zugriffService.istSichtbar(eq(10L), any())).willReturn(true);
        given(zugriffService.istSichtbar(eq(20L), any())).willReturn(true);
        mockMvc.perform(post(KETTE_VERKNUEPFEN).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"kettenDokumentId\": 10, \"dokumentId\": 20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        org.mockito.Mockito.verify(kettenVorschlagService).verknuepfe(eq(10L), eq(20L), any());

        given(zugriffService.istSichtbar(eq(20L), any())).willReturn(false);
        mockMvc.perform(post(KETTE_VERKNUEPFEN).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"kettenDokumentId\": 10, \"dokumentId\": 20}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser
    @DisplayName("Kette verknüpfen: unpassende Arten -> 400 mit verständlicher Meldung; ungültige IDs -> 400")
    void ketteVerknuepfenAbgelehnt() throws Exception {
        given(zugriffService.istSichtbar(any(), any())).willReturn(true);
        org.mockito.Mockito.doThrow(new org.example.kalkulationsprogramm.service.BelegAbgelehntException(
                "Rechnung und Angebot lassen sich nicht direkt verbinden."))
                .when(kettenVorschlagService).verknuepfe(eq(10L), eq(20L), any());

        mockMvc.perform(post(KETTE_VERKNUEPFEN).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"kettenDokumentId\": 10, \"dokumentId\": 20}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Rechnung und Angebot lassen sich nicht direkt verbinden."));

        for (String body : new String[] { "{\"kettenDokumentId\": 0, \"dokumentId\": 20}",
                "{\"kettenDokumentId\": 10, \"dokumentId\": -1}", "{\"kettenDokumentId\": 10}",
                "{\"kettenDokumentId\": \"'; DROP TABLE x; --\", \"dokumentId\": 20}" }) {
            mockMvc.perform(post(KETTE_VERKNUEPFEN).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("Ketten-Vorschläge ohne Anmeldung: 401")
    void ketteVorschlaegeOhneLogin() throws Exception {
        mockMvc.perform(get(KETTE_VORSCHLAEGE).param("dokumentIds", "1"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(bestellungsUebersichtService);
    }

    @Test
    @WithMockUser
    @DisplayName("Ketten-Vorschläge: gültig -> 200, ungültige IDs/Art -> 400, nichts sichtbar -> 404")
    void ketteVorschlaege() throws Exception {
        given(bestellungsUebersichtService.kettenVorschlaege(any(), eq(false), eq(LieferantDokumentTyp.WERKSTOFFZEUGNIS), any()))
                .willReturn(java.util.Optional.of(java.util.List.of()));
        mockMvc.perform(get(KETTE_VORSCHLAEGE).param("dokumentIds", "1").param("typ", "WERKSTOFFZEUGNIS"))
                .andExpect(status().isOk());

        mockMvc.perform(get(KETTE_VORSCHLAEGE).param("dokumentIds", "0")).andExpect(status().isBadRequest());
        mockMvc.perform(get(KETTE_VORSCHLAEGE).param("dokumentIds", String.valueOf(Long.MAX_VALUE)).param("typ", "SONSTIG"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(KETTE_VORSCHLAEGE).param("dokumentIds", "1").param("typ", "<script>alert(1)</script>"))
                .andExpect(status().isBadRequest());

        given(bestellungsUebersichtService.kettenVorschlaege(any(), eq(false), eq(null), any()))
                .willReturn(java.util.Optional.empty());
        mockMvc.perform(get(KETTE_VORSCHLAEGE).param("dokumentIds", "99")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser
    @DisplayName("Rechnung verknüpfen: Bestell- oder Rechnungsdokument nicht sichtbar -> 404")
    void verknuepfenNichtSichtbar() throws Exception {
        given(zugriffService.istSichtbar(eq(10L), any())).willReturn(true);
        given(zugriffService.istSichtbar(eq(20L), any())).willReturn(false);

        mockMvc.perform(post(BASIS + "/rechnung-verknuepfen").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"bestellDokumentId\": 10, \"rechnungDokumentId\": 20}"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(rechnungsVorschlagService);
    }

    @Test
    @WithMockUser
    @DisplayName("Ausblenden/Einblenden berührt nur sichtbare Dokumente der Kette")
    void ausblendenNurSichtbare() throws Exception {
        nurSichtbar(LieferantDokumentTyp.LIEFERSCHEIN);
        LieferantDokument lieferschein = new LieferantDokument();
        lieferschein.setId(1L);
        lieferschein.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        LieferantDokument rechnung = new LieferantDokument();
        rechnung.setId(2L);
        rechnung.setTyp(LieferantDokumentTyp.RECHNUNG);
        given(dokumentRepository.findAllById(any())).willReturn(java.util.List.of(lieferschein, rechnung));

        mockMvc.perform(post(BASIS + "/ausblenden").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"dokumentIds\": [1, 2]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geaendert").value(1));

        org.assertj.core.api.Assertions.assertThat(lieferschein.isAusgeblendet()).isTrue();
        org.assertj.core.api.Assertions.assertThat(rechnung.isAusgeblendet()).isFalse();
    }

    @Test
    @WithMockUser
    @DisplayName("Zuordnen, Lagerbestellung und Zuordnung aufheben: nicht sichtbares Dokument wird abgewiesen")
    void zuordnungenNichtSichtbar() throws Exception {
        given(zugriffService.istSichtbar(any(), any())).willReturn(false);
        nurSichtbar(LieferantDokumentTyp.LIEFERSCHEIN);
        given(geschaeftsdokumentRepository.findById(5L)).willReturn(java.util.Optional.of(
                gdMitTyp(5L, LieferantDokumentTyp.RECHNUNG)));

        mockMvc.perform(post(BASIS + "/zuordnen").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"geschaeftsdokumentId\": 5, \"projektAnteile\": []}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(BASIS + "/lagerbestellung/5").with(csrf()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete(BASIS + "/zuordnung/5").with(csrf()))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(zuordnungService);
        org.mockito.Mockito.verify(geschaeftsdokumentRepository, org.mockito.Mockito.never()).save(any());
    }

    private static org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument gdMitTyp(long id,
            LieferantDokumentTyp typ) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(id);
        dokument.setTyp(typ);
        var gd = new org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument();
        gd.setId(id);
        gd.setDokument(dokument);
        return gd;
    }

    private static RequestPostProcessor csrf() {
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf();
    }
}
