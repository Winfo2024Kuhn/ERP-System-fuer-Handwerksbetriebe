package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.controller.DateiStaendeController;
import org.example.kalkulationsprogramm.domain.DateiStaendeFehler;
import org.example.kalkulationsprogramm.domain.DateiStandAnlass;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.dateistaende.DateiStaendeDto;
import org.example.kalkulationsprogramm.dto.dateistaende.DateiStandDto;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.dateistaende.StaendeAnzeige;
import org.example.kalkulationsprogramm.service.dateistaende.StaendeVerwaltung;
import org.example.kalkulationsprogramm.service.dateistaende.StandDownload;
import org.example.kalkulationsprogramm.service.dateistaende.StandWiederherstellung;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** {@code /api/datei-staende} durch die echten Security-Ketten: angemeldete PC-Sitzung ja, Handy-App nie. */
@WebMvcTest(controllers = DateiStaendeController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({ SecurityConfig.class, MobileUrlaubsantragSecurityTest.FilterBeans.class })
class DateiStaendeSecurityTest {

    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";
    private static final String DATEI = "/api/datei-staende/abc.xlsx";
    private static final DateiStaendeDto DTO = new DateiStaendeDto(true, 5, 41L, 205L, 82L, List.of(new DateiStandDto(
            12L, LocalDateTime.of(2026, 12, 29, 14, 30), 41L, true, DateiStandAnlass.GEAENDERT)), DateiStaendeFehler.KEIN_PLATZ);

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private MitarbeiterRepository mitarbeiter;
    @MockitoBean org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @MockitoBean private StaendeAnzeige anzeige;
    @MockitoBean private StaendeVerwaltung verwaltung;
    @MockitoBean private StandWiederherstellung wiederherstellung;
    @MockitoBean private StandDownload download;

    @Test
    void ohneAnmeldungGibt401() throws Exception {
        mvc.perform(get(DATEI)).andExpect(status().isUnauthorized());
        mvc.perform(get(DATEI + "/12/download")).andExpect(status().isUnauthorized());
        verifyNoInteractions(anzeige, download);
    }

    @Test
    void handyAppHatKeinenZugang() throws Exception {
        Mitarbeiter max = new Mitarbeiter();
        max.setId(7L);
        max.setAktiv(true);
        when(anmeldeCodes.findeAktiven(TOKEN)).thenReturn(Optional.of(max));

        mvc.perform(get(DATEI).header("X-Auth-Token", TOKEN)).andExpect(status().isUnauthorized());
        verifyNoInteractions(anzeige);
        assertThat(MobileApiPolicy.allows("GET", DATEI)).isFalse();
        assertThat(MobileApiPolicy.allows("PUT", DATEI)).isFalse();
    }

    @Test
    @WithMockUser
    void aendernOhneCsrfGibt403() throws Exception {
        mvc.perform(put(DATEI).contentType(MediaType.APPLICATION_JSON).content("{\"aktiv\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(DATEI + "/12/wiederherstellen")).andExpect(status().isForbidden());
        verifyNoInteractions(verwaltung, wiederherstellung);
    }

    @Test
    @WithMockUser
    void antwortFolgtDemVertrag() throws Exception {
        when(anzeige.zeige("abc.xlsx")).thenReturn(DTO);

        mvc.perform(get(DATEI)).andExpect(status().isOk()).andExpect(content().json("""
                {"aktiv":true,"maxStaende":5,"dateigroesse":41,"zusatzSpeicherMax":205,"belegterSpeicher":82,"letzterFehler":"KEIN_PLATZ",
                 "staende":[{"id":12,"gespeichertAm":"2026-12-29T14:30:00","dateigroesse":41,"aktuell":true,
                             "anlass":"GEAENDERT"}]}""",
                org.springframework.test.json.JsonCompareMode.STRICT));
        mvc.perform(put(DATEI).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"aktiv\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.maxStaende").value(5));
        verify(verwaltung).schalte("abc.xlsx", false);
        mvc.perform(post(DATEI + "/12/wiederherstellen").with(csrf())).andExpect(status().isOk());
        verify(wiederherstellung).stelleWiederHer("abc.xlsx", 12L);
    }

    @ParameterizedTest
    @ValueSource(strings = { "{}", "{\"aktiv\":null}", "{\"aktiv\":\"<script>alert(1)</script>\"}", "" })
    @WithMockUser
    void ohneGueltigesAktivGibt400(String inhalt) throws Exception {
        mvc.perform(put(DATEI).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(inhalt))
                .andExpect(status().isBadRequest());
        verify(verwaltung, never()).schalte(any(), anyBoolean());
    }

    @Test
    @WithMockUser
    void fehlerKommenAlsMeldungUndTextIstKeineId() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Die Datei ist noch in Excel geöffnet."))
                .when(wiederherstellung).stelleWiederHer("abc.xlsx", 12L);

        mvc.perform(post(DATEI + "/12/wiederherstellen").with(csrf())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Die Datei ist noch in Excel geöffnet."));
        mvc.perform(post(DATEI + "/1;DROP TABLE x/wiederherstellen").with(csrf()))
                .andExpect(status().is4xxClientError());
        mvc.perform(get(DATEI + "/abc/download")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser
    void downloadIstImmerEinAnhang() throws Exception {
        when(download.oeffne("abc.xlsx", 12L)).thenReturn(new StandDownload.Datei(
                "Tür \"A\"\r\nX: 1 (Stand 2026-12-29 14-30).xlsx", 3, new ByteArrayInputStream(new byte[] { 1, 2, 3 })));

        mvc.perform(get(DATEI + "/12/download")).andExpect(status().isOk())
                .andExpect(content().bytes(new byte[] { 1, 2, 3 }))
                .andExpect(header().string("Content-Length", "3"))
                .andExpect(header().string("Content-Type", "application/octet-stream"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", not(containsString("\n"))));
    }
}
