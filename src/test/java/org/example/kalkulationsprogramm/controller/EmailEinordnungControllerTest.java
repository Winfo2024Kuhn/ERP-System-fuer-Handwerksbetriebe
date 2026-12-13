package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.EmailPostfachZuordnungRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.service.FrontendUserProfileService;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungService;
import org.example.kalkulationsprogramm.service.einordnung.HandEntscheidung;
import org.example.kalkulationsprogramm.service.einordnung.OrdnerVerschiebung;
import org.example.kalkulationsprogramm.service.mail.SichtbareEmails;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Einordnungs-Knöpfe mit echter SecurityConfig und echtem Sichtbarkeits-Service: Erika sieht
 * info@ (Hauptpostfach), aber nicht max@. Der Kern ist gemockt – sein Verhalten prüft
 * {@code EinordnungServiceTest}.
 */
@WebMvcTest(controllers = EmailEinordnungController.class)
@Import({ SecurityConfig.class, EmailEinordnungControllerTest.EchteFilterBeans.class,
        PostfachSichtbarkeitService.class, SichtbareEmails.class })
class EmailEinordnungControllerTest {

    @org.springframework.boot.test.context.TestConfiguration
    static class EchteFilterBeans {
        @org.springframework.context.annotation.Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final long INFO_MAIL = 10L;
    private static final long FREMDE_MAIL = 20L;
    private static final List<String> KNOEPFE =
            List.of("mark-spam", "mark-not-spam", "mark-not-newsletter", "confirm-newsletter", "block-sender");

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private EmailRepository emailRepository;
    @MockitoBean private EmailAbsenderRepository postfachRepository;
    @MockitoBean private EmailPostfachZuordnungRepository zuordnungRepository;
    @MockitoBean private FrontendUserProfileService frontendUserProfileService;
    @MockitoBean private EinordnungService einordnungService;
    @MockitoBean private OrdnerVerschiebung ordnerVerschiebung;

    private Email infoMail;
    private Email fremdeMail;

    @BeforeEach
    void daten() {
        Mockito.reset(emailRepository, postfachRepository, zuordnungRepository, einordnungService, ordnerVerschiebung);
        EmailAbsender info = postfach(1L, "info@example.com", true, true);
        EmailAbsender max = postfach(3L, "max@example.com", false, false);
        given(postfachRepository.findByAktivTrueOrderBySortierungAscIdAsc()).willReturn(List.of(info, max));
        infoMail = mail(INFO_MAIL, info);
        fremdeMail = mail(FREMDE_MAIL, max);
        given(emailRepository.findById(INFO_MAIL)).willReturn(Optional.of(infoMail));
        given(emailRepository.findById(FREMDE_MAIL)).willReturn(Optional.of(fremdeMail));
        given(zuordnungRepository.findEmailIdsNurInAnderenPostfaechern(Set.of(1L))).willReturn(Set.of(FREMDE_MAIL));
    }

    private static EmailAbsender postfach(Long id, String adresse, boolean haupt, boolean fuerAlle) {
        EmailAbsender p = new EmailAbsender();
        p.setId(id);
        p.setEmailAdresse(adresse);
        p.setHauptpostfach(haupt);
        p.setSichtbarFuerAlle(fuerAlle);
        return p;
    }

    private static Email mail(Long id, EmailAbsender postfach) {
        Email e = new Email();
        e.setId(id);
        e.setDirection(EmailDirection.IN);
        e.setFromAddress("max@mustermann.example");
        e.setSubject("Anfrage Treppe");
        e.ordnePostfachZu(postfach, "INBOX", id);
        return e;
    }

    @Nested
    @DisplayName("Anmeldung und CSRF")
    class Zugriff {

        @Test
        void ohneAnmeldung401() throws Exception {
            for (String knopf : KNOEPFE) {
                mockMvc.perform(post("/api/emails/" + INFO_MAIL + "/" + knopf).with(csrf()))
                        .andExpect(status().isUnauthorized());
            }
            mockMvc.perform(post("/api/emails/bulk/move-to-folder").with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[10],\"targetFolder\":\"spam\"}"))
                    .andExpect(status().isUnauthorized());
            verifyNoInteractions(einordnungService, ordnerVerschiebung);
        }

