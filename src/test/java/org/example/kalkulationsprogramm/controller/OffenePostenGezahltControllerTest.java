package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.LieferantBankverbindungRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.testsupport.OffenePostenBausteine;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Bezahlt-Haken mit Betrag ({@code PUT …/bezahlt}) und Betrag ändern ({@code PATCH …/gezahlt}) über die
 * echte {@link SecurityConfig}: Anmeldung, CSRF, ungültige Beträge, nicht sichtbare Rechnungen
 * (Dokumenttyp, „nur genehmigte“), Gutschriften.
 */
@WebMvcTest(OffenePostenController.class)
@Import({ SecurityConfig.class, OffenePostenBausteine.class, OffenePostenGezahltControllerTest.Beans.class })
@MockitoBean(types = { LieferantBankverbindungRepository.class,
        org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentVorschau.class,
        org.example.kalkulationsprogramm.repository.ProjektRepository.class,
        org.example.kalkulationsprogramm.repository.ProjektDokumentRepository.class,
        org.example.kalkulationsprogramm.service.DateiSpeicherService.class,
        org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class,
        org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes.class })
class OffenePostenGezahltControllerTest {

    @TestConfiguration
    static class Beans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String BEZAHLT = "/api/offene-posten/eingang/1/bezahlt";
    private static final String GEZAHLT = "/api/offene-posten/eingang/1/gezahlt";

    @Autowired MockMvc mvc;

    @MockitoBean LieferantGeschaeftsdokumentRepository repository;
    @MockitoBean LieferantDokumentZugriffService zugriffService;
    @MockitoBean org.example.kalkulationsprogramm.service.FrontendUserProfileService profile;
    @MockitoBean FrontendUserDetailsService frontendUserDetailsService;

    private LieferantGeschaeftsdokument gd;

