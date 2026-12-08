package org.example.kalkulationsprogramm.config;

import java.util.function.Supplier;

import org.example.kalkulationsprogramm.service.lohn.LohnZugriff;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/**
 * Zugriffsregel für Lohn-Endpunkte in der {@link SecurityConfig}: erlaubt, wen
 * {@link LohnZugriff#darfLohnSehen} durchlässt (Admin, Geschäftsführung, Abteilung mit „Löhne sehen“).
 *
 * <p>{@link LohnZugriff} kommt über einen {@link ObjectProvider}, damit die vielen
 * {@code @WebMvcTest}-Slices, die die SecurityConfig importieren, ohne diesen Dienst starten.
 * Fehlt er, gilt die strengere Regel „nur Admin“.</p>
 */
final class LohnZugriffRegel implements AuthorizationManager<RequestAuthorizationContext> {

    private final ObjectProvider<LohnZugriff> lohnZugriff;

    LohnZugriffRegel(ObjectProvider<LohnZugriff> lohnZugriff) {
        this.lohnZugriff = lohnZugriff;
    }

    @Override
    public AuthorizationResult authorize(Supplier<? extends Authentication> authentication,
            RequestAuthorizationContext kontext) {
        Authentication auth = authentication.get();
        LohnZugriff zugriff = lohnZugriff.getIfAvailable();
        boolean darf = zugriff != null ? zugriff.darfLohnSehen(auth) : istAdmin(auth);
        return new AuthorizationDecision(darf);
    }

    /** Rückfall: nur PC-Admins. Handy-App und anonyme Anfragen nie, auch nicht mit Admin-Rolle. */
    private static boolean istAdmin(Authentication auth) {
        return auth != null && auth.isAuthenticated()
                && !(auth instanceof AnonymousAuthenticationToken)
                && !(auth.getPrincipal() instanceof MobilePrincipal)
                && auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_ADMIN"::equals);
    }
}
