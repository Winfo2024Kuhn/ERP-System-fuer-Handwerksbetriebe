package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Dummy-Daten (Max Mustermann) für die Tests der Beleg-Services. */
final class BelegTestDaten {

    private BelegTestDaten() {
    }

    static Mitarbeiter mitarbeiter(Long id, Set<Abteilung> abteilungen) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setAbteilungen(new HashSet<>(abteilungen));
        return m;
    }

    static Abteilung abteilung(Long id) {
        Abteilung a = new Abteilung();
        a.setId(id);
        a.setName("Buchhaltung");
        return a;
    }

    static Beleg geprueft(Long id, BelegKategorie kategorie, LocalDate datum, BigDecimal brutto) {
        Beleg b = new Beleg();
        b.setId(id);
        b.setBelegKategorie(kategorie);
        b.setStatus(BelegStatus.VALIDIERT);
        b.setBelegDatum(datum);
        b.setBetragBrutto(brutto);
        return b;
    }

    static Authentication pcAuth(Long profileId, String username) {
        FrontendUserPrincipal p = new FrontendUserPrincipal(profileId, username, username,
                "$2a$10$dummy", true, Set.of());
        return new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities());
    }

    static Authentication mobileAuth(long mitarbeiterId) {
        return new UsernamePasswordAuthenticationToken(new MobilePrincipal(mitarbeiterId), null, List.of());
    }
}
