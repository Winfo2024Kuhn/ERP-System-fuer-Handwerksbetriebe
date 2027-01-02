package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.dto.Kunde.KundeDuplikatResponseDto;
import org.example.kalkulationsprogramm.dto.Kunde.KundeListItemDto;
import org.example.kalkulationsprogramm.mapper.KundeMapper;
import org.example.kalkulationsprogramm.repository.KundeNotizRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.service.KundeDatenschutzService;
import org.example.kalkulationsprogramm.service.KundeDuplikatService;
import org.example.kalkulationsprogramm.service.KundenDetailService;
import org.example.kalkulationsprogramm.service.KundennummerService;
import org.example.kalkulationsprogramm.service.skonto.SkontoVorgaben;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.ObjectMapper;

/** Kundenart, USt-IdNr. und Leitweg-ID beim Anlegen, Ändern und Suchen ({@code /api/kunden}). */
@WebMvcTest(KundeController.class)
@AutoConfigureMockMvc(addFilters = false)
class KundeKundenartControllerTest {

    private static final String MELDUNG_ART =
            "Bitte wähle, ob es ein Privatkunde, eine Firma oder ein öffentlicher Auftraggeber ist.";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private KundeRepository kundeRepository;
    @MockitoBean private SkontoVorgaben skontoVorgaben;
    @MockitoBean
    private KundeMapper kundeMapper;
    @MockitoBean
    private KundenDetailService kundenDetailService;
    @MockitoBean
    private ApplicationEventPublisher eventPublisher;
    @MockitoBean
    private KundennummerService kundennummerService;
    @MockitoBean
    private KundeDuplikatService kundeDuplikatService;
    @MockitoBean
    private KundeNotizRepository kundeNotizRepository;
    @MockitoBean
    private KundeDatenschutzService kundeDatenschutzService;

    @BeforeEach
    void setUp() {
        given(kundeDuplikatService.findeDuplikate(any(), any(), any(), any(), any(), any()))
                .willReturn(new KundeDuplikatResponseDto(List.of(), false));
        given(kundeRepository.findByKundennummerIgnoreCase(any())).willReturn(Optional.empty());
        given(kundeRepository.save(any(Kunde.class))).willAnswer(inv -> inv.getArgument(0));
        given(kundeMapper.toListItem(any(Kunde.class))).willReturn(new KundeListItemDto());
    }

