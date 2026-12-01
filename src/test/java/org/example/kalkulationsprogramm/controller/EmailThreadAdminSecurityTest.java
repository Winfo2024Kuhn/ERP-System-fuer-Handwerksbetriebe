package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.Email.RebuildEmailThreadsResultDto;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.EmailBlacklistRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.ContactService;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.EmailAutoAssignmentService;
import org.example.kalkulationsprogramm.service.EmailImportService;
import org.example.kalkulationsprogramm.service.EmailNachlaeufe;
import org.example.kalkulationsprogramm.service.EmailServerLoeschung;
import org.example.kalkulationsprogramm.service.EmailThreadService;
import org.example.kalkulationsprogramm.service.InquiryDetectionService;
import org.example.kalkulationsprogramm.service.SpamBayesService;
import org.example.kalkulationsprogramm.service.SpamFilterService;
import org.example.kalkulationsprogramm.service.SteuerberaterKontaktService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Hält fest, dass die Verlaufs-Bereinigung ({@code /api/emails/admin/rebuild-threads}) nur
 * für Admins erreichbar ist und ohne ausdrückliche Angabe nur einen Probelauf macht.
 */
@WebMvcTest(controllers = UnifiedEmailController.class)
@Import({ SecurityConfig.class, EmailThreadAdminSecurityTest.EchteFilterBeans.class,
        org.example.kalkulationsprogramm.service.mail.liste.EmailListenDtoMapper.class, org.example.kalkulationsprogramm.service.mail.liste.SteuerberaterOrdner.class })
@org.springframework.test.context.TestPropertySource(properties = "file.mail-attachment-dir=target/test-attachments")
class EmailThreadAdminSecurityTest {

    /** Echter Cloudflare-Filter: MockMvc initialisiert jeden Filter der Kette (siehe ProjektWartungControllerSecurityTest). */
    @org.springframework.boot.test.context.TestConfiguration
    static class EchteFilterBeans {
        @org.springframework.context.annotation.Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private org.example.kalkulationsprogramm.service.FreigabeEmpfaengerService freigabeEmpfaengerService;
    @MockitoBean private org.example.kalkulationsprogramm.service.FreigabeAbloesungService freigabeAbloesungService;
    @MockitoBean private org.example.kalkulationsprogramm.service.EmailDraftService emailDraftService;
    @MockitoBean private org.example.kalkulationsprogramm.service.mail.SentMailArchiver sentMailArchiver;
    @MockitoBean private EmailRepository emailRepository;
    @MockitoBean private org.example.kalkulationsprogramm.service.EmailGelesenService emailGelesenService;
    @MockitoBean private org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService postfachSichtbarkeitService;
    @MockitoBean private ProjektRepository projektRepository;
    @MockitoBean private AnfrageRepository anfrageRepository;
    @MockitoBean private LieferantenRepository lieferantenRepository;
    @MockitoBean private org.example.kalkulationsprogramm.service.EmailLieferantVerknuepfungService emailLieferantVerknuepfungService;
    @MockitoBean private KundeRepository kundeRepository;
    @MockitoBean private EmailAutoAssignmentService emailAutoAssignmentService;
    @MockitoBean private EmailImportService emailImportService;
    @MockitoBean private EmailNachlaeufe emailNachlaeufe;
    @MockitoBean private EmailServerLoeschung emailServerLoeschung;
    @MockitoBean private org.example.kalkulationsprogramm.service.EmailAttachmentProcessingService emailAttachmentProcessingService;
    @MockitoBean private SpamFilterService spamFilterService;
    @MockitoBean private InquiryDetectionService inquiryDetectionService;
    @MockitoBean private EmailBlacklistRepository emailBlacklistRepository;
    @MockitoBean private ProjektDokumentRepository projektDokumentRepository;
    @MockitoBean private AnfrageDokumentRepository anfrageDokumentRepository;
    @MockitoBean private DateiSpeicherService dateiSpeicherService;
    @MockitoBean private ContactService contactService;
    @MockitoBean private SpamBayesService spamBayesService;
    @MockitoBean private EmailThreadService emailThreadService;
    @MockitoBean private org.example.kalkulationsprogramm.service.SystemSettingsService systemSettingsService;
    @MockitoBean private org.example.kalkulationsprogramm.service.EmailAbsenderService emailAbsenderService;
    @MockitoBean private org.example.kalkulationsprogramm.service.FrontendUserProfileService frontendUserProfileService;
    @MockitoBean private SteuerberaterKontaktService steuerberaterKontaktService;
    @MockitoBean private org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService lieferantDokumentZugriffService;
    @MockitoBean private org.example.kalkulationsprogramm.service.WeiterleitungAnhaengeService weiterleitungAnhaengeService;
    @MockitoBean private org.example.kalkulationsprogramm.service.PostfachService postfachService;
    @MockitoBean private org.example.kalkulationsprogramm.service.PostfachVersandService postfachVersandService;
    @MockitoBean private org.example.kalkulationsprogramm.service.AusgangsmailService ausgangsmailService;

    @org.junit.jupiter.api.BeforeEach
    void gelesenWieBisher() {
        org.example.kalkulationsprogramm.service.GelesenTestHilfe.wieGemeinsam(emailGelesenService);
    }

    @Test
    @DisplayName("Ohne Anmeldung kein Zugriff")
    void anonymWirdAbgewiesen() throws Exception {
        mockMvc.perform(post("/api/emails/admin/rebuild-threads").with(csrf()))
                .andExpect(status().isUnauthorized());
        verify(emailNachlaeufe, never()).bereinigeThreadVerknuepfungen(anyBoolean());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Normaler Benutzer darf nicht bereinigen")
    void normalerBenutzerWirdAbgewiesen() throws Exception {
        mockMvc.perform(post("/api/emails/admin/rebuild-threads").param("probelauf", "false").with(csrf()))
                .andExpect(status().isForbidden());
        verify(emailNachlaeufe, never()).bereinigeThreadVerknuepfungen(anyBoolean());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Admin bekommt ohne Angabe einen Probelauf")
    void adminStandardIstProbelauf() throws Exception {
        given(emailNachlaeufe.bereinigeThreadVerknuepfungen(true)).willReturn(new RebuildEmailThreadsResultDto(3215, 12, 33));

        mockMvc.perform(post("/api/emails/admin/rebuild-threads").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processed").value(3215))
                .andExpect(jsonPath("$.relinked").value(12))
                .andExpect(jsonPath("$.cleared").value(33));
        verify(emailNachlaeufe, never()).bereinigeThreadVerknuepfungen(false);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Admin speichert nur mit probelauf=false")
    void adminSpeichertMitProbelaufFalse() throws Exception {
        given(emailNachlaeufe.bereinigeThreadVerknuepfungen(false)).willReturn(new RebuildEmailThreadsResultDto(10, 1, 1));

        mockMvc.perform(post("/api/emails/admin/rebuild-threads").param("probelauf", "false").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cleared").value(1));
        verify(emailNachlaeufe).bereinigeThreadVerknuepfungen(false);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Ungültiger probelauf-Wert wird abgelehnt")
    void ungueltigerProbelaufWert() throws Exception {
        mockMvc.perform(post("/api/emails/admin/rebuild-threads").param("probelauf", "'; DROP TABLE email; --").with(csrf()))
                .andExpect(status().isBadRequest());
        verify(emailNachlaeufe, never()).bereinigeThreadVerknuepfungen(anyBoolean());
    }
}
