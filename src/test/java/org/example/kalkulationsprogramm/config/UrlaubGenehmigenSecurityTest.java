package org.example.kalkulationsprogramm.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.controller.AbwesenheitController;
import org.example.kalkulationsprogramm.controller.MeinUrlaubController;
import org.example.kalkulationsprogramm.controller.UrlaubsantragController;
import org.example.kalkulationsprogramm.controller.UrlaubsrueckzugController;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.dto.AntragDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.UrlaubsentscheidungDto;
import org.example.kalkulationsprogramm.dto.meinurlaub.MeinAntragDto;
import org.example.kalkulationsprogramm.dto.meinurlaub.Rueckzug;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.AbwesenheitService;
import org.example.kalkulationsprogramm.service.UrlaubsantragService;
import org.example.kalkulationsprogramm.service.UrlaubsrueckzugService;
import org.example.kalkulationsprogramm.service.ZeiterfassungSichtbarkeitService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.example.kalkulationsprogramm.service.meinurlaub.MeinUrlaubService;
import org.example.kalkulationsprogramm.service.teamkalender.TeamAbwesenheiten;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** Am PC genehmigen und eintragen nur Admins, auch wenn jemand die Zeiterfassung sehen darf. Das Handy erreicht nur Eigenes. */
@WebMvcTest(controllers = { UrlaubsantragController.class, UrlaubsrueckzugController.class, AbwesenheitController.class,
        MeinUrlaubController.class },
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({ SecurityConfig.class, UrlaubGenehmigenSecurityTest.FilterBeans.class })
class UrlaubGenehmigenSecurityTest {

    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";
    private static final String NUR_ADMIN = "Anträge genehmigen darf nur ein Admin.";
    private static final String KEIN_DIREKTEINTRAG =
            "Abwesenheiten trägt nur ein Admin ein. Deinen Urlaub beantragst du unter Urlaubsanträge.";

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private AnmeldeCodes anmeldeCodes;
    @MockitoBean private ZeiterfassungSichtbarkeitService zeiterfassung;
    @MockitoBean private UrlaubsantragService antraege;
    @MockitoBean private UrlaubsrueckzugService rueckzuege;
    @MockitoBean private AbwesenheitService abwesenheiten;
    @MockitoBean private TeamAbwesenheiten team;
    @MockitoBean private MeinUrlaubService meinUrlaub;

    @TestConfiguration
    static class FilterBeans {
        @Bean CloudflareAccessJwtFilter cloudflareAccessJwtFilter() { return new CloudflareAccessJwtFilter(); }
    }

    @BeforeEach
    void grunddaten() {
        SitzungsRechteImTest.rechteUnveraendert(users);
        when(zeiterfassung.darfZeiterfassungSehen(any())).thenReturn(true);
        Mitarbeiter handy = new Mitarbeiter();
        handy.setId(7L);
        handy.setAktiv(true);
        when(anmeldeCodes.findeAktiven(TOKEN)).thenReturn(Optional.of(handy));
        when(rueckzuege.liste(anyInt(), anyInt())).thenReturn(new Seite<>(List.of(), 0, 0, 25));
    }

    private static FrontendUserPrincipal pc(FrontendUserRole rolle) {
        return new FrontendUserPrincipal(70L, "max", "Max Mustermann", "", true, Set.of(rolle));
    }

    @ParameterizedTest
    @CsvSource({ "GET,/api/urlaub/antraege", "GET,/api/urlaub/antraege?mitarbeiterId=8", "POST,/api/urlaub/antraege",
            "PUT,/api/urlaub/antraege/42/approve", "PUT,/api/urlaub/antraege/42/reject", "PUT,/api/urlaub/antraege/42/storno",
            "PUT,/api/urlaub/antraege/42/entscheidung-gesehen", "GET,/api/urlaub/antraege/rueckzuege",
            "GET,/api/urlaub/antraege/neue-entscheidungen?mitarbeiterId=8", "GET,/api/urlaub/antraege/seite?status=OFFEN",
            "PUT,/api/urlaub/antraege/42/rueckzug/genehmigen", "PUT,/api/urlaub/antraege/42/rueckzug/ablehnen" })
    @DisplayName("Ohne Admin-Recht, aber mit Zeiterfassungs-Recht: 403")
    void genehmigenNurAdmin(String methode, String pfad) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(methode), pfad).with(user(pc(FrontendUserRole.USER))).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"mitarbeiterId\":8,\"von\":\"2026-12-23\",\"bis\":\"2026-12-24\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(NUR_ADMIN));
        verifyNoInteractions(antraege, rueckzuege);
    }

    @ParameterizedTest
    @CsvSource({ "POST,/api/abwesenheit", "DELETE,/api/abwesenheit/3" })
    @DisplayName("Direkt eintragen und löschen: nur Admins")
    void eintragenNurAdmin(String methode, String pfad) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(methode), pfad).with(user(pc(FrontendUserRole.USER))).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"mitarbeiterId\":8,\"datum\":\"2026-12-24\",\"typ\":\"URLAUB\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(KEIN_DIREKTEINTRAG));
        verifyNoInteractions(abwesenheiten);
    }

    @Test
    @DisplayName("Auch ohne Zeiterfassungs-Recht nennt die Meldung den Admin, nicht die ausgeblendete Zeiterfassung")
    void ohneZeiterfassungsRecht() throws Exception {
        when(zeiterfassung.darfZeiterfassungSehen(any())).thenReturn(false);
        mvc.perform(get("/api/urlaub/antraege").with(user(pc(FrontendUserRole.USER)))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(NUR_ADMIN));
    }

    @Test
    @DisplayName("Admin darf alles davon")
    void adminDarf() throws Exception {
        var admin = user(pc(FrontendUserRole.ADMIN));
        when(antraege.approveAntrag(42L, null)).thenReturn(new Urlaubsantrag());
        mvc.perform(get("/api/urlaub/antraege/neue-entscheidungen?mitarbeiterId=8").with(admin)).andExpect(status().isOk());
        mvc.perform(put("/api/urlaub/antraege/42/approve").with(admin).with(csrf())).andExpect(status().isOk());
        mvc.perform(put("/api/urlaub/antraege/42/approve?urlaubZurueck=true").with(admin).with(csrf()));
        verify(antraege).approveAntrag(42L, true);
        mvc.perform(put("/api/urlaub/antraege/42/approve?urlaubZurueck=<script>").with(admin).with(csrf())).andExpect(status().isBadRequest());
        when(antraege.approveAntrag(43L, null)).thenThrow(new UngueltigeEingabeException("Attest fehlt."));
        mvc.perform(put("/api/urlaub/antraege/43/approve").with(admin).with(csrf())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Attest fehlt."));
        mvc.perform(get("/api/urlaub/antraege/rueckzuege?seite=2&groesse=10").with(admin)).andExpect(status().isOk());
        verify(rueckzuege).liste(2, 10);
        mvc.perform(put("/api/urlaub/antraege/42/rueckzug/genehmigen").with(admin).with(csrf())).andExpect(status().isNoContent());
        verify(rueckzuege).genehmigen(42L);
        mvc.perform(put("/api/urlaub/antraege/42/rueckzug/ablehnen").with(admin).with(csrf())).andExpect(status().isNoContent());
        verify(rueckzuege).ablehnen(42L);
        mvc.perform(request(HttpMethod.DELETE, "/api/abwesenheit/3").with(admin).with(csrf())).andExpect(status().isNoContent());

        org.mockito.Mockito.doThrow(new UngueltigeEingabeException("Für diesen Antrag ist kein Zurückziehen beantragt."))
                .when(rueckzuege).genehmigen(43L);
        mvc.perform(put("/api/urlaub/antraege/43/rueckzug/genehmigen").with(admin).with(csrf())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Für diesen Antrag ist kein Zurückziehen beantragt."));
        mvc.perform(put("/api/urlaub/antraege/{id}/rueckzug/genehmigen", "1' OR 1=1 --").with(admin).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/urlaub/antraege/42/rueckzug/genehmigen").with(admin)).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Admin am PC: Anträge aller Mitarbeiter seitenweise nach Status; Status fehlt oder ist unbekannt: 400")
    void adminSeite() throws Exception {
        var admin = user(pc(FrontendUserRole.ADMIN));
        when(antraege.antraege(Urlaubsantrag.Status.OFFEN, 0, 25)).thenReturn(new Seite<>(List.of(new AntragDto(42L, 8L,
                "Erika Musterfrau", null, Urlaubsantrag.Typ.URLAUB, LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 24), null,
                Urlaubsantrag.Status.OFFEN, false, 3)), 31, 0, 25));
        mvc.perform(get("/api/urlaub/antraege/seite?status=OFFEN").with(admin)).andExpect(status().isOk())
                .andExpect(content().json("""
                        {"eintraege":[{"id":42,"mitarbeiterId":8,"mitarbeiterName":"Erika Musterfrau","jahresUrlaub":null,"typ":"URLAUB",
                        "von":"2026-12-23","bis":"2026-12-24","bemerkung":null,"status":"OFFEN","rueckzugBeantragt":false,
                        "urlaubstageImZeitraum":3}],
                        "gesamt":31,"seite":0,"seitenGroesse":25}""", JsonCompareMode.STRICT));
        mvc.perform(get("/api/urlaub/antraege/seite?status=STORNIERT&seite=2&groesse=5000").with(admin)).andExpect(status().isOk());
        verify(antraege).antraege(Urlaubsantrag.Status.STORNIERT, 2, 5000);

        for (String status : List.of("", "?status=", "?status=ALLE", "?status=OFFEN' OR '1'='1", "?status=<script>")) {
            mvc.perform(get("/api/urlaub/antraege/seite" + status).with(admin)).andExpect(status().isBadRequest());
        }
        verify(antraege, times(2)).antraege(any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("Die alte, unbegrenzte Liste gibt es am PC nicht mehr, auch nicht für Admins")
    void alteListeAmPcGesperrt() throws Exception {
        for (String filter : List.of("", "?status=OFFEN", "?mitarbeiterId=8", "?mitarbeiterId=8&jahr=2026")) {
            mvc.perform(get("/api/urlaub/antraege" + filter).with(user(pc(FrontendUserRole.ADMIN)))).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Diese Liste gibt es nur in der Handy-App."));
        }
        verifyNoInteractions(antraege);
    }

    @Test
    @DisplayName("Ohne Anmeldung 401")
    void anonym() throws Exception {
        mvc.perform(get("/api/urlaub/antraege/rueckzuege")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/urlaub/antraege/seite?status=OFFEN")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/urlaub/antraege/42/rueckzug/genehmigen").with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/mein-urlaub/antraege")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Handy, vorhandene Wege unverändert: Antwort ohne Rückzugs-Felder, alter Storno-Weg wie bisher")
    void handyBisher() throws Exception {
        Urlaubsantrag a = new Urlaubsantrag();
        a.setId(42L);
        a.setRueckzugBeantragtAm(LocalDateTime.of(2026, 12, 1, 9, 0));
        a.setRueckzugErgebnis(Urlaubsantrag.RueckzugErgebnis.ABGELEHNT);
        when(antraege.getAntraegeByMitarbeiter(7L)).thenReturn(List.of(a));
        mvc.perform(get("/api/urlaub/antraege").header("X-Auth-Token", TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(42)).andExpect(jsonPath("$[0].rueckzugBeantragtAm").doesNotExist())
                .andExpect(jsonPath("$[0].rueckzugErgebnis").doesNotExist());
        mvc.perform(post("/api/urlaub/antraege").header("X-Auth-Token", TOKEN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"von\":\"2026-12-23\",\"bis\":\"2026-12-24\"}")).andExpect(status().isOk());
        mvc.perform(put("/api/urlaub/antraege/42/storno").header("X-Auth-Token", TOKEN)).andExpect(status().isOk());
        verify(antraege).ziehEigenenAntragZurueck(42L, 7L);
        mvc.perform(put("/api/urlaub/antraege/42/entscheidung-gesehen").header("X-Auth-Token", TOKEN)).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Handy: Entscheidung über den Rückzug steht in den neuen Entscheidungen")
    void handyRueckzugErgebnis() throws Exception {
        when(antraege.neueEntscheidungen(7L)).thenReturn(List.of(new UrlaubsentscheidungDto(42L, Urlaubsantrag.Typ.URLAUB,
                Urlaubsantrag.Status.GENEHMIGT, LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 24), LocalDateTime.of(2026, 12, 1, 9, 0),
                Urlaubsantrag.RueckzugErgebnis.ABGELEHNT)));
        mvc.perform(get("/api/urlaub/antraege/neue-entscheidungen?mitarbeiterId=7").header("X-Auth-Token", TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rueckzugErgebnis").value("ABGELEHNT"));
    }

    private static Authentication handy() {
        return argThat(a -> a != null && new MobilePrincipal(7L).equals(a.getPrincipal()));
    }

    @Test
    @DisplayName("Handy: eigene Anträge und Zurückziehen über „Meine Anträge“, der Mitarbeiter kommt aus dem Zugang")
    void handyNeu() throws Exception {
        MeinAntragDto dto = new MeinAntragDto(42L, Urlaubsantrag.Typ.URLAUB, LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 24),
                Urlaubsantrag.Status.GENEHMIGT, null, Rueckzug.BEANTRAGT, false);
        mvc.perform(get("/api/mein-urlaub/antraege?mitarbeiterId=8").header("X-Auth-Token", TOKEN)).andExpect(status().isForbidden());
        verifyNoInteractions(meinUrlaub);
        mvc.perform(get("/api/mein-urlaub/antraege?status=GENEHMIGT").header("X-Auth-Token", TOKEN)).andExpect(status().isOk());
        verify(meinUrlaub).antraege(eq(Urlaubsantrag.Status.GENEHMIGT), eq(0), eq(25), handy());

        when(meinUrlaub.zurueckziehen(eq(42L), handy())).thenReturn(dto);
        when(meinUrlaub.zurueckziehen(eq(43L), handy())).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Antrag nicht gefunden."));
        mvc.perform(post("/api/mein-urlaub/antraege/42/zurueckziehen").header("X-Auth-Token", TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("GENEHMIGT")).andExpect(jsonPath("$.rueckzug").value("BEANTRAGT"));
        mvc.perform(post("/api/mein-urlaub/antraege/43/zurueckziehen").header("X-Auth-Token", TOKEN)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Antrag nicht gefunden."));
    }

    @ParameterizedTest
    @CsvSource({ "GET,/api/urlaub/antraege/seite?status=OFFEN,403", "GET,/api/urlaub/antraege/rueckzuege,403", "PUT,/api/urlaub/antraege/42/rueckzug/genehmigen,403",
            "PUT,/api/urlaub/antraege/42/rueckzug/ablehnen,403", "PUT,/api/urlaub/antraege/42/approve,403",
            "POST,/api/mein-urlaub/antraege,403", "GET,/api/mein-urlaub/antraege/42/zurueckziehen,403",
            "POST,/api/mein-urlaub/antraege/abc/zurueckziehen,403",
            // Diese zwei gehören zur PC-Kette; der Handy-Zugang gilt dort gar nicht.
            "GET,/api/mein-urlaub,401", "GET,/api/mein-urlaub/vorschau?von=2026-12-23&bis=2026-12-24,401" })
    @DisplayName("Handy: alles andere bleibt zu, vor allem das Entscheiden")
    void handyGesperrt(String methode, String pfad, int erwartet) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(methode), pfad).header("X-Auth-Token", TOKEN).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().is(erwartet));
        verifyNoInteractions(antraege, rueckzuege, meinUrlaub);
    }

    @Test
    @DisplayName("PC bei „Meine Anträge“: weiter für jeden, Zurückziehen weiter nur mit CSRF-Token")
    void meinUrlaubAmPc() throws Exception {
        var max = user(pc(FrontendUserRole.USER));
        when(zeiterfassung.darfZeiterfassungSehen(any())).thenReturn(false);
        mvc.perform(get("/api/mein-urlaub/antraege").with(max)).andExpect(status().isOk());
        mvc.perform(post("/api/mein-urlaub/antraege/42/zurueckziehen").with(max)).andExpect(status().isForbidden());
        mvc.perform(post("/api/mein-urlaub/antraege/42/zurueckziehen").with(max).with(csrf())).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Team-Kalender und Abwesenheiten je Mitarbeiter bleiben lesbar wie bisher")
    void lesenUnveraendert() throws Exception {
        var max = user(pc(FrontendUserRole.USER));
        mvc.perform(get("/api/abwesenheit/team?von=2026-12-01&bis=2026-12-31").with(max)).andExpect(status().isOk());
        mvc.perform(get("/api/abwesenheit/mitarbeiter/8").with(max)).andExpect(status().isOk());
    }
}
