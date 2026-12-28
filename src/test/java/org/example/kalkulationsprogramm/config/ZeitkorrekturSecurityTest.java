package org.example.kalkulationsprogramm.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.controller.ZeitbuchungController;
import org.example.kalkulationsprogramm.controller.ZeitkontoKorrekturController;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.ArbeitsgangRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.ZeitbuchungAuditService;
import org.example.kalkulationsprogramm.service.ZeiterfassungEinstellungService;
import org.example.kalkulationsprogramm.service.ZeiterfassungSichtbarkeitService;
import org.example.kalkulationsprogramm.service.ZeitkontoKorrekturService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.example.kalkulationsprogramm.service.zeitbuchung.ZeitbuchungBearbeitung;
import org.example.kalkulationsprogramm.service.zeitbuchung.ZeitkorrekturRecht;
import org.example.kalkulationsprogramm.service.zeitbuchung.ZeitkorrekturRegel;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Echte Security-Ketten: Ohne Admin-Rolle ändert am PC jeder nur Zeiten von heute, Stunden- und
 * Urlaubskorrekturen nur Admins. Die Uhr steht auf 27.12.2026 23:30 UTC, in Deutschland ist schon der 28.12.
 * Dummy-Daten: Max Mustermann.
 */
@WebMvcTest(controllers = { ZeitbuchungController.class, ZeitkontoKorrekturController.class },
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({ SecurityConfig.class, ZeitbuchungBearbeitung.class, ZeitkorrekturRegel.class,
        ZeiterfassungEinstellungService.class, ZeitkorrekturSecurityTest.Bausteine.class })
class ZeitkorrekturSecurityTest {

    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";
    private static final String REGEL = "/api/zeitverwaltung/zeitkorrektur-regel";
    private static final String BUCHUNGEN = "/api/zeitverwaltung/buchungen";
    private static final String KORREKTUREN = "/api/zeitkonto/korrekturen";
    private static final String NUR_ADMIN_KORREKTUR =
            "Stunden und Urlaubstage korrigieren nur Admins. Bitte melde dich bei einem Admin.";
    private static final String SCHALTER = "zeiterfassung.nachtraegliche-korrektur-erlaubt";

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private AnmeldeCodes anmeldeCodes;
    @MockitoBean private ZeiterfassungSichtbarkeitService sichtbarkeit;
    @MockitoBean private SystemSettingsService settings;
    @MockitoBean private ZeitbuchungRepository buchungen;
    @MockitoBean private MitarbeiterRepository mitarbeiter;
    @MockitoBean private ProjektRepository projekte;
    @MockitoBean private ArbeitsgangStundensatzRepository stundensaetze;
    @MockitoBean private ArbeitsgangRepository arbeitsgaenge;
    @MockitoBean private ZeitbuchungAuditService audit;
    @MockitoBean private MonatsSaldoService monatsSaldo;
    @MockitoBean private AngemeldeterMitarbeiterService angemeldeter;
    @MockitoBean private ZeitkontoKorrekturService korrekturen;

    @TestConfiguration
    static class Bausteine {
        @Bean CloudflareAccessJwtFilter cloudflareAccessJwtFilter() { return new CloudflareAccessJwtFilter(); }
        @Bean Clock clock() { return Clock.fixed(Instant.parse("2026-12-27T23:30:00Z"), ZoneOffset.UTC); }
    }

    @BeforeEach
    void grunddaten() {
        SitzungsRechteImTest.rechteUnveraendert(users);
        given(sichtbarkeit.darfZeiterfassungSehen(any())).willReturn(true);
        given(settings.get(SCHALTER, "false")).willReturn("false");
        Mitarbeiter max = new Mitarbeiter();
        max.setId(3L);
        max.setAktiv(true);
        given(anmeldeCodes.findeAktiven(TOKEN)).willReturn(Optional.of(max));
        given(angemeldeter.bearbeiter(any())).willReturn(max);
        given(mitarbeiter.findById(3L)).willReturn(Optional.of(max));
        given(buchungen.save(any())).willAnswer(inv -> inv.getArgument(0));
        given(buchungen.findById(1L)).willReturn(Optional.of(buchung(max, 27)));
        given(buchungen.findById(2L)).willReturn(Optional.of(buchung(max, 28)));
    }

    private static Zeitbuchung buchung(Mitarbeiter wer, int tag) {
        Zeitbuchung b = new Zeitbuchung();
        b.setId((long) tag);
        b.setMitarbeiter(wer);
        b.setStartZeit(LocalDateTime.of(2026, 12, tag, 8, 0));
        b.setVersion(1);
        return b;
    }

    private static FrontendUserPrincipal pc(FrontendUserRole rolle) {
        return new FrontendUserPrincipal(70L, "max", "Max Mustermann", "", true, Set.of(rolle));
    }

    /** {@code tag} = Tag im Dezember, auf den der neue Beginn fällt (DELETE wertet den Body nicht aus). */
    private static MockHttpServletRequestBuilder aufruf(String methode, String pfad, int tag) {
        return request(HttpMethod.valueOf(methode), pfad).contentType("application/json")
                .content("{\"mitarbeiterId\":3," + (methode.equals("POST") ? "\"projektId\":-1," : "") + "\"typ\":\"PAUSE\",\"aenderungsgrund\":\"Tippfehler\","
                        + "\"nurHeute\":false,\"rolle\":\"ADMIN\",\"startZeit\":\"2026-12-" + tag + "T08:00:00\"}");
    }

    private void nichtsGeaendert() {
        verify(buchungen, never()).save(any());
        verify(buchungen, never()).deleteById(anyLong());
        verifyNoInteractions(audit);
    }

    // ==================== Buchungen ====================

    @ParameterizedTest
    @CsvSource({ "POST,/api/zeitverwaltung/buchungen,27", "POST,/api/zeitverwaltung/buchungen,29",
            "PUT,/api/zeitverwaltung/buchungen/1,28", "PUT,/api/zeitverwaltung/buchungen/2,27",
            "PUT,/api/zeitverwaltung/buchungen/2,29", "DELETE,/api/zeitverwaltung/buchungen/1,28" })
    @DisplayName("Ohne Admin-Rolle: anderer Tag → 403 mit Meldung, nichts gespeichert")
    void andererTagVerboten(String methode, String pfad, int tag) throws Exception {
        mvc.perform(aufruf(methode, pfad, tag).with(user(pc(FrontendUserRole.USER))).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(ZeitkorrekturRecht.NUR_ADMIN));
        nichtsGeaendert();
    }

    @ParameterizedTest
    @CsvSource({ "POST,/api/zeitverwaltung/buchungen", "PUT,/api/zeitverwaltung/buchungen/2",
            "DELETE,/api/zeitverwaltung/buchungen/2" })
    @DisplayName("Ohne Admin-Rolle: heute (deutscher Tag) ist erlaubt")
    void heuteErlaubt(String methode, String pfad) throws Exception {
        mvc.perform(aufruf(methode, pfad, 28).with(user(pc(FrontendUserRole.USER))).with(csrf()))
                .andExpect(status().is2xxSuccessful());
        verify(buchungen).save(any());
    }

    @ParameterizedTest
    @CsvSource({ "ADMIN,false", "USER,true" })
    @DisplayName("Admins immer, andere mit Freigabe: jeder Tag")
    void jederTag(FrontendUserRole rolle, String freigabe) throws Exception {
        given(settings.get(SCHALTER, "false")).willReturn(freigabe);
        for (String[] a : List.of(new String[] { "POST", BUCHUNGEN }, new String[] { "PUT", BUCHUNGEN + "/1" },
                new String[] { "DELETE", BUCHUNGEN + "/1" })) {
            mvc.perform(aufruf(a[0], a[1], 27).with(user(pc(rolle))).with(csrf()))
                    .andExpect(status().is2xxSuccessful());
        }
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MAX_VALUE })
    @DisplayName("Ungültige IDs verhalten sich wie bisher")
    void ungueltigeIds(long id) throws Exception {
        mvc.perform(aufruf("PUT", BUCHUNGEN + "/" + id, 28).with(user(pc(FrontendUserRole.USER))).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(aufruf("DELETE", BUCHUNGEN + "/" + id, 28).with(user(pc(FrontendUserRole.USER))).with(csrf()))
                .andExpect(status().isNoContent());
        verifyNoInteractions(audit);
    }

    @ParameterizedTest
    @CsvSource({ "POST,/api/zeitverwaltung/buchungen", "PUT,/api/zeitverwaltung/buchungen/2",
            "DELETE,/api/zeitverwaltung/buchungen/2", "POST,/api/zeitkonto/korrekturen",
            "PUT,/api/zeitkonto/korrekturen/5", "DELETE,/api/zeitkonto/korrekturen/5" })
    @DisplayName("Ohne Anmeldung 401, ohne CSRF-Schutz 403")
    void anonymUndOhneCsrf(String methode, String pfad) throws Exception {
        mvc.perform(aufruf(methode, pfad, 28).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(aufruf(methode, pfad, 28).with(user(pc(FrontendUserRole.ADMIN)))).andExpect(status().isForbidden());
        nichtsGeaendert();
        verifyNoInteractions(korrekturen);
    }

    // ==================== Regel für die Oberfläche ====================

    @ParameterizedTest
    @CsvSource({ "USER,false,true", "USER,true,false", "ADMIN,false,false", "ADMIN,true,false" })
    void regelJeAufrufer(FrontendUserRole rolle, String freigabe, boolean nurHeute) throws Exception {
        given(settings.get(SCHALTER, "false")).willReturn(freigabe);
        mvc.perform(get(REGEL).with(user(pc(rolle)))).andExpect(status().isOk())
                .andExpect(content().json("{\"heute\":\"2026-12-28\",\"nurHeute\":" + nurHeute + "}",
                        org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    void regelNurMitAnmeldungUndZeiterfassungsRechtUndNieAmHandy() throws Exception {
        mvc.perform(get(REGEL)).andExpect(status().isUnauthorized());
        // Kein Handy-Endpunkt: Der Anmelde-Code zählt hier nicht als Anmeldung.
        mvc.perform(get(REGEL).header("X-Auth-Token", TOKEN)).andExpect(status().isUnauthorized());
        given(sichtbarkeit.darfZeiterfassungSehen(any())).willReturn(false);
        mvc.perform(get(REGEL).with(user(pc(FrontendUserRole.USER)))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(ZeiterfassungZugriffInterceptor.MELDUNG));
    }

    // ==================== Stunden- und Urlaubskorrekturen ====================

    @ParameterizedTest
    @CsvSource({ "POST,/api/zeitkonto/korrekturen,false", "PUT,/api/zeitkonto/korrekturen/5,false",
            "DELETE,/api/zeitkonto/korrekturen/5,false", "POST,/api/zeitkonto/korrekturen,true",
            "PUT,/api/zeitkonto/korrekturen/5,true", "DELETE,/api/zeitkonto/korrekturen/5,true" })
    @DisplayName("Korrekturen ohne Admin-Rolle verboten, egal wie die Einstellung steht")
    void korrekturenNurAdmins(String methode, String pfad, String freigabe) throws Exception {
        given(settings.get(SCHALTER, "false")).willReturn(freigabe);
        mvc.perform(aufruf(methode, pfad, 28).with(user(pc(FrontendUserRole.USER))).with(csrf()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(NUR_ADMIN_KORREKTUR));
        verifyNoInteractions(korrekturen);
    }

    @Test
    void korrekturenAlsAdminErreichbarUndLesenFuerAlleMitRecht() throws Exception {
        mvc.perform(request(HttpMethod.DELETE, KORREKTUREN + "/5").contentType("application/json")
                        .content("{\"stornierungsgrund\":\"Fehler\"}")
                        .with(user(pc(FrontendUserRole.ADMIN))).with(csrf()))
                .andExpect(status().isOk());
        verify(korrekturen).storniereKorrektur(eq(5L), eq(3L), anyString(), any());
        for (String pfad : List.of("/mitarbeiter/3", "/5/historie")) {
            mvc.perform(get(KORREKTUREN + pfad).with(user(pc(FrontendUserRole.USER)))).andExpect(status().isOk());
        }
    }
}