    private Map<String, Object> payload(String kundenart, String ustIdNr, String leitwegId) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("kundennummer", "K-12");
        payload.put("name", "Stadt Musterstadt");
        payload.put("kundenart", kundenart);
        payload.put("ustIdNr", ustIdNr);
        payload.put("leitwegId", leitwegId);
        return payload;
    }

    private Kunde neuAngelegt(Map<String, Object> payload) throws Exception {
        mockMvc.perform(post("/api/kunden").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated());
        var captor = org.mockito.ArgumentCaptor.forClass(Kunde.class);
        verify(kundeRepository).save(captor.capture());
        return captor.getValue();
    }

    private Kunde bestehend(KundenArt art, String ustIdNr, String leitwegId) {
        Kunde kunde = new Kunde();
        kunde.setId(12L);
        kunde.setKundennummer("K-12");
        kunde.setName("Stadt Musterstadt");
        kunde.setKundenart(art);
        kunde.setUstIdNr(ustIdNr);
        kunde.setLeitwegId(leitwegId);
        given(kundeRepository.findById(12L)).willReturn(Optional.of(kunde));
        return kunde;
    }

    @Test
    @DisplayName("Anlegen ohne Kundenart: Privatkunde ohne Steuerangaben")
    void anlegenOhneArtIstPrivat() throws Exception {
        Kunde kunde = neuAngelegt(payload(null, "DE123456789", "08111000-33"));

        assertThat(kunde.getKundenart()).isEqualTo(KundenArt.PRIVAT);
        assertThat(kunde.getUstIdNr()).isNull();
        assertThat(kunde.getLeitwegId()).isNull();
    }

    @Test
    @DisplayName("Anlegen als öffentlicher Auftraggeber: Angaben normalisiert gespeichert")
    void anlegenOeffentlich() throws Exception {
        Kunde kunde = neuAngelegt(payload("OEFFENTLICH", " de 123 456 789 ", " 991-33333test-33 "));

        assertThat(kunde.getKundenart()).isEqualTo(KundenArt.OEFFENTLICH);
        assertThat(kunde.getUstIdNr()).isEqualTo("DE123456789");
        assertThat(kunde.getLeitwegId()).isEqualTo("991-33333TEST-33");
    }

    @ParameterizedTest
    @ValueSource(strings = { "BEHOERDE", "'; DROP TABLE kunde; --", "<script>alert(1)</script>" })
    @DisplayName("Unbekannte Kundenart: 400 mit verständlicher Meldung, nichts gespeichert")
    void unbekannteArt(String art) throws Exception {
        mockMvc.perform(post("/api/kunden").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload(art, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(MELDUNG_ART));
        verify(kundeRepository, never()).save(any(Kunde.class));
    }

    @Test
    @DisplayName("Falsche USt-IdNr. bei einer Firma: 400, nichts geändert")
    void falscheUstIdNr() throws Exception {
        Kunde kunde = bestehend(KundenArt.FIRMA, "DE123456789", null);

        mockMvc.perform(put("/api/kunden/12").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload("FIRMA", "DE12345", null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Die USt-IdNr. stimmt nicht. Sie beginnt mit dem Länderkürzel, z. B. DE123456789."));
        verify(kundeRepository, never()).save(any(Kunde.class));
        assertThat(kunde.getUstIdNr()).isEqualTo("DE123456789");
    }

    @Test
    @DisplayName("Falsche Leitweg-ID (Prüfziffer): 400")
    void falscheLeitwegId() throws Exception {
        bestehend(KundenArt.OEFFENTLICH, null, null);

        mockMvc.perform(put("/api/kunden/12").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload("OEFFENTLICH", null, "04011000-1234512345-07"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "Die Leitweg-ID stimmt nicht. Sie steht im Auftrag der Behörde, z. B. 04011000-1234512345-06."));
    }

    @Test
    @DisplayName("Ändern ohne Kundenart: Art bleibt, Angaben werden übernommen")
    void aendernOhneArtBehaeltArt() throws Exception {
        Kunde kunde = bestehend(KundenArt.OEFFENTLICH, null, null);

        mockMvc.perform(put("/api/kunden/12").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload(null, null, "08111000-33"))))
                .andExpect(status().isOk());

        assertThat(kunde.getKundenart()).isEqualTo(KundenArt.OEFFENTLICH);
        assertThat(kunde.getLeitwegId()).isEqualTo("08111000-33");
    }

    @Test
    @DisplayName("Wechsel zur Firma: Leitweg-ID fällt weg")
    void wechselZurFirma() throws Exception {
        Kunde kunde = bestehend(KundenArt.OEFFENTLICH, "DE123456789", "08111000-33");

        mockMvc.perform(put("/api/kunden/12").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload("FIRMA", "DE123456789", "08111000-33"))))
                .andExpect(status().isOk());

        assertThat(kunde.getKundenart()).isEqualTo(KundenArt.FIRMA);
        assertThat(kunde.getUstIdNr()).isEqualTo("DE123456789");
        assertThat(kunde.getLeitwegId()).isNull();
    }

    @Test
    @DisplayName("Überlange Eingaben werden abgelehnt")
    void ueberlangeEingabe() throws Exception {
        mockMvc.perform(post("/api/kunden").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload("FIRMA", "D".repeat(10_001), null))))
                .andExpect(status().isBadRequest());
        verify(kundeRepository, never()).save(any(Kunde.class));
    }

    @Test
    @DisplayName("Suche mit Kundenart und angabenFehlen: 200, Filter laufen in die Abfrage")
    void sucheMitKundenart() throws Exception {
        given(kundeRepository.findAll(any(Specification.class), any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(), PageRequest.of(0, 1), 0));

        mockMvc.perform(get("/api/kunden").param("kundenart", "oeffentlich").param("angabenFehlen", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gesamt").value(0));
    }

    @Test
    @DisplayName("Suche mit unbekannter Kundenart: 400, keine Abfrage")
    void sucheMitUnbekannterKundenart() throws Exception {
        mockMvc.perform(get("/api/kunden").param("kundenart", "'; DROP TABLE kunde; --"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(MELDUNG_ART));
        verify(kundeRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }
}
