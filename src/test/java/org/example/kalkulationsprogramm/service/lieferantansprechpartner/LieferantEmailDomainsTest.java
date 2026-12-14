package org.example.kalkulationsprogramm.service.lieferantansprechpartner;

import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerAdresse;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.service.EigeneMailDomains;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LieferantEmailDomainsTest {

    @Mock LieferantenRepository lieferantenRepository;
    @Mock LieferantAnsprechpartnerRepository ansprechpartnerRepository;
    @Mock EigeneMailDomains eigeneMailDomains;
    @InjectMocks LieferantEmailDomains domains;

    private void lieferant(String... emails) {
        Lieferanten l = new Lieferanten();
        l.setId(7L);
        l.setKundenEmails(new ArrayList<>(List.of(emails)));
        when(lieferantenRepository.findById(7L)).thenReturn(Optional.of(l));
    }

    private static LieferantAnsprechpartnerAdresse ap(String email) {
        return new LieferantAnsprechpartnerAdresse(7L, email, "Innendienst");
    }

    private static List<LieferantAnsprechpartnerAdresse> aps(String... emails) {
        return java.util.Arrays.stream(emails).map(LieferantEmailDomainsTest::ap).toList();
    }

    @Test
    @DisplayName("Domains von Handelsvertretern und die eigene Firmen-Domain werden nicht angeboten")
    void ohneVertreterUndEigeneDomain() {
        lieferant("info@musterstahl.example", "kontakt@musterbetrieb.example");
        when(eigeneMailDomains.alle()).thenReturn(java.util.Set.of("musterbetrieb.example"));
        when(ansprechpartnerRepository.findeAdressenVonLieferant(7L)).thenReturn(List.of(
                new LieferantAnsprechpartnerAdresse(7L, "max@vertretung-muster.example", "Handelsvertreter"),
                new LieferantAnsprechpartnerAdresse(7L, "erika@vertretung-nord.example", "Vertreter"),
                ap("leon@musterstahl-handel.example")));

        assertThat(domains.fuer(7L)).containsExactly("musterstahl.example", "musterstahl-handel.example");
    }

    @Test
    @DisplayName("Haupt-E-Mail zuerst, dann übrige Adressen, dann Ansprechpartner alphabetisch; klein, ohne Doppelte und Freemail")
    void reihenfolgeUndFilter() {
        lieferant("Info@Musterstahl.example", "max.mustermann@gmx.de", "buero@musterstahl.example",
                "einkauf@musterstahl-lager.example", "kaputt");
        when(ansprechpartnerRepository.findeAdressenVonLieferant(7L)).thenReturn(aps(
                "erika@musterstahl-handel.example", "max@MUSTERSTAHL.example", "leon@t-online.de",
                "anna@beta-musterstahl.example"));

        assertThat(domains.fuer(7L)).containsExactly("musterstahl.example", "musterstahl-lager.example",
                "beta-musterstahl.example", "musterstahl-handel.example");
    }

    @Test
    @DisplayName("Ohne Adressen: leere Liste")
    void leer() {
        lieferant();
        when(ansprechpartnerRepository.findeAdressenVonLieferant(7L)).thenReturn(List.of());

        assertThat(domains.fuer(7L)).isEmpty();
    }

    @Test
    @DisplayName("Höchstens 20 Domains")
    void obergrenze() {
        lieferant();
        when(ansprechpartnerRepository.findeAdressenVonLieferant(7L)).thenReturn(IntStream.range(0, 30)
                .mapToObj(i -> ap("max@musterstahl-" + (100 + i) + ".example")).toList());

        assertThat(domains.fuer(7L)).hasSize(LieferantEmailDomains.MAX_DOMAINS)
                .startsWith("musterstahl-100.example");
    }

    @Test
    @DisplayName("Unbekannter Lieferant → 404 mit Meldung")
    void unbekannt() {
        when(lieferantenRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> domains.fuer(9L)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getReason()).isEqualTo("Lieferant nicht gefunden.");
        });
    }
}
