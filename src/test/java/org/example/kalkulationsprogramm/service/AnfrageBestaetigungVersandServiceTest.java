package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.service.mail.AnfrageMailVersand;
import org.example.kalkulationsprogramm.service.terminkalender.AnfrageAntwortFrist;
import org.example.kalkulationsprogramm.service.terminkalender.AnfrageFristEinstellung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

class AnfrageBestaetigungVersandServiceTest {

    private EmailTextTemplateService emailTextTemplateService;
    private AnfrageMailVersand mailVersand;
    private AnfrageAntwortFrist antwortFrist;
    private AnfrageBestaetigungVersandService service;

    @BeforeEach
    void setUp() {
        emailTextTemplateService = Mockito.mock(EmailTextTemplateService.class);
        mailVersand = Mockito.mock(AnfrageMailVersand.class);
        antwortFrist = Mockito.mock(AnfrageAntwortFrist.class);
        given(antwortFrist.einstellung()).willReturn(new AnfrageFristEinstellung(true, 3, 4));
        given(antwortFrist.datumFuer(LocalDate.of(2026, 5, 11), 4)).willReturn(LocalDate.of(2026, 5, 15));
        given(mailVersand.versende(any(), any())).willReturn(true);
        service = new AnfrageBestaetigungVersandService(emailTextTemplateService, antwortFrist, mailVersand);
    }

