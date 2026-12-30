package org.example.kalkulationsprogramm.controller;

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
import org.example.kalkulationsprogramm.dto.Email.PostfachAbrufAntwort;
import org.example.kalkulationsprogramm.service.mail.PostfachAbruf;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** „Synchronisieren“ im Posteingang: für jeden Angemeldeten am PC, nur mit CSRF-Token. */
@WebMvcTest(controllers = PostfachAbrufController.class)
@Import({ SecurityConfig.class, PostfachAbrufControllerTest.EchteFilterBeans.class })
class PostfachAbrufControllerTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired MockMvc mockMvc;
    @MockitoBean FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean PostfachAbruf postfachAbruf;

    @Test
    @WithMockUser(username = "max")
    void jederAngemeldeteDarfAbrufen() throws Exception {
        given(postfachAbruf.jetzt()).willReturn(PostfachAbrufAntwort.fertig());

        mockMvc.perform(post("/api/emails/abrufen").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FERTIG"))
                .andExpect(jsonPath("$.meldung").isNotEmpty());
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        mockMvc.perform(post("/api/emails/abrufen").with(csrf())).andExpect(status().isUnauthorized());
        verify(postfachAbruf, never()).jetzt();
    }

    @Test
    @WithMockUser(username = "max")
    void ohneCsrf403() throws Exception {
        mockMvc.perform(post("/api/emails/abrufen")).andExpect(status().isForbidden());
        verify(postfachAbruf, never()).jetzt();
    }
}
