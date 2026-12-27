package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.service.EmailAbsenderService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(EmailController.class)
@AutoConfigureMockMvc(addFilters = false)
class EmailControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SystemSettingsService systemSettingsService;

    @MockitoBean
    private EmailAbsenderService emailAbsenderService;

    @Nested
    @DisplayName("GET /api/email/from-addresses")
    class FromAddresses {

        @Test
        @DisplayName("Liefert aktive Absender ohne User-Parameter")
        void liefertAktiveAbsender() throws Exception {
            given(emailAbsenderService.getPrioritizedFromAddresses(isNull()))
                    .willReturn(List.of("info@example.com", "buchhaltung@example.com"));

            mockMvc.perform(get("/api/email/from-addresses"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0]").value("info@example.com"))
                    .andExpect(jsonPath("$[1]").value("buchhaltung@example.com"));
        }

        @Test
        @DisplayName("Delegiert frontendUserId an Service")
        void delegiertFrontendUserId() throws Exception {
            given(emailAbsenderService.getPrioritizedFromAddresses(15L))
                    .willReturn(List.of("user@example.com", "info@example.com"));

            mockMvc.perform(get("/api/email/from-addresses?frontendUserId=15"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0]").value("user@example.com"))
                    .andExpect(jsonPath("$[1]").value("info@example.com"));
        }
    }

    @Nested
    @DisplayName("GET /api/email/dokument-absender")
    class DokumentAbsender {

        @Test
        @DisplayName("Eigenes Postfach: aktiv und dessen Adresse, sonst nichts (keine Zugangsdaten)")
        void eigenesPostfach() throws Exception {
            given(systemSettingsService.nutztDokumentMailKonto()).willReturn(true);
            given(systemSettingsService.getDokumentMailKonto()).willReturn(new SystemSettingsService.MailKonto(
                    "smtp.example.com", 587, "benutzer", "dummy", "rechnung@example.com", "Musterbetrieb"));

            mockMvc.perform(get("/api/email/dokument-absender"))
                    .andExpect(status().isOk())
                    .andExpect(content().json("{\"aktiv\":true,\"address\":\"rechnung@example.com\"}", JsonCompareMode.STRICT));
        }

        @Test
        @DisplayName("Kein eigenes Postfach: nicht aktiv und keine Adresse")
        void keinEigenesPostfach() throws Exception {
            given(systemSettingsService.nutztDokumentMailKonto()).willReturn(false);

            mockMvc.perform(get("/api/email/dokument-absender"))
                    .andExpect(status().isOk())
                    .andExpect(content().json("{\"aktiv\":false,\"address\":null}", JsonCompareMode.STRICT));
        }
    }
}
