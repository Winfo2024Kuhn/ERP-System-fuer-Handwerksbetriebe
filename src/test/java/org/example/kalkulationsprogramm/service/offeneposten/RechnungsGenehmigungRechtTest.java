package org.example.kalkulationsprogramm.service.offeneposten;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.service.FrontendUserProfileService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Rechte an Eingangsrechnungen, wenn jemand in keiner, einer oder mehreren Abteilungen ist. */
class RechnungsGenehmigungRechtTest {

    private final AnmeldeCodes anmeldeCodes = mock(AnmeldeCodes.class);
    private final RechnungsGenehmigungRecht recht =
            new RechnungsGenehmigungRecht(anmeldeCodes, mock(FrontendUserProfileService.class));

    private static Abteilung abteilung(long id, boolean genehmigen, boolean sehen) {
        var abteilung = new Abteilung();
        abteilung.setId(id);
        abteilung.setDarfRechnungenGenehmigen(genehmigen);
        abteilung.setDarfRechnungenSehen(sehen);
        return abteilung;
    }

    private void maxIstIn(Abteilung... abteilungen) {
        var max = new Mitarbeiter();
        max.setVorname("Max");
        max.setNachname("Mustermann");
        for (Abteilung abteilung : abteilungen) {
            max.getAbteilungen().add(abteilung);
        }
        assertThat(max.getAbteilungen()).hasSize(abteilungen.length);
        when(anmeldeCodes.findeAktiven("t")).thenReturn(Optional.of(max));
    }

    private static LieferantGeschaeftsdokument rechnung(Boolean genehmigt) {
        var gd = new LieferantGeschaeftsdokument();
        gd.setGenehmigt(genehmigt);
        return gd;
    }

    @Test
    void sehenInEinerUndGenehmigenInAndererAbteilungZeigtAlles() {
        maxIstIn(abteilung(1L, false, true), abteilung(2L, true, false));

        var sicht = recht.pruefeSehenOderGenehmigen("t", null);

        assertThat(sicht.darfGenehmigen()).isTrue();
        assertThat(sicht.zeigt(rechnung(true))).isTrue();
        assertThat(sicht.zeigt(rechnung(false))).isTrue();
        assertThat(sicht.zeigt(rechnung(null))).isTrue();
    }

    @Test
    void sehenInEinerUndNichtsInAndererAbteilungZeigtNurGenehmigte() {
        maxIstIn(abteilung(1L, false, true), abteilung(2L, false, false));

        var sicht = recht.pruefeSehenOderGenehmigen("t", null);

        assertThat(sicht.darfGenehmigen()).isFalse();
        assertThat(sicht.zeigt(rechnung(true))).isTrue();
        assertThat(sicht.zeigt(rechnung(false))).isFalse();
        assertThat(sicht.zeigt(rechnung(null))).isFalse();
    }

    @Test
    void ohneAbteilungVerboten() {
        maxIstIn();
        pruefeVerboten();
    }

    @Test
    void ohneMitarbeiterVerboten() {
        when(anmeldeCodes.findeAktiven("t")).thenReturn(Optional.empty());
        pruefeVerboten();
    }

    private void pruefeVerboten() {
        assertThatThrownBy(() -> recht.pruefeSehenOderGenehmigen("t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getReason()).isEqualTo(RechnungsGenehmigungRecht.KEIN_LESERECHT);
                });
    }
}
