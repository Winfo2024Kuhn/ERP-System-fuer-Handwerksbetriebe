package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferungStand;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.WareneingangVerlaufArt;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Eintrag;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.KlaerungEingabe;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Nachweis;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Zahl;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Zeile;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.wareneingang.KontrolleBerichtigung;
import org.example.kalkulationsprogramm.service.wareneingang.MangelKlaerung;
import org.example.kalkulationsprogramm.service.wareneingang.NachweisAbfrage;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangListe;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

/** Rechte, Grenzen und Fehlermeldungen von {@code /api/bestellungen-uebersicht/wareneingang}. Nur Dummy-Daten. */
@WebMvcTest(controllers = WareneingangBueroController.class)
@Import({ SecurityConfig.class, WareneingangBueroSecurityTest.EchteFilterBeans.class })
class WareneingangBueroSecurityTest {

    private static final String PFAD = "/api/bestellungen-uebersicht/wareneingang";
    private static final String KLAERUNG = "{\"version\":3,\"ergebnis\":\"NACHGELIEFERT\",\"bemerkung\":null}";
    private static final String BERICHTIGUNG = "{\"version\":3,\"grund\":\"Nachgezählt\","
            + "\"positionen\":[{\"id\":1,\"angekommen\":10,\"mangel\":null,\"bemerkung\":null}]}";

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private WareneingangListe liste;
    @MockitoBean private NachweisAbfrage nachweise;
    @MockitoBean private MangelKlaerung klaerung;
    @MockitoBean private KontrolleBerichtigung berichtigung;
    @MockitoBean private LieferantDokumentZugriffService zugriffService;
    @MockitoBean private AngemeldeterMitarbeiterService angemeldet;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private FrontendUserProfileRepository frontendUserProfileRepository;

    static Stream<MockHttpServletRequestBuilder> lesen() {
        return Stream.of(get(PFAD), get(PFAD + "/zahl"), get(PFAD + "/7"),
                get(PFAD + "/7/verlauf"));
    }

    static Stream<MockHttpServletRequestBuilder> schreiben() {
        return Stream.of(post(PFAD + "/7/klaerung").contentType(MediaType.APPLICATION_JSON).content(KLAERUNG),
                put(PFAD + "/7/kontrolle").contentType(MediaType.APPLICATION_JSON).content(BERICHTIGUNG));
    }

    static Stream<MockHttpServletRequestBuilder> alle() {
        return Stream.concat(lesen(), schreiben());
    }

