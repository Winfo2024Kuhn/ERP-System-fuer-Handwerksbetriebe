package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.service.finanzen.FinanzenSichtbarkeitService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ResponseStatusException;

/** Serverschutz „Finanzen & Controlling“. Dummy-Daten: Max Mustermann. */
class FinanzenZugriffInterceptorTest {

    private final FinanzenSichtbarkeitService service = mock(FinanzenSichtbarkeitService.class);

    @SuppressWarnings("unchecked")
    private FinanzenZugriffInterceptor interceptor(FinanzenSichtbarkeitService s) {
        ObjectProvider<FinanzenSichtbarkeitService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(s);
        return new FinanzenZugriffInterceptor(provider);
    }

    private static void anmelden(Object principal) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
    }

    private static FrontendUserPrincipal pc() {
        return new FrontendUserPrincipal(70L, "max@example.com", "Max Mustermann", "", true, Set.of(FrontendUserRole.USER));
    }

    private boolean aufruf(FinanzenZugriffInterceptor i) {
        return i.preHandle(new MockHttpServletRequest("GET", "/api/feste-kosten"), new MockHttpServletResponse(),
                new Object());
    }

    @AfterEach
    void abmelden() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void pcOhneRecht_403MitKlartext() {
        anmelden(pc());
        when(service.darfFinanzenSehen(any())).thenReturn(false);

        assertThatThrownBy(() -> aufruf(interceptor(service)))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> {
                    ResponseStatusException rse = (ResponseStatusException) e;
                    assertThat(rse.getStatusCode().value()).isEqualTo(403);
                    assertThat(rse.getReason()).isEqualTo(
                            "Sie haben keinen Zugriff auf Finanzen & Controlling. Fragen Sie Ihren Administrator.");
                });
    }

    @Test
    void pcMitRecht_laeuftDurch() {
        anmelden(pc());
        when(service.darfFinanzenSehen(any())).thenReturn(true);
        assertThat(aufruf(interceptor(service))).isTrue();
    }

    @Test
    void handyAppWirdGesperrt() {
        anmelden(new MobilePrincipal(9L));
        when(service.darfFinanzenSehen(any())).thenReturn(false);
        assertThatThrownBy(() -> aufruf(interceptor(service))).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void ohneAnmeldungEntscheidetSpringSecurity() {
        assertThat(aufruf(interceptor(service))).isTrue();
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("schluessel", "anonym",
                AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        assertThat(aufruf(interceptor(service))).isTrue();
        verifyNoInteractions(service);
    }

    @Test
    void ohneServiceImKontext_laeuftDurch() {
        anmelden(pc());
        assertThat(aufruf(interceptor(null))).isTrue();
    }

    @Test
    void pfadlisten_sperrenFinanzenUndLassenGemeinsamGenutztesFrei() {
        AntPathMatcher matcher = new AntPathMatcher();
        Predicate<String> gesperrt = pfad ->
                FinanzenZugriffInterceptor.GESPERRTE_PFADE.stream().anyMatch(m -> matcher.match(m, pfad))
                        && FinanzenZugriffInterceptor.FREIE_PFADE.stream().noneMatch(m -> matcher.match(m, pfad));

        assertThat(gesperrt).accepts(
                "/api/feste-kosten", "/api/feste-kosten/5", "/api/feste-kosten/vorschlaege",
                "/api/offene-posten/eingang", "/api/offene-posten/eingang/3/bezahlt",
                "/api/projekte/offene-posten", "/api/projekte/offene-posten/bezahlt",
                "/api/projekte/dokumente/7/bezahlt",
                "/api/mahnwesen/mahnungen/7/druck-vorbereiten", "/api/mahnwesen/mahnungen/7/gedruckt",
                "/api/projekte/umsatz/statistiken", "/api/projekte/umsatz/lieferanten-performance",
                "/api/rechnungsuebersicht/ausgang", "/api/rechnungsuebersicht/merge-pdf",
                "/api/buchhaltung/belege", "/api/buchhaltung/belege/4", "/api/buchhaltung/kassenbuch",
                "/api/buchhaltung/kasse/saldo", "/api/buchhaltung/sachkonten", "/api/buchhaltung/kasse/uebersicht",
                "/api/buchhaltung/kasse/ehegattengehalt/uebergabe", "/api/buchhaltung/belege/4/anhaenge/1",
                "/api/buchhaltung/steuerberater/paket",
                "/api/miete/mietobjekte", "/api/miete/mietobjekte/2/jahresabrechnung",
                "/api/firma/kostenstellen", "/api/firma/kostenstellen/3",
                "/api/kostenstellen-auswertung/3/kennzahlen",
                "/api/bestellungen-uebersicht/kostenstellen/auswertung");
        assertThat(gesperrt).rejects(
                "/api/finanzen/sichtbarkeit",
                "/api/buchhaltung/mobile/belege/4", "/api/scans", "/api/wareneingang/stand",
                "/api/buchhaltung/belege/4/datei", "/api/buchhaltung/me/permissions", "/api/buchhaltung/mwst-rechner",
                "/api/bestellungen-uebersicht/kostenstellen", "/api/projekte", "/api/projekte/7",
                "/api/projekte/7/dokumente", "/api/firma", "/api/lieferanten", "/api/benachrichtigungen",
                "/api/verrechnungslohn/2026", "/api/bwa");
    }
}
