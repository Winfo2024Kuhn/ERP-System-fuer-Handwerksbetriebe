package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.StundensatzAbteilungAufschlag;
import org.example.kalkulationsprogramm.domain.StundensatzGemeinkostenEigen;
import org.example.kalkulationsprogramm.domain.StundensatzKalkulation;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.StundensatzEinstellungenRequest;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.StundensatzEinstellungenRequest.AbteilungAufschlag;
import org.example.kalkulationsprogramm.repository.AbteilungRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.StundensatzAbteilungAufschlagRepository;
import org.example.kalkulationsprogramm.repository.StundensatzGemeinkostenEigenRepository;
import org.example.kalkulationsprogramm.repository.StundensatzKalkulationRepository;
import org.example.kalkulationsprogramm.repository.StundensatzZusatzkostenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StundensatzEinstellungenServiceTest {

    private StundensatzKalkulationRepository kalkulationen;
    private StundensatzAbteilungAufschlagRepository aufschlaege;
    private StundensatzGemeinkostenEigenRepository eigene;
    private StundensatzZusatzkostenRepository zusatzkosten;
    private AbteilungRepository abteilungen;
    private KostenstelleRepository kostenstellen;
    private StundensatzEinstellungenService service;

    @BeforeEach
    void setUp() {
        kalkulationen = mock(StundensatzKalkulationRepository.class);
        aufschlaege = mock(StundensatzAbteilungAufschlagRepository.class);
        eigene = mock(StundensatzGemeinkostenEigenRepository.class);
        zusatzkosten = mock(StundensatzZusatzkostenRepository.class);
        abteilungen = mock(AbteilungRepository.class);
        kostenstellen = mock(KostenstelleRepository.class);
        service = new StundensatzEinstellungenService(kalkulationen, aufschlaege, eigene, zusatzkosten, abteilungen,
                kostenstellen);
    }

    private static Abteilung abteilung(long id) {
        Abteilung a = new Abteilung();
        a.setId(id);
        a.setName("Montage");
        return a;
    }

    private static StundensatzEinstellungenRequest req(Integer intern, String gewinn, String wagnis,
                                                       List<AbteilungAufschlag> aufschlaege) {
        return new StundensatzEinstellungenRequest(intern, gewinn == null ? null : new BigDecimal(gewinn),
                wagnis == null ? null : new BigDecimal(wagnis), aufschlaege);
    }

    @Test
    void ohneGespeicherteWerteGeltenDieStandards() {
        when(kalkulationen.findById(2026)).thenReturn(Optional.empty());

        StundensatzEinstellungenService.Stand stand = service.lade(2026);

        assertThat(stand.interneQuoteProzent()).isEqualTo(5);
        assertThat(stand.gewinnProzent()).isEqualByComparingTo("20");
        assertThat(stand.wagnisProzent()).isEqualByComparingTo("0");
        assertThat(stand.gespeichert()).isFalse();
    }

    @Test
    void geladenWerdenGespeicherteWerteAufschlaegeUndEigeneBetraege() {
        StundensatzKalkulation k = new StundensatzKalkulation();
        k.setJahr(2026);
        k.setInterneQuoteProzent(8);
        k.setGewinnProzent(new BigDecimal("15.00"));
        k.setWagnisProzent(new BigDecimal("3.00"));
        when(kalkulationen.findById(2026)).thenReturn(Optional.of(k));
        StundensatzAbteilungAufschlag a = new StundensatzAbteilungAufschlag();
        a.setAbteilung(abteilung(2));
        a.setAufschlagEuro(new BigDecimal("4.50"));
        when(aufschlaege.findByJahr(2026)).thenReturn(List.of(a));
        StundensatzGemeinkostenEigen e = new StundensatzGemeinkostenEigen();
        e.setSchluessel("BWA:FAHRZEUG");
        e.setBetragJahr(new BigDecimal("5100.00"));
        when(eigene.findByJahr(2026)).thenReturn(List.of(e));

        StundensatzEinstellungenService.Stand stand = service.lade(2026);

        assertThat(stand.gespeichert()).isTrue();
        assertThat(stand.interneQuoteProzent()).isEqualTo(8);
        assertThat(stand.aufschlaege()).containsEntry(2L, new BigDecimal("4.50"));
        assertThat(stand.eigeneBetraege()).containsEntry("BWA:FAHRZEUG", new BigDecimal("5100.00"));
    }

    @Test
    void speichertEinstellungenUndErsetztDieAufschlaegeDesJahres() {
        when(kalkulationen.findById(2026)).thenReturn(Optional.empty());
        when(abteilungen.findById(2L)).thenReturn(Optional.of(abteilung(2)));

        service.speichere(2026, req(5, "20", "3", List.of(new AbteilungAufschlag(2L, new BigDecimal("4.5")))));

        ArgumentCaptor<StundensatzKalkulation> k = ArgumentCaptor.forClass(StundensatzKalkulation.class);
        verify(kalkulationen).save(k.capture());
        assertThat(k.getValue().getJahr()).isEqualTo(2026);
        assertThat(k.getValue().getWagnisProzent()).isEqualByComparingTo("3");
        verify(aufschlaege).loescheJahr(2026);
        ArgumentCaptor<StundensatzAbteilungAufschlag> a = ArgumentCaptor.forClass(StundensatzAbteilungAufschlag.class);
        verify(aufschlaege).save(a.capture());
        assertThat(a.getValue().getAufschlagEuro()).isEqualByComparingTo("4.50");
        assertThat(a.getValue().getJahr()).isEqualTo(2026);
    }

    @Test
    void pruefungenDerEinstellungen() {
        assertThatThrownBy(() -> service.speichere(2026, req(101, "20", "0", List.of())))
                .hasMessageContaining("Interne Stunden müssen zwischen 0 und 100 % liegen.");
        assertThatThrownBy(() -> service.speichere(2026, req(null, "20", "0", List.of())))
                .hasMessageContaining("Interne Stunden müssen zwischen 0 und 100 % liegen.");
        assertThatThrownBy(() -> service.speichere(2026, req(5, "100.01", "0", List.of())))
                .hasMessageContaining("Der Gewinn-Aufschlag muss zwischen 0 und 100 % liegen.");
        assertThatThrownBy(() -> service.speichere(2026, req(5, "-1", "0", List.of())))
                .hasMessageContaining("Der Gewinn-Aufschlag muss zwischen 0 und 100 % liegen.");
        assertThatThrownBy(() -> service.speichere(2026, req(5, "20", "50.01", List.of())))
                .hasMessageContaining("Das Wagnis muss zwischen 0 und 50 % liegen.");
        assertThatThrownBy(() -> service.speichere(2026, req(5, "20", null, List.of())))
                .hasMessageContaining("Das Wagnis muss zwischen 0 und 50 % liegen.");
        when(abteilungen.findById(9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.speichere(2026, req(5, "20", "0",
                List.of(new AbteilungAufschlag(9L, BigDecimal.ONE)))))
                .hasMessageContaining("Diese Abteilung gibt es nicht mehr.");
        assertThatThrownBy(() -> service.speichere(2026, req(5, "20", "0",
                List.of(new AbteilungAufschlag(null, BigDecimal.ONE)))))
                .hasMessageContaining("Diese Abteilung gibt es nicht mehr.");
        when(abteilungen.findById(2L)).thenReturn(Optional.of(abteilung(2)));
        assertThatThrownBy(() -> service.speichere(2026, req(5, "20", "0",
                List.of(new AbteilungAufschlag(2L, new BigDecimal("1000.01"))))))
                .hasMessageContaining("Der Aufschlag muss zwischen -1.000 und 1.000 € liegen.");
        assertThatThrownBy(() -> service.speichere(2026, req(5, "20", "0",
                List.of(new AbteilungAufschlag(2L, null)))))
                .hasMessageContaining("Der Aufschlag muss zwischen -1.000 und 1.000 € liegen.");
        verify(kalkulationen, never()).save(any());
        verify(aufschlaege, never()).loescheJahr(any());
    }

    @Test
    void ohneAufschlagslisteBleibtEsBeiKeinenAufschlaegen() {
        when(kalkulationen.findById(2026)).thenReturn(Optional.empty());

        service.speichere(2026, req(5, "20", "0", null));

        verify(aufschlaege).loescheJahr(2026);
        verify(aufschlaege, never()).save(any());
    }

    @Test
    void eigenenBetragSetzenUndZuruecknehmen() {
        when(eigene.findByJahrAndSchluessel(2026, "BWA:FAHRZEUG")).thenReturn(Optional.empty());
        service.setzeEigenenBetrag(2026, "BWA:FAHRZEUG", new BigDecimal("5100"));
        ArgumentCaptor<StundensatzGemeinkostenEigen> e = ArgumentCaptor.forClass(StundensatzGemeinkostenEigen.class);
        verify(eigene).save(e.capture());
        assertThat(e.getValue().getBetragJahr()).isEqualByComparingTo("5100.00");

        StundensatzGemeinkostenEigen vorhanden = new StundensatzGemeinkostenEigen();
        when(eigene.findByJahrAndSchluessel(2026, "BWA:FAHRZEUG")).thenReturn(Optional.of(vorhanden));
        service.setzeEigenenBetrag(2026, "BWA:FAHRZEUG", null);
        verify(eigene).delete(vorhanden);
    }

    @Test
    void kostenstellenSchluesselMussEsGeben() {
        when(kostenstellen.existsById(4L)).thenReturn(true);
        when(eigene.findByJahrAndSchluessel(2026, "KS:4")).thenReturn(Optional.empty());
        service.setzeEigenenBetrag(2026, "KS:4", BigDecimal.ZERO);

        when(kostenstellen.existsById(5L)).thenReturn(false);
        for (String schluessel : List.of("KS:5", "BWA:LOEHNE", "BWA:", "KS:", "KS:abc", "XY:1", "",
                "'; DROP TABLE stundensatz_gemeinkosten_eigen; --", "<script>alert(1)</script>",
                "KS:" + "9".repeat(60))) {
            assertThatThrownBy(() -> service.setzeEigenenBetrag(2026, schluessel, BigDecimal.ONE))
                    .as(schluessel)
                    .isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("Diese Kostenzeile gibt es nicht.");
        }
    }

    @Test
    void eigenerBetragImRahmen() {
        assertThatThrownBy(() -> service.setzeEigenenBetrag(2026, "BWA:FAHRZEUG", new BigDecimal("-0.01")))
                .hasMessageContaining("Der Betrag muss zwischen 0 und 10.000.000 € liegen.");
        assertThatThrownBy(() -> service.setzeEigenenBetrag(2026, "BWA:FAHRZEUG", new BigDecimal("10000000.01")))
                .hasMessageContaining("Der Betrag muss zwischen 0 und 10.000.000 € liegen.");
    }
}
