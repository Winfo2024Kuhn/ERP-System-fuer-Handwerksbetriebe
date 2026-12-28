package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.controller.DatevExportController;
import org.example.kalkulationsprogramm.controller.DatevKonfigurationController;
import org.example.kalkulationsprogramm.controller.FeiertagController;
import org.example.kalkulationsprogramm.controller.MonatsabschlussController;
import org.example.kalkulationsprogramm.controller.MonatsabschlussUebersichtController;
import org.example.kalkulationsprogramm.controller.ZeitberichtController;
import org.example.kalkulationsprogramm.controller.ZeitkontenmodellController;
import org.example.kalkulationsprogramm.controller.ZeitkontoController;
import org.example.kalkulationsprogramm.controller.ZeitkontoKorrekturController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;

/**
 * Wächter: Feiertage, Zeitkonten, Report Centre und Monatsabschluss gehören am PC nur Admins. Ein
 * neuer Endpunkt in diesen Controllern ist automatisch gesperrt; frei sind nur die hier genannten.
 */
class NurAdminZeiterfassungAbdeckungTest {

    private static final List<Class<?>> NUR_ADMIN_CONTROLLER = List.of(FeiertagController.class,
            ZeitkontoController.class, ZeitkontenmodellController.class, ZeitberichtController.class,
            MonatsabschlussController.class, MonatsabschlussUebersichtController.class,
            DatevExportController.class, DatevKonfigurationController.class);

    private final NurAdminAmPcInterceptor interceptor = new NurAdminAmPcInterceptor();

    @AfterEach
    void abmelden() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Ohne Admin-Rolle sind nur drei lesende Endpunkte erreichbar")
    void nurDreiAusnahmen() {
        assertThat(freiOhneAdmin(NUR_ADMIN_CONTROLLER)).containsExactlyInAnyOrder("FeiertagController.getFeiertageZwischen",
                "MonatsabschlussController.berechtigung", "MonatsabschlussController.status");
    }

    @Test
    @DisplayName("Admins und die Handy-App hält diese Regel nirgends auf")
    void adminUndHandyFrei() {
        for (Object[] wer : List.of(new Object[] { "admin@example.com", "ROLE_ADMIN" },
                new Object[] { new MobilePrincipal(7L), "ROLE_MOBILE" })) {
            anmelden(wer[0], (String) wer[1]);
            assertThat(endpunkte(NUR_ADMIN_CONTROLLER)).isNotEmpty()
                    .allSatisfy(e -> assertThat(interceptor.preHandle(null, null, e)).isTrue());
        }
    }

    @Test
    @DisplayName("Die Ausnahme gilt nur an der Methode, nicht für den Rest des Controllers")
    void ausnahmeNurAnDerMethode() throws Exception {
        anmelden("max@example.com", "ROLE_USER");
        HandlerMethod liste = new HandlerMethod(Mockito.mock(FeiertagController.class),
                FeiertagController.class.getMethod("getFeiertage", int.class));
        assertThatThrownBy(() -> interceptor.preHandle(null, null, liste))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Feiertage");
    }

    @Test
    @DisplayName("Stunden und Urlaubstage korrigieren nur Admins, lesen dürfen alle mit Zeiterfassungs-Recht")
    void korrekturenOhneAdminNurLesen() {
        assertThat(freiOhneAdmin(List.of(ZeitkontoKorrekturController.class))).containsExactlyInAnyOrder(
                "ZeitkontoKorrekturController.getKorrekturenByMitarbeiter",
                "ZeitkontoKorrekturController.getAuditHistorie", "ZeitkontoKorrekturController.getSumme");
    }

    /** Alle Endpunkte, die ohne Admin-Rolle durchkommen; die übrigen müssen mit 403 sagen, dass das nur Admins dürfen. */
    private List<String> freiOhneAdmin(List<Class<?>> controller) {
        anmelden("max@example.com", "ROLE_USER");
        List<String> frei = new ArrayList<>();
        for (HandlerMethod endpunkt : endpunkte(controller)) {
            try {
                interceptor.preHandle(null, null, endpunkt);
                frei.add(endpunkt.getMethod().getDeclaringClass().getSimpleName() + "." + endpunkt.getMethod().getName());
            } catch (ResponseStatusException e) {
                assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
                assertThat(e.getReason()).contains("nur Admins");
            }
        }
        return frei;
    }

    private static List<HandlerMethod> endpunkte(List<Class<?>> controllerKlassen) {
        List<HandlerMethod> ergebnis = new ArrayList<>();
        for (Class<?> controller : controllerKlassen) {
            Object bean = Mockito.mock(controller);
            for (Method methode : controller.getDeclaredMethods()) {
                if (AnnotatedElementUtils.hasAnnotation(methode, RequestMapping.class)) {
                    ergebnis.add(new HandlerMethod(bean, methode));
                }
            }
        }
        return ergebnis;
    }

    private static void anmelden(Object principal, String rolle) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, AuthorityUtils.createAuthorityList(rolle)));
    }
}
