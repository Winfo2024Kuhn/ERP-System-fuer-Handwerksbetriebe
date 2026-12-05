package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.service.lohn.LohnZugriff;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Rückfall der Lohn-Regel ohne {@link LohnZugriff} (Test-Slices): nur PC-Admins, nie die Handy-App. */
class LohnZugriffRegelTest {

    @SuppressWarnings("unchecked")
    private final ObjectProvider<LohnZugriff> ohneDienst = mock(ObjectProvider.class);
    private final LohnZugriffRegel regel = new LohnZugriffRegel(ohneDienst);

    private boolean darf(Authentication auth) {
        when(ohneDienst.getIfAvailable()).thenReturn(null);
        return regel.authorize(() -> auth, null).isGranted();
    }

    @Test
    void pcAdminDarf() {
        FrontendUserPrincipal p = new FrontendUserPrincipal(7L, "max", "Max Mustermann", "x", true,
                Set.of(FrontendUserRole.ADMIN));
        assertThat(darf(new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities()))).isTrue();
    }

    @Test
    void handyAppDarfNieAuchNichtMitAdminRolle() {
        assertThat(darf(new UsernamePasswordAuthenticationToken(new MobilePrincipal(3L), null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))))).isFalse();
    }

    @Test
    void ohneAnmeldungOderAnonymDarfNicht() {
        assertThat(darf(null)).isFalse();
        assertThat(darf(new AnonymousAuthenticationToken("k", "anonym",
                AuthorityUtils.createAuthorityList("ROLE_ADMIN")))).isFalse();
    }
}
