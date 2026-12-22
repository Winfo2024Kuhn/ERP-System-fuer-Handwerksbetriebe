package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.LieferantBankverbindungRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.LieferantBankverbindungService;
import org.example.kalkulationsprogramm.service.offeneposten.RechnungsGenehmigungRecht;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

/**
 * Bankverbindungen eines Lieferanten über die echte {@link SecurityConfig} und den echten
 * {@link LieferantBankverbindungService}: Anmeldung, CSRF, Recht zum Bestätigen, IBAN/BIC-Prüfung,
 * Grenzen, fremde und ungültige IDs, SQL- und HTML-Texte.
 */
@WebMvcTest(LieferantBankverbindungController.class)
@Import({ SecurityConfig.class, LieferantBankverbindungService.class,
        LieferantBankverbindungControllerTest.Beans.class })
class LieferantBankverbindungControllerTest {

    @TestConfiguration
    static class Beans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }

        @Bean
        Clock clock() {
            return Clock.systemDefaultZone();
        }
    }

    private static final String BASIS = "/api/lieferanten/7/bankverbindungen";
    private static final String IBAN = "DE02120300000000202051";

    @Autowired MockMvc mvc;

    @MockitoBean LieferantBankverbindungRepository repository;
    @MockitoBean LieferantenRepository lieferantenRepository;
    @MockitoBean RechnungsGenehmigungRecht recht;
    @MockitoBean org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @MockitoBean FrontendUserDetailsService frontendUserDetailsService;

    private Lieferanten lieferant;

    @BeforeEach
    void setUp() {
        SitzungsRechteImTest.rechteUnveraendert(frontendUserDetailsService);
        lieferant = new Lieferanten();
        lieferant.setId(7L);
        lieferant.setLieferantenname("Muster GmbH");
        given(lieferantenRepository.existsById(7L)).willReturn(true);
        given(lieferantenRepository.findById(7L)).willReturn(Optional.of(lieferant));
        given(repository.findByLieferantIdAndIban(anyLong(), any())).willReturn(Optional.empty());
        given(repository.saveAndFlush(any())).willAnswer(a -> {
            LieferantBankverbindung b = a.getArgument(0);
            if (b.getId() == null) {
                b.setId(3L);
            }
            return b;
        });
    }

    private static RequestPostProcessor buero() {
        return user(new FrontendUserPrincipal(1L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.USER)));
    }

    private LieferantBankverbindung vorhandene() {
        var b = new LieferantBankverbindung();
        b.setId(3L);
        b.setLieferant(lieferant);
        b.setIban(IBAN);
        b.setQuelle(BankverbindungQuelle.ZUGFERD);
        b.setAktiv(true);
        b.setStandard(true);
        b.setErstelltAm(LocalDateTime.of(2026, 12, 1, 8, 0));
        given(repository.findByIdAndLieferantId(3L, 7L)).willReturn(Optional.of(b));
        return b;
    }

    private String body(String iban) {
        return "{\"iban\":\"" + iban + "\",\"bic\":\"BYLADEM1001\",\"kontoinhaber\":\"Max Mustermann\",\"standard\":true}";
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        mvc.perform(get(BASIS)).andExpect(status().isUnauthorized());
    }

    @Test
    void ohneCsrf403() throws Exception {
        mvc.perform(post(BASIS).with(buero()).contentType(MediaType.APPLICATION_JSON).content(body(IBAN)))
                .andExpect(status().isForbidden());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void listeMitRecht() throws Exception {
        var b = vorhandene();
        given(repository.findeFuerLieferant(eq(7L), any())).willReturn(List.of(b));
        given(recht.darfGenehmigen(any(), any())).willReturn(true);

        mvc.perform(get(BASIS).with(buero()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.darfBestaetigen").value(true))
                .andExpect(jsonPath("$.eintraege[0].iban").value(IBAN))
                .andExpect(jsonPath("$.eintraege[0].quelle").value("ZUGFERD"));
    }

    @Test
    void unbekannterLieferant404() throws Exception {
        mvc.perform(get("/api/lieferanten/99/bankverbindungen").with(buero())).andExpect(status().isNotFound());
        mvc.perform(get("/api/lieferanten/" + Long.MAX_VALUE + "/bankverbindungen").with(buero()))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-1" })
    void ungueltigeIds400(String id) throws Exception {
        mvc.perform(get("/api/lieferanten/" + id + "/bankverbindungen").with(buero()))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASIS + "/" + id + "/bestaetigen").with(buero()).with(csrf()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anlegenMitRechtIstBestaetigtUndStandard() throws Exception {
        given(recht.darfGenehmigen(any(), any())).willReturn(true);

        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body("de02 1203 0000 0000 2020 51")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.iban").value(IBAN))
                .andExpect(jsonPath("$.quelle").value("HAND"))
                .andExpect(jsonPath("$.bestaetigt").value(true))
                .andExpect(jsonPath("$.bestaetigtVon").value("Max Mustermann"))
                .andExpect(jsonPath("$.standard").value(true));
        verify(repository).entferneStandardAusser(7L, 3L);
    }

    @Test
    void anlegenOhneRechtBleibtUnbestaetigt() throws Exception {
        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iban\":\"" + IBAN + "\",\"kontoinhaber\":\"Max Mustermann\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bestaetigt").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = { "DE02120300000000202052", "' OR 1=1 --", "<script>alert(1)</script>", "",
            "DE0212030000000020205100000000000000000000000000000000000000000000000000000000000000000000" })
    void ungueltigeIban400(String iban) throws Exception {
        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(iban)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Die IBAN ist ungültig. Bitte prüfe die Eingabe."));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void ungueltigerBicUndZuLangerName400() throws Exception {
        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iban\":\"" + IBAN + "\",\"bic\":\"<b>\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Der BIC ist ungültig (8 oder 11 Zeichen)."));
        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iban\":\"" + IBAN + "\",\"kontoinhaber\":\"" + "x".repeat(141) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void doppelteIbanUndObergrenze400() throws Exception {
        given(recht.darfGenehmigen(any(), any())).willReturn(true);
        given(repository.findByLieferantIdAndIban(7L, IBAN)).willReturn(Optional.of(new LieferantBankverbindung()));
        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(IBAN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Diese IBAN ist bei dem Lieferanten schon eingetragen."));

        given(repository.findByLieferantIdAndIban(7L, IBAN)).willReturn(Optional.empty());
        given(repository.countByLieferantId(7L)).willReturn(50L);
        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(IBAN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Mehr als 50 Bankverbindungen je Lieferant sind nicht möglich."));
    }

    @Test
    void ibanAendernHebtBestaetigungOhneRechtAuf() throws Exception {
        var b = vorhandene();
        b.bestaetige("Max Mustermann", LocalDateTime.of(2026, 12, 2, 9, 0));

        mvc.perform(put(BASIS + "/3").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body("DE89370400440532013000")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.iban").value("DE89370400440532013000"))
                .andExpect(jsonPath("$.bestaetigt").value(false))
                .andExpect(jsonPath("$.bestaetigtVon").doesNotExist());
    }

    @Test
    void bestaetigenNurMitRecht() throws Exception {
        vorhandene();
        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, RechnungsGenehmigungRecht.KEIN_RECHT))
                .when(recht).pruefeGenehmigen(any(), any());
        mvc.perform(post(BASIS + "/3/bestaetigen").with(buero()).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(RechnungsGenehmigungRecht.KEIN_RECHT));

        org.mockito.Mockito.doNothing().when(recht).pruefeGenehmigen(any(), any());
        mvc.perform(post(BASIS + "/3/bestaetigen").with(buero()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bestaetigt").value(true))
                .andExpect(jsonPath("$.bestaetigtVon").value("Max Mustermann"));
    }

    /** „Genehmigte Rechnungen sehen“ reicht für die Sammelüberweisung, nie zum Bestätigen eines Kontos. */
    @Test
    void nurRechnungenSehenDarfNichtBestaetigen() throws Exception {
        var verbindung = vorhandene();
        var buchhaltung = new Abteilung();
        buchhaltung.setDarfRechnungenSehen(true);
        var max = new Mitarbeiter();
        max.getAbteilungen().add(buchhaltung);
        given(recht.mitarbeiter(any(), any())).willReturn(max);
        doCallRealMethod().when(recht).darfGenehmigen(any(), any());
        doCallRealMethod().when(recht).pruefeGenehmigen(any(), any());

        mvc.perform(post(BASIS + "/3/bestaetigen").with(buero()).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(RechnungsGenehmigungRecht.KEIN_RECHT));
        assertThat(verbindung.isBestaetigt()).isFalse();
    }

    @Test
    void fremdeVerbindung404() throws Exception {
        mvc.perform(post(BASIS + "/4/bestaetigen").with(buero()).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void deaktivierenNimmtStandardWeg() throws Exception {
        vorhandene();
        mvc.perform(patch(BASIS + "/3/aktiv").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"aktiv\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aktiv").value(false))
                .andExpect(jsonPath("$.standard").value(false));
        mvc.perform(patch(BASIS + "/3/aktiv").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isBadRequest());
    }

    private static final String STANDARD_OHNE_RECHT =
            "Die Standard-Bankverbindung dürfen nur Mitarbeiter festlegen, die Rechnungen genehmigen dürfen.";

    @Test
    void standardFestlegenOhneRecht403() throws Exception {
        mvc.perform(post(BASIS).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(IBAN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(STANDARD_OHNE_RECHT));

        var b = vorhandene();
        mvc.perform(put(BASIS + "/3").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iban\":\"" + IBAN + "\",\"standard\":false}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(STANDARD_OHNE_RECHT));
        b.setStandard(false);
        mvc.perform(put(BASIS + "/3").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iban\":\"" + IBAN + "\",\"standard\":true}"))
                .andExpect(status().isForbidden());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void standardUnveraendertOhneRechtIstErlaubt() throws Exception {
        vorhandene();
        mvc.perform(put(BASIS + "/3").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iban\":\"" + IBAN + "\",\"standard\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.standard").value(true));
    }

    @ParameterizedTest
    @ValueSource(strings = { "{\"iban\":\"" + IBAN + "\",\"kontoinhaber\":\"Erika Mustermann\"}",
            "{\"iban\":\"" + IBAN + "\",\"bic\":\"COBADEFFXXX\"}" })
    void kontoinhaberOderBicAendernOhneRechtHebtBestaetigungAuf(String eingabe) throws Exception {
        var b = vorhandene();
        b.bestaetige("Max Mustermann", LocalDateTime.of(2026, 12, 2, 9, 0));

        mvc.perform(put(BASIS + "/3").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(eingabe))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bestaetigt").value(false))
                .andExpect(jsonPath("$.bestaetigtVon").doesNotExist());
    }

    @Test
    void kontoinhaberAendernMitRechtBleibtBestaetigt() throws Exception {
        var b = vorhandene();
        b.bestaetige("Max Mustermann", LocalDateTime.of(2026, 12, 2, 9, 0));
        given(recht.darfGenehmigen(any(), any())).willReturn(true);

        mvc.perform(put(BASIS + "/3").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iban\":\"" + IBAN + "\",\"kontoinhaber\":\"Erika Mustermann\",\"standard\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bestaetigt").value(true))
                .andExpect(jsonPath("$.standard").value(false));
    }

    @Test
    void wiederAktivierenOhneRechtHebtBestaetigungAuf() throws Exception {
        var b = vorhandene();
        b.bestaetige("Max Mustermann", LocalDateTime.of(2026, 12, 2, 9, 0));
        b.setAktiv(false);
        b.setStandard(false);

        mvc.perform(patch(BASIS + "/3/aktiv").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"aktiv\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aktiv").value(true))
                .andExpect(jsonPath("$.bestaetigt").value(false));
    }

    @Test
    void wiederAktivierenMitRechtBleibtBestaetigt() throws Exception {
        var b = vorhandene();
        b.bestaetige("Max Mustermann", LocalDateTime.of(2026, 12, 2, 9, 0));
        b.setAktiv(false);
        b.setStandard(false);
        given(recht.darfGenehmigen(any(), any())).willReturn(true);

        mvc.perform(patch(BASIS + "/3/aktiv").with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"aktiv\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bestaetigt").value(true));
    }
}
