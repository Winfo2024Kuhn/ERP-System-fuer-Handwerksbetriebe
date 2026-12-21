package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantBankverbindungRepository;
import org.example.kalkulationsprogramm.service.offeneposten.RechnungsGenehmigungRecht;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

class BankverbindungBenachrichtigungenTest {

    private final LieferantBankverbindungRepository repository = mock(LieferantBankverbindungRepository.class);
    private final RechnungsGenehmigungRecht recht = mock(RechnungsGenehmigungRecht.class);
    private final BankverbindungBenachrichtigungen quelle = new BankverbindungBenachrichtigungen(repository, recht);

    @Test
    void nurMitRechtRechnungenGenehmigen() {
        Authentication auth = mock(Authentication.class);
        when(recht.darfGenehmigen(null, auth)).thenReturn(false);
        assertThat(quelle.darfSehen(auth)).isFalse();

        when(recht.darfGenehmigen(null, auth)).thenReturn(true);
        assertThat(quelle.darfSehen(auth)).isTrue();
    }

    @Test
    void eintragFuehrtZumReiterBankverbindungen() {
        var lieferant = new Lieferanten();
        lieferant.setId(7L);
        lieferant.setLieferantenname("Muster GmbH");
        var neu = new LieferantBankverbindung();
        neu.setId(3L);
        neu.setLieferant(lieferant);
        neu.setIban("DE02120300000000202051");
        neu.setQuelle(BankverbindungQuelle.ZUGFERD);
        neu.setErstelltAm(LocalDateTime.of(2026, 12, 20, 9, 0));
        when(repository.findeUnbestaetigteMitLieferant(any())).thenReturn(List.of(neu));

        var ergebnis = quelle.neueBankverbindungen();

        assertThat(ergebnis.typ()).isEqualTo(BankverbindungBenachrichtigungen.TYP);
        var eintrag = ergebnis.anzeige().apply(ergebnis.eintraege().get(0));
        assertThat(ergebnis.schluessel().apply(neu)).isEqualTo("BANKVERBINDUNG_NEU:3");
        assertThat(eintrag.title()).isEqualTo("Neue Bankverbindung bei Muster GmbH");
        assertThat(eintrag.link()).isEqualTo("/lieferanten?lieferantId=7&tab=bankverbindungen");
        assertThat(eintrag.subtitle()).doesNotContain("DE02120300000000202051").contains("2051");
    }
}
