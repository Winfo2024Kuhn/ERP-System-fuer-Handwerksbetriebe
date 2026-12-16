package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.example.kalkulationsprogramm.controller.BaustellenblattController;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.baustellenblatt.BaustellenblattPdf;
import org.example.kalkulationsprogramm.service.baustellenblatt.BaustellenblattPdfService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Baustellenblatt mit den echten Security-Ketten: nur für angemeldete PC-Sitzungen, nie für die
 * Handy-App (nicht in {@link MobileApiPolicy}).
 */
@WebMvcTest(controllers = BaustellenblattController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({SecurityConfig.class, MobileUrlaubsantragSecurityTest.FilterBeans.class})
class BaustellenblattSecurityTest {

    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private MitarbeiterRepository mitarbeiter;
    @MockitoBean org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @MockitoBean private BaustellenblattPdfService service;

    @BeforeEach
    void aktiverMitarbeiterMitHandyCode() {
        Mitarbeiter mitarbeiterMitCode = new Mitarbeiter();
        mitarbeiterMitCode.setId(7L);
        mitarbeiterMitCode.setAktiv(true);
        when(anmeldeCodes.findeAktiven(TOKEN)).thenReturn(Optional.of(mitarbeiterMitCode));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/projekte/5/baustellenblatt.pdf", "/api/anfragen/5/baustellenblatt.pdf"})
    void ohneAnmeldungGibt401(String pfad) throws Exception {
        mvc.perform(get(pfad)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/projekte/5/baustellenblatt.pdf", "/api/anfragen/5/baustellenblatt.pdf"})
    void handyAppDarfDasBlattNichtAbrufen(String pfad) throws Exception {
        mvc.perform(get(pfad).header("X-Auth-Token", TOKEN)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
        assertThat(MobileApiPolicy.allows("GET", pfad)).isFalse();
    }

    @Test
    @WithMockUser
    void angemeldetePcSitzungBekommtDasBlatt() throws Exception {
        when(service.fuerProjekt(anyLong())).thenReturn(new BaustellenblattPdf(new byte[] {1}, "Baustellenblatt_5.pdf"));
        when(service.fuerAnfrage(anyLong())).thenReturn(new BaustellenblattPdf(new byte[] {1}, "Baustellenblatt_Anfrage_5.pdf"));

        mvc.perform(get("/api/projekte/5/baustellenblatt.pdf")).andExpect(status().isOk());
        mvc.perform(get("/api/anfragen/5/baustellenblatt.pdf")).andExpect(status().isOk());
    }
}