    @BeforeEach
    void erikaDarfAlles() {
        given(zugriffService.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)));
        Mitarbeiter erika = new Mitarbeiter();
        erika.setId(2L);
        given(angemeldet.bearbeiter(any())).willReturn(erika);
        given(angemeldet.handelnderMitarbeiter(any())).willReturn(Optional.of(erika));
        given(liste.liste(any(), any(), any(), any())).willReturn(new Seite<>(List.of(), 0, 0, 25));
        given(liste.zahl()).willReturn(new Zahl(3, true));
        given(nachweise.lade(any(), any(), any(), anyBoolean())).willReturn(nachweis());
        given(nachweise.verlauf(any(), any())).willReturn(new Seite<>(List.of(), 0, 0, 100));
    }

    private static Nachweis nachweis() {
        return new Nachweis(new Zeile(7L, 1L, "<script>alert(1)</script>", "LS-1", null,
                LocalDateTime.of(2026, 12, 30, 9, 0), LieferungStand.GEKLAERT, null, null, List.of(), 0), null, null,
                List.of(), List.of(), List.of(), List.of(), 0, true, false);
    }

    private void nichtsGeschehen() {
        verifyNoInteractions(liste, nachweise, klaerung, berichtigung);
    }

    @ParameterizedTest
    @MethodSource("alle")
    @DisplayName("Ohne Anmeldung: 401")
    void ohneAnmeldung(MockHttpServletRequestBuilder anfrage) throws Exception {
        mockMvc.perform(anfrage.with(csrf())).andExpect(status().isUnauthorized());
        nichtsGeschehen();
    }

    @ParameterizedTest
    @MethodSource("schreiben")
    @WithMockUser
    @DisplayName("Ohne CSRF-Token: 403")
    void ohneCsrf(MockHttpServletRequestBuilder anfrage) throws Exception {
        mockMvc.perform(anfrage).andExpect(status().isForbidden());
        nichtsGeschehen();
    }

    @ParameterizedTest
    @MethodSource("alle")
    @WithMockUser
    @DisplayName("Angemeldet, aber ohne gültigen Zugang: 401")
    void ohneZugang(MockHttpServletRequestBuilder anfrage) throws Exception {
        given(zugriffService.sichtbareTypen(any(), any())).willReturn(Optional.empty());
        mockMvc.perform(anfrage.with(csrf())).andExpect(status().isUnauthorized());
        nichtsGeschehen();
    }

    @ParameterizedTest
    @MethodSource("alle")
    @WithMockUser
    @DisplayName("Darf keine Lieferscheine sehen: 403 mit Meldung")
    void ohneLieferscheine(MockHttpServletRequestBuilder anfrage) throws Exception {
        given(zugriffService.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.RECHNUNG)));
        mockMvc.perform(anfrage.with(csrf())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Du darfst keine Lieferscheine sehen."));
        nichtsGeschehen();
    }

    @ParameterizedTest
    @MethodSource("schreiben")
    @WithMockUser
    @DisplayName("Ohne zugeordneten Mitarbeiter: 403, denn im Verlauf muss ein Name stehen")
    void ohneMitarbeiter(MockHttpServletRequestBuilder anfrage) throws Exception {
        given(angemeldet.bearbeiter(any())).willThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Kein Name."));
        mockMvc.perform(anfrage.with(csrf())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Kein Name."));
        nichtsGeschehen();
    }

    @Test
    @WithMockUser
    @DisplayName("Ansehen geht ohne zugeordneten Mitarbeiter, nur nicht bearbeiten; der Service bekommt die Rechte")
    void ansehenOhneMitarbeiter() throws Exception {
        given(angemeldet.handelnderMitarbeiter(any())).willReturn(Optional.empty());
        Set<LieferantDokumentTyp> sichtbar = EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN);
        given(zugriffService.sichtbareTypen(any(), any())).willReturn(Optional.of(sichtbar));

        mockMvc.perform(get(PFAD + "/7").param("projektId", "4")).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.lieferung.lieferantName").value("<script>alert(1)</script>"));
        verify(nachweise).lade(7L, 4L, sichtbar, false);
    }

    @Test
    @WithMockUser
    @DisplayName("Filter kommen unverändert an, höchstens 100 je Seite, nie eine negative Seite")
    void filterUndGrenzen() throws Exception {
        mockMvc.perform(get(PFAD).param("stand", "TEILLIEFERUNG").param("suche", "'; DROP TABLE x; --")
                .param("projektId", "-1").param("groesse", "100000").param("seite", "-1")).andExpect(status().isOk());
        mockMvc.perform(get(PFAD).param("stand", "")).andExpect(status().isOk());

        ArgumentCaptor<Pageable> seiten = ArgumentCaptor.forClass(Pageable.class);
        verify(liste).liste(eq(LieferungStand.TEILLIEFERUNG), eq("'; DROP TABLE x; --"), eq(-1L), seiten.capture());
        verify(liste).liste(eq(null), eq(null), eq(null), seiten.capture());
        assertThat(seiten.getAllValues()).extracting(Pageable::getPageSize).containsExactly(100, 25);
        assertThat(seiten.getAllValues()).extracting(Pageable::getPageNumber).containsOnly(0);
    }

    @ParameterizedTest
    @ValueSource(strings = { "offen", "GEKLAERT'; --", "<script>alert(1)</script>" })
    @WithMockUser
    @DisplayName("Unbekannter Stand: 400, die Eingabe steht nicht in der Meldung")
    void unbekannterStand(String stand) throws Exception {
        mockMvc.perform(get(PFAD).param("stand", stand)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Diesen Stand gibt es nicht."));
        nichtsGeschehen();
    }

    @Test
    @WithMockUser
    @DisplayName("Suche über 200 Zeichen: 400")
    void zuLangeSuche() throws Exception {
        mockMvc.perform(get(PFAD).param("suche", "x".repeat(201))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Der Suchbegriff ist zu lang (höchstens 200 Zeichen)."));
        nichtsGeschehen();
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-1", "9223372036854775807" })
    @WithMockUser
    @DisplayName("Gibt es die Lieferung nicht: 404 bei jedem Aufruf")
    void unbekannt(String id) throws Exception {
        var fehlt = new ResponseStatusException(HttpStatus.NOT_FOUND, "Fehlt.");
        given(nachweise.lade(any(), any(), any(), anyBoolean())).willThrow(fehlt);
        given(nachweise.verlauf(any(), any())).willThrow(fehlt);
        doThrow(fehlt).when(klaerung).klaere(anyLong(), anyLong(), any());
        doThrow(fehlt).when(berichtigung).berichtige(anyLong(), anyLong(), any());

        mockMvc.perform(get(PFAD + "/" + id)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Fehlt."));
        mockMvc.perform(get(PFAD + "/" + id + "/verlauf")).andExpect(status().isNotFound());
        mockMvc.perform(post(PFAD + "/" + id + "/klaerung").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(KLAERUNG)).andExpect(status().isNotFound());
        mockMvc.perform(put(PFAD + "/" + id + "/kontrolle").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(BERICHTIGUNG)).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser
    @DisplayName("Keine Zahl als ID, kein oder kaputter Inhalt: 400")
    void ungueltigeAnfragen() throws Exception {
        mockMvc.perform(get(PFAD + "/abc")).andExpect(status().isBadRequest());
        mockMvc.perform(get(PFAD + "/abc/verlauf")).andExpect(status().isBadRequest());
        mockMvc.perform(get(PFAD + "/7/verlauf").param("seite", "' OR 1=1")).andExpect(status().isBadRequest());
        for (String inhalt : List.of("", "{", "{\"version\":\"x\"}")) {
            mockMvc.perform(post(PFAD + "/7/klaerung").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content(inhalt)).andExpect(status().isBadRequest());
            mockMvc.perform(put(PFAD + "/7/kontrolle").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content(inhalt)).andExpect(status().isBadRequest());
        }
        nichtsGeschehen();
    }

    @Test
    @WithMockUser
    @DisplayName("Klären und berichtigen antworten mit dem neuen Nachweis; der Name kommt nie aus der Anfrage")
    void schreibenUndNeuLaden() throws Exception {
        mockMvc.perform(post(PFAD + "/7/klaerung").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":3,\"ergebnis\":\"NACHGELIEFERT\",\"mitarbeiterId\":99}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.lieferung.stand").value("GEKLAERT"));
        verify(klaerung).klaere(7L, 2L, new KlaerungEingabe(3L, "NACHGELIEFERT", null));

        mockMvc.perform(put(PFAD + "/7/kontrolle").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(BERICHTIGUNG)).andExpect(status().isOk()).andExpect(jsonPath("$.lieferung.id").value(7));
        verify(berichtigung).berichtige(eq(7L), eq(2L), any());
        verify(nachweise, times(2)).lade(eq(7L), eq(null), any(), eq(true));
    }

    @Test
    @WithMockUser
    @DisplayName("Verlauf: ab der ersten Seite, höchstens 100 je Seite, Texte unverändert als JSON")
    void verlaufInSeiten() throws Exception {
        given(nachweise.verlauf(any(), any())).willReturn(new Seite<>(List.of(new Eintrag(4L,
                LocalDateTime.of(2026, 12, 30, 9, 0), "Erika Mustermann", WareneingangVerlaufArt.BERICHTIGT,
                "<script>alert(1)</script>")), 101, 1, 100));
        mockMvc.perform(get(PFAD + "/7/verlauf").param("seite", "-1").param("groesse", "100000"))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.gesamt").value(101))
                .andExpect(jsonPath("$.eintraege[0].text").value("<script>alert(1)</script>"));
        mockMvc.perform(get(PFAD + "/7/verlauf")).andExpect(status().isOk());

        verify(nachweise, times(2)).verlauf(7L, PageRequest.of(0, 100));
    }

    @ParameterizedTest
    @MethodSource("alle")
    @WithMockUser
    @DisplayName("Ein Anmelde-Code der Handy-App in der Adresse zählt hier nicht")
    void codeInDerAdresse(MockHttpServletRequestBuilder anfrage) throws Exception {
        mockMvc.perform(anfrage.with(csrf()).param("token", "fremder-code")).andExpect(status().isOk());
        verify(zugriffService).sichtbareTypen(isNull(), any());
    }

    @Test
    @WithMockUser
    @DisplayName("Zahl am Tab")
    void zahl() throws Exception {
        mockMvc.perform(get(PFAD + "/zahl")).andExpect(status().isOk())
                .andExpect(jsonPath("$.zuTun").value(3)).andExpect(jsonPath("$.erweitert").value(true));
    }
}