    @BeforeEach
    void setUp() {
        SitzungsRechteImTest.rechteUnveraendert(frontendUserDetailsService);
        given(zugriffService.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)));
        rechte(true, true);
        gd = new LieferantGeschaeftsdokument();
        gd.setId(1L);
        var dokument = new LieferantDokument();
        dokument.setId(1L);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        gd.setDokument(dokument);
        gd.setBetragBrutto(new BigDecimal("1190.00"));
        gd.setDokumentDatum(LocalDate.now().minusDays(2));
        gd.setGenehmigt(false);
        given(repository.findById(1L)).willReturn(Optional.of(gd));
        given(repository.save(any())).willAnswer(a -> a.getArgument(0));
    }

    private void rechte(boolean genehmigen, boolean sehen) {
        var abteilung = new Abteilung();
        abteilung.setDarfRechnungenGenehmigen(genehmigen);
        abteilung.setDarfRechnungenSehen(sehen);
        var mitarbeiter = new Mitarbeiter();
        mitarbeiter.setId(5L);
        mitarbeiter.setAbteilungen(Set.of(abteilung));
        var p = new FrontendUserProfile();
        p.setMitarbeiter(mitarbeiter);
        given(profile.findById(1L)).willReturn(Optional.of(p));
    }

    private static RequestPostProcessor buero() {
        return user(new FrontendUserPrincipal(1L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.USER)));
    }

    private static String bezahltMit(String betrag) {
        return "{\"bezahlt\":true,\"gezahltBrutto\":" + betrag + "}";
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        mvc.perform(put(BEZAHLT).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(bezahltMit("10")))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch(GEZAHLT).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"gezahltBrutto\":10}"))
                .andExpect(status().isUnauthorized());
        verify(repository, never()).save(any());
    }

    @Test
    void ohneCsrf403() throws Exception {
        mvc.perform(put(BEZAHLT).with(buero()).contentType(MediaType.APPLICATION_JSON).content(bezahltMit("10")))
                .andExpect(status().isForbidden());
        mvc.perform(patch(GEZAHLT).with(buero()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"gezahltBrutto\":10}"))
                .andExpect(status().isForbidden());
        verify(repository, never()).save(any());
    }

    @Test
    void mitBetragGespeichert() throws Exception {
        mvc.perform(put(BEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(bezahltMit("1166.20")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bezahlt").value(true))
                .andExpect(jsonPath("$.tatsaechlichGezahlt").value(1166.20));
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-5", "1.001", "100000000.00" })
    void ungueltigerBetrag400(String betrag) throws Exception {
        mvc.perform(put(BEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(bezahltMit(betrag)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
        gd.setBezahlt(true);
        mvc.perform(patch(GEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"gezahltBrutto\":" + betrag + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
        verify(repository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = { "\"zehn\"", "\"' OR 1=1 --\"", "\"<script>alert(1)</script>\"" })
    void textStattBetrag400(String betrag) throws Exception {
        mvc.perform(put(BEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(bezahltMit(betrag)))
                .andExpect(status().isBadRequest());
        mvc.perform(patch(GEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"gezahltBrutto\":" + betrag + "}"))
                .andExpect(status().isBadRequest());
        verify(repository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = { "99", "9223372036854775807" })
    void unbekannteRechnung404(String id) throws Exception {
        mvc.perform(put("/api/offene-posten/eingang/" + id + "/bezahlt").with(buero()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(bezahltMit("10")))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/offene-posten/eingang/" + id + "/gezahlt").with(buero()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"gezahltBrutto\":10}"))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-1", "abc" })
    void ungueltigeId400(String id) throws Exception {
        mvc.perform(put("/api/offene-posten/eingang/" + id + "/bezahlt").with(buero()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(bezahltMit("10")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void nichtSichtbarerTyp404() throws Exception {
        given(zugriffService.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN)));
        gd.setBezahlt(true);

        mvc.perform(put(BEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(bezahltMit("10")))
                .andExpect(status().isNotFound());
        mvc.perform(patch(GEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"gezahltBrutto\":10}"))
                .andExpect(status().isNotFound());
        verify(repository, never()).save(any());
    }

    @Test
    void nurSehenSiehtNurGenehmigte() throws Exception {
        rechte(false, true);
        gd.setBezahlt(true);

        mvc.perform(put(BEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(bezahltMit("10")))
                .andExpect(status().isNotFound());
        mvc.perform(patch(GEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"gezahltBrutto\":10}"))
                .andExpect(status().isNotFound());
        verify(repository, never()).save(any());

        gd.setGenehmigt(true);
        mvc.perform(patch(GEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"gezahltBrutto\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tatsaechlichGezahlt").value(10));
    }

    @Test
    void ohneRechteGibtEsDieRechnungNicht() throws Exception {
        rechte(false, false);

        mvc.perform(put(BEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(bezahltMit("10")))
                .andExpect(status().isNotFound());
    }

    @Test
    void gutschriftOhneBetrag() throws Exception {
        gd.getDokument().setTyp(LieferantDokumentTyp.GUTSCHRIFT);
        gd.setBetragBrutto(new BigDecimal("-119.00"));

        mvc.perform(put(BEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(bezahltMit("10")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bei Gutschriften wird kein Betrag erfasst."));
        mvc.perform(put(BEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"bezahlt\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bezahlt").value(true))
                .andExpect(jsonPath("$.tatsaechlichGezahlt").doesNotExist())
                .andExpect(jsonPath("$.vorschlagGezahltBrutto").doesNotExist())
                .andExpect(jsonPath("$.betragMitSkonto").doesNotExist());
        mvc.perform(patch(GEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"gezahltBrutto\":10}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bei Gutschriften wird kein Betrag erfasst."));
    }

    @Test
    void betragMitSkontoImDto() throws Exception {
        gd.setSkontoProzent(new BigDecimal("2"));
        gd.setSkontoTage(10);

        mvc.perform(put(BEZAHLT).with(buero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"bezahlt\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.betragMitSkonto").value(1166.20));
    }
}
