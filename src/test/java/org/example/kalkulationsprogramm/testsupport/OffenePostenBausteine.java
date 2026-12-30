package org.example.kalkulationsprogramm.testsupport;

import java.time.Clock;

import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungenJeLieferant;
import org.example.kalkulationsprogramm.service.offeneposten.EingangsrechnungAnzeige;
import org.example.kalkulationsprogramm.service.offeneposten.EingangsrechnungBezahlung;
import org.example.kalkulationsprogramm.service.offeneposten.RechnungsGenehmigungRecht;
import org.example.kalkulationsprogramm.service.wareneingang.RechnungsRueckstellung;
import org.mockito.Mockito;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Die echten Bausteine hinter dem {@code OffenePostenController} (Recht, Anzeige, Bezahlung) für
 * {@code @WebMvcTest}s. Der Test mockt dazu {@code LieferantBankverbindungRepository},
 * {@code AnmeldeCodes}, {@code FrontendUserProfileService}, {@code LieferantDokumentZugriffService}
 * und das Rechnungs-Repository.
 */
@TestConfiguration
@Import({ RechnungsGenehmigungRecht.class, EingangsrechnungAnzeige.class, EingangsrechnungBezahlung.class,
        BankverbindungenJeLieferant.class })
public class OffenePostenBausteine {

    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }

    /** Nichts ist zurückgestellt; das Rechnen prüft {@code RechnungsRueckstellungTest}. */
    @Bean
    RechnungsRueckstellung rechnungsRueckstellung() {
        return Mockito.mock(RechnungsRueckstellung.class);
    }
}
