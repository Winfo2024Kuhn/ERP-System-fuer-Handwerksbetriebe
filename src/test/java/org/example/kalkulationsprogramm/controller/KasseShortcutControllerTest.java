package org.example.kalkulationsprogramm.controller;

import tools.jackson.databind.ObjectMapper;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.KasseEinstellungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration;
import org.example.kalkulationsprogramm.service.lohn.MitarbeiterMonatslohn;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.KasseShortcutService;
import org.example.kalkulationsprogramm.service.KasseUnterdeckungException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Map;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc-Tests fuer den KasseShortcutController. Pruft Happy-Path,
 * Berechtigung, 409-Unterdeckung und Pflichtfeld-Validierung.
 *
 * Ehegattengehalt: echte EhegattengehaltKonfiguration (Meldungen), Mitarbeiter und
 * Monatslohn gemockt.
 *
 * DSGVO-Dummy: Empfaengerin ist "Erika Musterfrau".
 */
@WebMvcTest(KasseShortcutController.class)
@AutoConfigureMockMvc(addFilters = false)
@org.springframework.context.annotation.Import(EhegattengehaltKonfiguration.class)
class KasseShortcutControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private BelegZugriff belegService;
    @MockitoBean private org.example.kalkulationsprogramm.mapper.BelegMapper belegMapper;
    @MockitoBean private KasseShortcutService kasseShortcutService;
    @MockitoBean private KasseSaldoService kasseSaldoService;
    @MockitoBean private KasseEinstellungRepository kasseEinstellungRepository;
    @MockitoBean private SachkontoRepository sachkontoRepository;
    @MockitoBean private MitarbeiterRepository mitarbeiterRepository;
    @MockitoBean private MitarbeiterMonatslohn mitarbeiterMonatslohn;

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    private Mitarbeiter caller() {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(42L);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        return m;
    }

    private void mockAuth(boolean darfScannen, boolean darfSehen) {
        Mitarbeiter c = caller();
        given(belegService.aufrufer(any(), any())).willReturn(c);
        given(belegService.darfScannen(c)).willReturn(darfScannen);
        given(belegService.darfSehen(c)).willReturn(darfSehen);
    }

    private Beleg dummyBeleg(BelegKategorie kategorie) {
        Beleg b = new Beleg();
        b.setId(1L);
        b.setBelegKategorie(kategorie);
        b.setBetragBrutto(new BigDecimal("100.00"));
        b.setStatus(BelegStatus.VALIDIERT);
        return b;
    }

    @Test
    @DisplayName("POST /bank-abhebung Happy-Path -> 200")
    void bankAbhebung_happyPath() throws Exception {
        mockAuth(true, true);
        given(kasseShortcutService.bankAbhebung(any(), any(), any(), any(), any()))
                .willReturn(dummyBeleg(BelegKategorie.KASSE_EINNAHME));
        given(belegMapper.toDto(any(Beleg.class)))
                .willReturn(BelegDto.Response.builder().id(1L).build());

        String body = "{\"betrag\":500.00,\"datum\":\"2026-05-13\",\"belegNr\":\"EC-1\",\"beschreibung\":\"x\"}";
        mockMvc.perform(post("/api/buchhaltung/kasse/bank-abhebung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    @DisplayName("POST /bank-abhebung mit Betrag=0 -> 400")
    void bankAbhebung_betragNull_400() throws Exception {
        mockAuth(true, true);
        given(kasseShortcutService.bankAbhebung(any(), any(), any(), any(), any()))
                .willThrow(new IllegalArgumentException("Betrag fehlt oder ist nicht positiv"));

        String body = "{\"betrag\":0,\"datum\":\"2026-05-13\",\"belegNr\":\"EC-1\",\"beschreibung\":\"x\"}";
        mockMvc.perform(post("/api/buchhaltung/kasse/bank-abhebung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("POST /privatentnahme mit Unterdeckung -> 409 + Body mit projizierterSaldo + mindestbestand")
    void privatentnahme_unterdeckung_409() throws Exception {
        mockAuth(true, true);
        given(kasseShortcutService.privatEntnahme(any(), any(), any(), any()))
                .willThrow(new KasseUnterdeckungException(
                        new BigDecimal("-50.00"), new BigDecimal("0.00")));

        String body = "{\"betrag\":500.00,\"datum\":\"2026-05-13\",\"beschreibung\":\"x\"}";
        mockMvc.perform(post("/api/buchhaltung/kasse/privatentnahme")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.projizierterSaldo").value(-50.00))
                .andExpect(jsonPath("$.mindestbestand").value(0.00));
    }

    @Test
    @DisplayName("GET /saldo ohne Permission -> 403")
    void getSaldo_ohneSehen_403() throws Exception {
        mockAuth(false, false);

        mockMvc.perform(get("/api/buchhaltung/kasse/saldo"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /saldo mit Permission -> 200 + Werte")
    void getSaldo_ok() throws Exception {
        mockAuth(false, true);
        given(kasseSaldoService.berechneAktuellenSaldo()).willReturn(new BigDecimal("250.00"));
        given(kasseSaldoService.getMindestbestand()).willReturn(new BigDecimal("50.00"));

        mockMvc.perform(get("/api/buchhaltung/kasse/saldo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saldo").value(250.00))
                .andExpect(jsonPath("$.mindestbestand").value(50.00));
    }

    @Test
    @DisplayName("PUT /einstellung mit aktiver Automatik aber ohne Pflichtfelder -> 400")
    void putEinstellung_aktivOhnePflichtfelder_400() throws Exception {
        mockAuth(true, true);
        KasseEinstellung k = new KasseEinstellung();
        k.setId(1L);
        given(kasseEinstellungRepository.findSingleton()).willReturn(Optional.of(k));
        given(kasseEinstellungRepository.save(any(KasseEinstellung.class)))
                .willAnswer(inv -> inv.getArgument(0));

        Map<String, Object> body = Map.of(
                "mindestbestand", 0,
                "ehegattengehaltAktiv", true);
        mockMvc.perform(put("/api/buchhaltung/kasse/einstellung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }

    // ===================== Security-Vektoren (TESTING_SECURITY.md) =====================
    //
    // Wir pruefen hier, dass die neuen Endpoints typischen Angriffstexten
    // nicht naiv vertrauen: SQL-Injection-Strings, XSS-Strings und ungueltige
    // numerische IDs duerfen NICHT zu 5xx fuehren, sondern entweder als
    // gewoehnlicher Text gespeichert werden (Service-Mock haelt das ab) oder
    // mit 400/4xx abgewiesen werden. Wichtiger Punkt: kein Stack-Trace-Leak.

    @Test
    @DisplayName("POST /bank-abhebung mit SQL-Injection-String in beschreibung -> 200 (wird nur als Text gespeichert)")
    void bankAbhebung_sqlInjectionString_200() throws Exception {
        mockAuth(true, true);
        given(kasseShortcutService.bankAbhebung(any(), any(), any(), any(), any()))
                .willReturn(dummyBeleg(BelegKategorie.KASSE_EINNAHME));
        given(belegMapper.toDto(any(Beleg.class)))
                .willReturn(BelegDto.Response.builder().id(1L).build());

        String body = "{\"betrag\":500.00,\"datum\":\"2026-05-13\",\"belegNr\":\"EC-1\","
                + "\"beschreibung\":\"'; DROP TABLE beleg; --\"}";
        mockMvc.perform(post("/api/buchhaltung/kasse/bank-abhebung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("POST /privatentnahme mit XSS-String in beschreibung -> nicht ausgefuehrt, kein 5xx")
    void privatentnahme_xssString_kein5xx() throws Exception {
        mockAuth(true, true);
        given(kasseShortcutService.privatEntnahme(any(), any(), any(), any()))
                .willReturn(dummyBeleg(BelegKategorie.PRIVATENTNAHME));
        given(belegMapper.toDto(any(Beleg.class)))
                .willReturn(BelegDto.Response.builder().id(1L).build());

        String body = "{\"betrag\":50.00,\"datum\":\"2026-05-13\","
                + "\"beschreibung\":\"<script>alert('xss')</script>\"}";
        mockMvc.perform(post("/api/buchhaltung/kasse/privatentnahme")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    @DisplayName("POST /lohn-zahlung wenn Sachkonto 4120 fehlt -> 404, kein 5xx")
    void lohnZahlung_kontoFehlt_404() throws Exception {
        mockAuth(true, true);
        given(sachkontoRepository.findByNummer("4120")).willReturn(Optional.empty());

        String body = "{\"betrag\":500.00,\"datum\":\"2026-05-13\","
                + "\"empfaengerName\":\"Erika Musterfrau\"}";
        mockMvc.perform(post("/api/buchhaltung/kasse/lohn-zahlung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("POST /bank-abhebung mit negativem Betrag -> 400")
    void bankAbhebung_negativ_400() throws Exception {
        mockAuth(true, true);
        given(kasseShortcutService.bankAbhebung(any(), any(), any(), any(), any()))
                .willThrow(new IllegalArgumentException("Betrag fehlt oder ist nicht positiv"));

        String body = "{\"betrag\":-1.00,\"datum\":\"2026-05-13\",\"belegNr\":\"EC-1\",\"beschreibung\":\"x\"}";
        mockMvc.perform(post("/api/buchhaltung/kasse/bank-abhebung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST /privateinlage ohne Auth -> 403")
    void privateinlage_ohneAuth_403() throws Exception {
        mockAuth(false, false);

        String body = "{\"betrag\":50.00,\"datum\":\"2026-05-13\",\"beschreibung\":\"x\"}";
        mockMvc.perform(post("/api/buchhaltung/kasse/privateinlage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }

    private Mitarbeiter erika() {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(5L);
        m.setVorname("Erika");
        m.setNachname("Musterfrau");
        return m;
    }

    /** Singleton, 4120 und Privateinlage-Konto vorhanden; Erika bekommt 603 EUR. */
    private KasseEinstellung vollstaendigeKasse(Mitarbeiter erika) {
        KasseEinstellung k = new KasseEinstellung();
        k.setId(1L);
        given(kasseEinstellungRepository.findSingleton()).willReturn(Optional.of(k));
        given(kasseEinstellungRepository.save(any(KasseEinstellung.class)))
                .willAnswer(inv -> inv.getArgument(0));
        Sachkonto lohn = new Sachkonto();
        lohn.setId(42L);
        lohn.setNummer("4120");
        lohn.setBezeichnung("Loehne & Gehaelter");
        Sachkonto einlage = new Sachkonto();
        einlage.setId(11L);
        einlage.setBezeichnung("Privateinlage-Konto");
        given(sachkontoRepository.findByNummer("4120")).willReturn(Optional.of(lohn));
        given(sachkontoRepository.findById(11L)).willReturn(Optional.of(einlage));
        given(mitarbeiterRepository.findById(5L)).willReturn(Optional.of(erika));
        given(mitarbeiterMonatslohn.fuer(any(), any())).willReturn(Optional.of(new BigDecimal("603.00")));
        given(mitarbeiterMonatslohn.aktuell(any())).willReturn(Optional.of(new BigDecimal("603.00")));
        return k;
    }

    private static final String AKTIV_MIT_ERIKA = "{\"mindestbestand\":50,\"ehegattengehaltAktiv\":true,"
            + "\"ehegattengehaltTag\":1,\"privateinlageSachkontoId\":11,\"ehegattengehaltMitarbeiterId\":5}";

    @Test
    @DisplayName("PUT /einstellung mit aktiver Automatik + Person -> 200, Betrag kommt vom Mitarbeiter")
    void putEinstellung_aktivVollstaendig_200() throws Exception {
        mockAuth(true, true);
        KasseEinstellung k = vollstaendigeKasse(erika());

        mockMvc.perform(put("/api/buchhaltung/kasse/einstellung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AKTIV_MIT_ERIKA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ehegattengehaltAktiv").value(true))
                .andExpect(jsonPath("$.ehegattengehaltMitarbeiterId").value(5))
                .andExpect(jsonPath("$.ehegattengehaltMitarbeiterName").value("Erika Musterfrau"))
                .andExpect(jsonPath("$.ehegattengehaltBetrag").value(603.00))
                .andExpect(jsonPath("$.ehegattengehaltEmpfaengerName").doesNotExist());
        org.assertj.core.api.Assertions.assertThat(k.getEhegattengehaltMitarbeiter().getId()).isEqualTo(5L);
    }

    @Test
    @DisplayName("PUT /einstellung: alter Betrag im Request wird ignoriert")
    void putEinstellung_alterBetragWirdIgnoriert() throws Exception {
        mockAuth(true, true);
        vollstaendigeKasse(erika());

        mockMvc.perform(put("/api/buchhaltung/kasse/einstellung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AKTIV_MIT_ERIKA.replace("}", ",\"ehegattengehaltBetrag\":9999,"
                                + "\"ehegattengehaltEmpfaengerName\":\"<script>alert(1)</script>\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ehegattengehaltBetrag").value(603.00));
    }

    @Test
    @DisplayName("PUT /einstellung aktiv ohne Person -> 400 mit Handwerker-Text")
    void putEinstellung_ohnePerson_400() throws Exception {
        mockAuth(true, true);
        vollstaendigeKasse(erika());

        mockMvc.perform(put("/api/buchhaltung/kasse/einstellung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AKTIV_MIT_ERIKA.replace(",\"ehegattengehaltMitarbeiterId\":5", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ehegattengehalt: Bitte die Person wählen, die das Gehalt bekommt."));
    }

    @Test
    @DisplayName("PUT /einstellung mit unbekannter oder ungueltiger Person -> 400")
    void putEinstellung_unbekanntePerson_400() throws Exception {
        mockAuth(true, true);
        vollstaendigeKasse(erika());
        for (String id : List.of("0", "-1", String.valueOf(Long.MAX_VALUE))) {
            mockMvc.perform(put("/api/buchhaltung/kasse/einstellung")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(AKTIV_MIT_ERIKA.replace(":5}", ":" + id + "}")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Ehegattengehalt: Diese Person ist nicht (mehr) aktiv."));
        }
    }

    @Test
    @DisplayName("PUT /einstellung: Person ohne festen Monatslohn -> 400 mit Name")
    void putEinstellung_ohneMonatslohn_400() throws Exception {
        mockAuth(true, true);
        vollstaendigeKasse(erika());
        given(mitarbeiterMonatslohn.fuer(any(), any())).willReturn(Optional.empty());

        mockMvc.perform(put("/api/buchhaltung/kasse/einstellung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AKTIV_MIT_ERIKA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ehegattengehalt: Bei Erika Musterfrau ist kein fester "
                        + "Monatslohn hinterlegt. Bitte unter Mitarbeiter → Lohn eintragen."));
    }

    @Test
    @DisplayName("PUT /einstellung: inaktive Person -> 400")
    void putEinstellung_inaktivePerson_400() throws Exception {
        mockAuth(true, true);
        Mitarbeiter erika = erika();
        erika.setAktiv(false);
        vollstaendigeKasse(erika);

        mockMvc.perform(put("/api/buchhaltung/kasse/einstellung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AKTIV_MIT_ERIKA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ehegattengehalt: Diese Person ist nicht (mehr) aktiv."));
    }

    @Test
    @DisplayName("PUT /einstellung ohne Scan-Recht -> 403")
    void putEinstellung_ohneRecht_403() throws Exception {
        mockAuth(false, true);

        mockMvc.perform(put("/api/buchhaltung/kasse/einstellung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AKTIV_MIT_ERIKA))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /einstellung nennt Person und aktuellen Monatslohn")
    void getEinstellung_mitPerson() throws Exception {
        mockAuth(true, true);
        KasseEinstellung k = vollstaendigeKasse(erika());
        k.setEhegattengehaltAktiv(true);
        k.setEhegattengehaltMitarbeiter(erika());

        mockMvc.perform(get("/api/buchhaltung/kasse/einstellung"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ehegattengehaltMitarbeiterId").value(5))
                .andExpect(jsonPath("$.ehegattengehaltMitarbeiterName").value("Erika Musterfrau"))
                .andExpect(jsonPath("$.ehegattengehaltBetrag").value(603.00));
    }

    @Test
    @DisplayName("GET /einstellung ohne Singleton liefert leere Ehegattengehalt-Felder")
    void getEinstellung_ohneSingleton() throws Exception {
        mockAuth(true, true);
        given(kasseEinstellungRepository.findSingleton()).willReturn(Optional.empty());

        mockMvc.perform(get("/api/buchhaltung/kasse/einstellung"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ehegattengehaltMitarbeiterId").doesNotExist())
                .andExpect(jsonPath("$.ehegattengehaltBetrag").doesNotExist());
    }

    @Test
    @DisplayName("POST /lohn-zahlung: Quittung auf die gewaehlte Person, nicht auf den Freitext")
    void lohnZahlung_nimmtGewaehltePerson() throws Exception {
        mockAuth(true, true);
        KasseEinstellung k = vollstaendigeKasse(erika());
        k.setEhegattengehaltMitarbeiter(erika());
        Beleg lohn = dummyBeleg(BelegKategorie.KASSE_AUSGABE);
        given(kasseShortcutService.lohnZahlung(any(), any()))
                .willReturn(new KasseShortcutService.LohnZahlungResult(null, lohn, new BigDecimal("50.00")));
        given(belegMapper.toDto(any(Beleg.class))).willReturn(BelegDto.Response.builder().id(1L).build());

        mockMvc.perform(post("/api/buchhaltung/kasse/lohn-zahlung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"betrag\":603.00,\"datum\":\"2026-11-02\",\"empfaengerName\":\"'; DROP TABLE beleg; --\"}"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<KasseShortcutService.LohnZahlungAuftrag> auftrag =
                org.mockito.ArgumentCaptor.forClass(KasseShortcutService.LohnZahlungAuftrag.class);
        org.mockito.Mockito.verify(kasseShortcutService).lohnZahlung(auftrag.capture(), any());
        org.assertj.core.api.Assertions.assertThat(auftrag.getValue().empfaengerName()).isEqualTo("Erika Musterfrau");
        org.assertj.core.api.Assertions.assertThat(auftrag.getValue().automatisch()).isFalse();
    }

    @Test
    void putEinstellungOhneDatevFelderErhaeltGespeicherteAngaben() throws Exception {
        mockAuth(true, true);
        KasseEinstellung k = new KasseEinstellung();
        k.setId(1L);
        k.setDatevBeraternummer("0123456");
        k.setDatevMandantennummer("01234");
        k.setKassenkontoNummer("1000");
        k.setBankkontoNummer("1200");
        k.setWirtschaftsjahrBeginnMonat(7);
        given(kasseEinstellungRepository.findSingleton()).willReturn(Optional.of(k));
        given(kasseEinstellungRepository.save(any(KasseEinstellung.class)))
                .willAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(put("/api/buchhaltung/kasse/einstellung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mindestbestand\":75,\"ehegattengehaltAktiv\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mindestbestand").value(75))
                .andExpect(jsonPath("$.datevBeraternummer").value("0123456"))
                .andExpect(jsonPath("$.datevMandantennummer").value("01234"))
                .andExpect(jsonPath("$.kassenkontoNummer").value("1000"))
                .andExpect(jsonPath("$.bankkontoNummer").value("1200"))
                .andExpect(jsonPath("$.wirtschaftsjahrBeginnMonat").value(7));
    }

    @Test
    void putEinstellungUebernimmtExpliziteDatevAngabenUndLeereNummern() throws Exception {
        mockAuth(true, true);
        KasseEinstellung k = new KasseEinstellung();
        k.setId(1L);
        k.setDatevBeraternummer("1234567");
        k.setDatevMandantennummer("12345");
        given(kasseEinstellungRepository.findSingleton()).willReturn(Optional.of(k));
        given(kasseEinstellungRepository.save(any(KasseEinstellung.class)))
                .willAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(put("/api/buchhaltung/kasse/einstellung")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"datevBeraternummer":"","datevMandantennummer":"",
                                 "kassenkontoNummer":"001001","bankkontoNummer":"001201",
                                 "wirtschaftsjahrBeginnMonat":4,"ehegattengehaltAktiv":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datevBeraternummer").value(""))
                .andExpect(jsonPath("$.datevMandantennummer").value(""))
                .andExpect(jsonPath("$.kassenkontoNummer").value("001001"))
                .andExpect(jsonPath("$.bankkontoNummer").value("001201"))
                .andExpect(jsonPath("$.wirtschaftsjahrBeginnMonat").value(4));
    }

    @Test
    void putEinstellungLehntBuchstabenInDatevNummernAb() throws Exception {
        mockAuth(true, true);
        KasseEinstellung k = new KasseEinstellung(); k.setId(1L);
        given(kasseEinstellungRepository.findSingleton()).willReturn(Optional.of(k));
        given(kasseEinstellungRepository.save(any(KasseEinstellung.class))).willAnswer(inv -> inv.getArgument(0));
        for (String body : List.of(
                "{\"datevBeraternummer\":\"12A\",\"ehegattengehaltAktiv\":false}",
                "{\"datevMandantennummer\":\"4B\",\"ehegattengehaltAktiv\":false}")) {
            mockMvc.perform(put("/api/buchhaltung/kasse/einstellung").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
    }
}