        @Test
        @WithMockUser(username = "erika", roles = "USER")
        void ohneCsrf403() throws Exception {
            for (String knopf : KNOEPFE) {
                mockMvc.perform(post("/api/emails/" + INFO_MAIL + "/" + knopf)).andExpect(status().isForbidden());
            }
            mockMvc.perform(post("/api/emails/bulk/move-to-folder")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[10],\"targetFolder\":\"spam\"}"))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(einordnungService, ordnerVerschiebung);
        }
    }

    @Nested
    @DisplayName("Knöpfe an einer Mail")
    @WithMockUser(username = "erika", roles = "USER")
    class Knoepfe {

        @Test
        void istSpam() throws Exception {
            mockMvc.perform(post("/api/emails/" + INFO_MAIL + "/mark-spam").with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(content().string("E-Mail als Spam markiert."));
            verify(einordnungService).entscheideVonHand(infoMail, HandEntscheidung.SPAM, "erika");
        }

        @Test
        void keinSpam() throws Exception {
            mockMvc.perform(post("/api/emails/" + INFO_MAIL + "/mark-not-spam").with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(content().string("E-Mail als kein Spam markiert."));
            verify(einordnungService).entscheideVonHand(infoMail, HandEntscheidung.KEIN_SPAM, "erika");
        }

        @Test
        void keinNewsletter() throws Exception {
            mockMvc.perform(post("/api/emails/" + INFO_MAIL + "/mark-not-newsletter").with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(content().string("E-Mail in den Posteingang verschoben."));
            verify(einordnungService).entscheideVonHand(infoMail, HandEntscheidung.KEIN_NEWSLETTER, "erika");
        }

        @Test
        void newsletterBestaetigen() throws Exception {
            mockMvc.perform(post("/api/emails/" + INFO_MAIL + "/confirm-newsletter").with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(content().string("Newsletter bestätigt."));
            verify(einordnungService).entscheideVonHand(infoMail, HandEntscheidung.NEWSLETTER, "erika");
        }

        @Test
        @SuppressWarnings("unchecked")
        void absenderSperrenNurUeberSichtbareMails() throws Exception {
            given(einordnungService.sperreAbsender(eq(infoMail), any(), eq("erika"))).willReturn(3);

            mockMvc.perform(post("/api/emails/" + INFO_MAIL + "/block-sender").with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(content().string("Absender gesperrt, 3 E-Mails nach Spam verschoben."));

            ArgumentCaptor<Predicate<Email>> sichtbar = ArgumentCaptor.forClass(Predicate.class);
            verify(einordnungService).sperreAbsender(eq(infoMail), sichtbar.capture(), eq("erika"));
            org.assertj.core.api.Assertions.assertThat(sichtbar.getValue().test(infoMail)).isTrue();
            org.assertj.core.api.Assertions.assertThat(sichtbar.getValue().test(fremdeMail)).isFalse();
        }

        @Test
        void zugeordneteMailAlsSpam400MitMeldungDesKerns() throws Exception {
            String meldung = "Diese E-Mail ist zugeordnet und kann nicht als Spam markiert werden.";
            org.mockito.BDDMockito.willThrow(
                    new org.example.kalkulationsprogramm.exception.UngueltigeEingabeException(meldung))
                    .given(einordnungService).entscheideVonHand(infoMail, HandEntscheidung.SPAM, "erika");

            mockMvc.perform(post("/api/emails/" + INFO_MAIL + "/mark-spam").with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(meldung));
        }

        @Test
        void eigeneAdresseSperren400MitMeldungDesKerns() throws Exception {
            String meldung = "Eigene Adressen können nicht gesperrt werden.";
            given(einordnungService.sperreAbsender(eq(infoMail), any(), eq("erika")))
                    .willThrow(new org.example.kalkulationsprogramm.exception.UngueltigeEingabeException(meldung));

            mockMvc.perform(post("/api/emails/" + INFO_MAIL + "/block-sender").with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(meldung));
        }

        @Test
        void absenderSperrenOhneAbsender400() throws Exception {
            infoMail.setFromAddress("  ");

            mockMvc.perform(post("/api/emails/" + INFO_MAIL + "/block-sender").with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Diese E-Mail hat keinen Absender."));
            verifyNoInteractions(einordnungService);
        }

        @Test
        void fremdeUndUnbekannteMail404() throws Exception {
            for (String knopf : KNOEPFE) {
                for (long id : new long[] { FREMDE_MAIL, 404L }) {
                    mockMvc.perform(post("/api/emails/" + id + "/" + knopf).with(csrf()))
                            .andExpect(status().isNotFound())
                            .andExpect(jsonPath("$.message").value("E-Mail nicht gefunden."));
                }
            }
            verifyNoInteractions(einordnungService);
        }

        @ParameterizedTest
        @ValueSource(strings = { "abc", "0", "-5", "1%20OR%201=1", "%3Cscript%3Ealert(1)",
                "99999999999999999999" })
        void ungueltigeIds400(String id) throws Exception {
            for (String knopf : KNOEPFE) {
                mockMvc.perform(post("/api/emails/" + id + "/" + knopf).with(csrf()))
                        .andExpect(status().isBadRequest());
            }
            verifyNoInteractions(einordnungService);
        }

        @Test
        void endgueltigLoeschenGibtEsNichtMehr() throws Exception {
            mockMvc.perform(delete("/api/emails/" + INFO_MAIL + "/permanent").with(csrf()))
                    .andExpect(status().is4xxClientError());
            verifyNoInteractions(einordnungService);
            verify(emailRepository, never()).delete(any());
        }
    }

    @Nested
    @DisplayName("Verschieben")
    @WithMockUser(username = "erika", roles = "USER")
    class Verschieben {

        private org.springframework.test.web.servlet.ResultActions verschiebe(String json) throws Exception {
            return mockMvc.perform(post("/api/emails/bulk/move-to-folder").with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(json));
        }

        @Test
        void fremdeMailsWerdenStillUebergangen() throws Exception {
            given(emailRepository.findAllById(List.of(INFO_MAIL, FREMDE_MAIL))).willReturn(List.of(infoMail, fremdeMail));
            given(ordnerVerschiebung.verschiebe(List.of(infoMail), OrdnerVerschiebung.Ziel.SPAM, "erika"))
                    .willReturn(1);

            verschiebe("{\"ids\":[10,20,null,10],\"targetFolder\":\"spam\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.moved").value(1));
        }

        @Test
        void pflichtfelderUndUngueltigesZiel400() throws Exception {
            verschiebe("{\"targetFolder\":\"spam\"}").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Bitte E-Mails und Ziel-Ordner angeben."));
            verschiebe("{\"ids\":[10]}").andExpect(status().isBadRequest());
            verschiebe("{\"ids\":[10],\"targetFolder\":\"<script>alert(1)</script>\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Diesen Ordner gibt es nicht."));
            verschiebe("{\"ids\":[10],\"targetFolder\":\"spam' OR '1'='1\"}").andExpect(status().isBadRequest());
            verschiebe("{\"ids\":[\"10; DROP TABLE email\"],\"targetFolder\":\"spam\"}")
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(ordnerVerschiebung);
            verify(emailRepository, never()).findAllById(anyList());
        }

        @Test
        void zuVieleMailsAufEinmal400() throws Exception {
            List<Long> ids = new ArrayList<>(IntStream.rangeClosed(1, 1001).mapToObj(Long::valueOf).toList());

            verschiebe("{\"ids\":" + ids + ",\"targetFolder\":\"trash\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Bitte höchstens 1000 E-Mails auf einmal verschieben."));
            verifyNoInteractions(ordnerVerschiebung);
        }

        @Test
        void leereListeVerschiebtNichts() throws Exception {
            given(ordnerVerschiebung.verschiebe(List.of(), OrdnerVerschiebung.Ziel.INBOX, "erika")).willReturn(0);

            verschiebe("{\"ids\":[],\"targetFolder\":\"inbox\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.moved").value(0));
        }
    }
}
