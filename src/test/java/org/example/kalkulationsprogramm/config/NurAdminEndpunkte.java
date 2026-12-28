package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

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
 * Gemeinsames Werkzeug der Wächter-Tests zu {@link NurAdminAmPc}: findet alle Endpunkte eines Controllers und prüft
 * sie über den echten {@link NurAdminAmPcInterceptor}. Danach mit {@code SecurityContextHolder.clearContext()} abmelden.
 */
final class NurAdminEndpunkte {

    private static final NurAdminAmPcInterceptor INTERCEPTOR = new NurAdminAmPcInterceptor();

    private NurAdminEndpunkte() {
    }

    /** Alle Endpunkte, die ohne Admin-Rolle durchkommen; die übrigen müssen mit 403 sagen, dass das nur Admins dürfen. */
    static List<String> freiOhneAdmin(List<Class<?>> controller) {
        anmelden("max@example.com", "ROLE_USER");
        List<String> frei = new ArrayList<>();
        for (HandlerMethod endpunkt : endpunkte(controller)) {
            try {
                INTERCEPTOR.preHandle(null, null, endpunkt);
                frei.add(endpunkt.getMethod().getDeclaringClass().getSimpleName() + "." + endpunkt.getMethod().getName());
            } catch (ResponseStatusException e) {
                assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
                assertThat(e.getReason()).contains("nur Admins");
            }
        }
        return frei;
    }

    static List<HandlerMethod> endpunkte(List<Class<?>> controllerKlassen) {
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

    static void anmelden(Object principal, String rolle) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, AuthorityUtils.createAuthorityList(rolle)));
    }
}
