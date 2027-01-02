package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Set;

import org.example.kalkulationsprogramm.config.ClientIpConfig;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.SperrbarerTyp;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentUpdateDto;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.DokumentFreigabeService;
import org.example.kalkulationsprogramm.service.FreigabeAbloesungService;
import org.example.kalkulationsprogramm.service.dokumentstand.DokumentStandService;
import org.example.kalkulationsprogramm.service.dokumentstand.WiederherstellungsZaehlerPruefung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** Leistungsdatum über die Schnittstelle: ISO-Felder in Anfrage und Antwort, 400 mit {@code message}. */
@WebMvcTest(AusgangsGeschaeftsDokumentController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ ClientIpConfig.class, AusgangsDokumentAnfrageHilfe.class })
class AusgangsGeschaeftsDokumentLeistungsdatumApiTest {

    private static final String PFAD = "/api/ausgangs-dokumente/1";

    @Autowired private MockMvc mvc;
    @MockitoBean private AusgangsGeschaeftsDokumentService service;
    @MockitoBean private DokumentFreigabeService freigabeService;
    @MockitoBean private FreigabeAbloesungService abloesungService;
    @MockitoBean private AusgangsGeschaeftsDokumentAuditService auditService;
    @MockitoBean private DatensatzLockService lockService;
    @MockitoBean private DokumentStandService standService;
    @MockitoBean private WiederherstellungsZaehlerPruefung zaehlerPruefung;

    @BeforeEach
    void sperreGehoertMir() {
        given(lockService.isHeldBy(any(SperrbarerTyp.class), anyLong(), anyLong())).willReturn(true);
    }

    private static UsernamePasswordAuthenticationToken max() {
        FrontendUserPrincipal principal = new FrontendUserPrincipal(42L, "max.mustermann", "Max Mustermann", "hash",
                true, Set.of(FrontendUserRole.ADMIN));
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    private static AusgangsGeschaeftsDokumentResponseDto antwort(LocalDate von, LocalDate bis) {
        AusgangsGeschaeftsDokumentResponseDto dto = new AusgangsGeschaeftsDokumentResponseDto();
        dto.setId(1L);
        dto.setLeistungsdatum(von);
        dto.setLeistungsdatumBis(bis);
        return dto;
    }

    @Test
    @DisplayName("Speichern nimmt beide Felder an, die Antwort nennt sie als ISO-Datum")
    void speichern() throws Exception {
        AusgangsGeschaeftsDokument dokument = new AusgangsGeschaeftsDokument();
        dokument.setId(1L);
        given(service.aktualisieren(eq(1L), any(), any(), any())).willReturn(dokument);
        given(service.findById(1L)).willReturn(antwort(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15)));

        mvc.perform(put(PFAD).principal(max()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"leistungsdatum\":\"2026-12-01\",\"leistungsdatumBis\":\"2026-12-15\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leistungsdatum").value("2026-12-01"))
                .andExpect(jsonPath("$.leistungsdatumBis").value("2026-12-15"));

        ArgumentCaptor<AusgangsGeschaeftsDokumentUpdateDto> dto =
                ArgumentCaptor.forClass(AusgangsGeschaeftsDokumentUpdateDto.class);
        verify(service).aktualisieren(eq(1L), dto.capture(), any(), any());
        assertThat(dto.getValue().getLeistungsdatum()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(dto.getValue().getLeistungsdatumBis()).isEqualTo(LocalDate.of(2026, 12, 15));
    }

    @Test
    @DisplayName("Nichts eingetragen: beide Felder stehen als null in der Antwort")
    void nichtsEingetragen() throws Exception {
        given(service.findById(1L)).willReturn(antwort(null, null));
        String json = mvc.perform(get(PFAD).principal(max())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(json).contains("\"leistungsdatum\":null", "\"leistungsdatumBis\":null");
    }

    @Test
    @DisplayName("Ungültiger Zeitraum: 400 mit message")
    void ungueltig() throws Exception {
        given(service.aktualisieren(eq(1L), any(), any(), any())).willThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Bitte auch den Beginn der Arbeiten eintragen."));
        mvc.perform(put(PFAD).principal(max()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"leistungsdatumBis\":\"2026-12-15\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte auch den Beginn der Arbeiten eintragen."));
    }
}