    @Test
    void rendertVorlageMitFunnelDatenUndVersendetAnErstenEmpfaenger() throws Exception {
        Anfrage anfrage = baseAnfrage();
        given(emailTextTemplateService.render(eq("WEBSITE_ANFRAGE_BESTAETIGUNG"), any()))
                .willReturn(new EmailService.EmailContent(
                        "Anfrage erhalten – {{KUNDENNAME}}",
                        "<p>{{ANREDE}}</p><p>{{NACHRICHT}}</p>"));

        // Render erwartet die fertige Substitution — wir simulieren das hier,
        // indem wir Subject/Body bereits aufgeloest zurueckgeben (siehe oben)
        // und nur pruefen, dass der erwartete Kontext durchgereicht wurde.
        boolean ok = service.versendeBestaetigung(anfrage, "Max", "Mustermann", "Bitte um Angebot");

        assertThat(ok).isTrue();
        ArgumentCaptor<Map<String, String>> ctxCaptor = mapCaptor();
        verify(emailTextTemplateService).render(eq("WEBSITE_ANFRAGE_BESTAETIGUNG"), ctxCaptor.capture());
        Map<String, String> ctx = ctxCaptor.getValue();
        assertThat(ctx).containsEntry("ANREDE", "Hallo Max Mustermann");
        assertThat(ctx).containsEntry("KUNDENNAME", "Max Mustermann");
        assertThat(ctx).containsEntry("VORNAME", "Max");
        assertThat(ctx).containsEntry("NACHNAME", "Mustermann");
        assertThat(ctx).containsEntry("BAUVORHABEN", "Neubau - Wohnhaus");
        assertThat(ctx).containsEntry("NACHRICHT", "Bitte um Angebot");
        assertThat(ctx).containsEntry("ANFRAGE_DATUM", LocalDate.of(2026, 5, 11)
                .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")));
        assertThat(ctx).containsEntry("ANFRAGENUMMER", "42");
        assertThat(ctx).containsEntry("ANTWORTFRIST", "3–4 Werktage");
        assertThat(ctx).containsEntry("ANTWORTFRIST_DATUM", "15.05.2026");

        // Als automatische Bestätigung: Sonst sperrt sie das Löschen der Webseiten-Anfrage (Issue #272).
        verify(mailVersand).versende(anfrage, new AnfrageMailVersand.Mail("max@example.de",
                "Anfrage erhalten – {{KUNDENNAME}}", "<p>{{ANREDE}}</p><p>{{NACHRICHT}}</p>").alsAutomatischeBestaetigung());
    }

    /**
     * Der Kontext enthält Klartext; die XSS-Maskierung übernimmt EmailTextTemplateService
     * beim Einsetzen in den HTML-Body (siehe EmailTextTemplateServiceTest). Doppelt
     * maskiert würde der Kunde "&amp;lt;" lesen.
     */
    @Test
    void kontextEnthaeltKlartextMaskierungMachtDerTemplateService() {
        Anfrage anfrage = baseAnfrage();
        given(emailTextTemplateService.render(anyString(), any()))
                .willReturn(new EmailService.EmailContent("Subject", "Body"));

        service.versendeBestaetigung(anfrage, "Max", "Mustermann",
                "<script>alert(1)</script>");

        ArgumentCaptor<Map<String, String>> ctxCaptor = mapCaptor();
        verify(emailTextTemplateService).render(anyString(), ctxCaptor.capture());
        assertThat(ctxCaptor.getValue().get("NACHRICHT")).isEqualTo("<script>alert(1)</script>");
    }

    @Test
    void brichtAbWennKeineEmpfaengerMailHinterlegt() {
        Anfrage anfrage = baseAnfrage();
        anfrage.setKundenEmails(new ArrayList<>());

        boolean ok = service.versendeBestaetigung(anfrage, "Max", "Mustermann", "Hallo");

        assertThat(ok).isFalse();
        verify(emailTextTemplateService, never()).render(anyString(), any());
    }

    @Test
    void brichtAbWennKeineAktiveVorlageExistiert() throws Exception {
        Anfrage anfrage = baseAnfrage();
        given(emailTextTemplateService.render(anyString(), any())).willReturn(null);

        boolean ok = service.versendeBestaetigung(anfrage, "Max", "Mustermann", "Hallo");

        assertThat(ok).isFalse();
        verify(mailVersand, never()).versende(any(), any());
    }

    @Test
    void meldetWennDieMailNichtRausging() {
        given(emailTextTemplateService.render(anyString(), any()))
                .willReturn(new EmailService.EmailContent("Subject", "Body"));
        given(mailVersand.versende(any(), any())).willReturn(false);

        assertThat(service.versendeBestaetigung(baseAnfrage(), "Max", "Mustermann", "Hallo")).isFalse();
    }

    @Test
    void schlucktExceptionsDamitFunnelPersistenzNichtScheitert() {
        Anfrage anfrage = baseAnfrage();
        given(emailTextTemplateService.render(anyString(), any()))
                .willThrow(new RuntimeException("DB down"));

        // Darf nicht propagieren — sonst rollbackt die Funnel-Transaktion.
        boolean ok = service.versendeBestaetigung(anfrage, "Max", "Mustermann", "Hallo");

        assertThat(ok).isFalse();
    }

    @Test
    void antwortfrist_gleicheWerte_undFehlerBeimDatum_lassenDieMailTrotzdemRaus() {
        given(antwortFrist.einstellung()).willReturn(new AnfrageFristEinstellung(true, 1, 1));
        given(antwortFrist.datumFuer(any(), Mockito.anyInt())).willThrow(new IllegalStateException("Feiertage weg"));
        given(emailTextTemplateService.render(eq("WEBSITE_ANFRAGE_BESTAETIGUNG"), any()))
                .willReturn(new EmailService.EmailContent("Anfrage erhalten", "<p>Hallo</p>"));

        assertThat(service.versendeBestaetigung(baseAnfrage(), "Max", "Mustermann", "")).isTrue();

        ArgumentCaptor<Map<String, String>> ctxCaptor = mapCaptor();
        verify(emailTextTemplateService).render(eq("WEBSITE_ANFRAGE_BESTAETIGUNG"), ctxCaptor.capture());
        assertThat(ctxCaptor.getValue()).containsEntry("ANTWORTFRIST", "1 Werktag")
                .containsEntry("ANTWORTFRIST_DATUM", "");
    }

    private static Anfrage baseAnfrage() {
        Anfrage a = new Anfrage();
        a.setId(42L);
        a.setBauvorhaben("Neubau - Wohnhaus");
        a.setAnlegedatum(LocalDate.of(2026, 5, 11));
        a.setKundenEmails(new ArrayList<>(List.of("max@example.de")));
        return a;
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<Map<String, String>> mapCaptor() {
        return ArgumentCaptor.forClass(Map.class);
    }
}
