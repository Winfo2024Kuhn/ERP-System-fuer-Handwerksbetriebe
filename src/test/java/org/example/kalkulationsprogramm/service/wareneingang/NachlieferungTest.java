package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.WareneingangMangel;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Dokument;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelueberweisungVorschauAnfrage;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.service.FrontendUserProfileService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungenJeLieferant;
import org.example.kalkulationsprogramm.service.offeneposten.RechnungsGenehmigungRecht;
import org.example.kalkulationsprogramm.service.offeneposten.UeberweisungsPruefung;
import org.example.kalkulationsprogramm.service.sammelueberweisung.SammelueberweisungService;
import org.example.kalkulationsprogramm.service.sammelueberweisung.SepaSchemaPruefung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Der Rest kommt später auf einem eigenen Lieferschein: Welche Lieferung zählt für welche Rechnung? */
class NachlieferungTest extends WareneingangBueroTestBasis {

    private Long ab;

    @BeforeEach
    void auftrag() {
        ab = bestellung("AB-1", ware(ROHR, "20"));
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    @DisplayName("Rechnung hängt nur an LS-1, der Rest kommt mit LS-2 zur Bestellung: frei, kontrolliert oder nicht")
    void restKommtNach(boolean kontrolliert) {
        Long ls1 = lieferung("LS-1", "8", ab);
        Long re = rechnungAn("RE-1", "10", ls1);
        kontrolliere(ls1);
        assertThat(zurueckgestellt(re).text()).isEqualTo("2 Stk " + ROHR + " fehlen (Lieferschein LS-1).");

        Long ls2 = lieferung("LS-2", "2", ab);
        if (kontrolliert) {
            kontrolliere(ls2);
        }
        assertThat(zurueckgestellt(re)).isNull();
    }

    @Test
    @DisplayName("Die Nachlieferung gehört einer anderen Rechnung: Die erste wartet weiter, die zweite ist frei")
    void nachlieferungIstAndersBerechnet() {
        Long ls1 = lieferung("LS-1", "8", ab);
        Long ls2 = lieferung("LS-2", "2", ab);
        Long a = rechnungAn("RE-A", "10", ls1);
        Long b = rechnungAn("RE-B", "2", ls2);
        kontrolliere(ls1);
        kontrolliere(ls2);

        assertThat(zurueckgestellt(a).text()).startsWith("2 Stk");
        assertThat(zurueckgestellt(b)).isNull();
    }

    @Test
    @DisplayName("Zwei Rechnungen nur an der Bestellung, die Hälfte geliefert: Die ältere ist frei")
    void aeltereZuerst() {
        Long neu = rechnungAn("RE-2", "10", ab);
        Long alt = rechnungAn("RE-1", "10", ab);
        datum(neu, LocalDate.of(2026, 9, 20));
        kontrolliere(lieferung("LS-1", "10", ab));

        assertThat(zurueckgestellt(alt)).isNull();
        assertThat(zurueckgestellt(neu).text()).startsWith("10 Stk");
    }

    @Test
    void andereBestellungZaehltNicht() {
        Long ls1 = lieferung("LS-1", "8", ab);
        lieferung("LS-2", "2", bestellung("AB-2", ware(ROHR, "2")));
        Long re = rechnungAn("RE-1", "10", ls1);
        kontrolliere(ls1);

        assertThat(zurueckgestellt(re)).isNotNull();

        verknuepfe(ls1, bestellung("AB-3", ware(ROHR, "2")));
        lieferung("LS-3", "2", ab);
        assertThat(zurueckgestellt(re)).as("Bestellung nicht eindeutig: nur LS-1 zählt").isNotNull();
    }

    @Test
    @DisplayName("Die Nachlieferung zählt nur einmal: Die ältere Rechnung braucht sie auf, die neuere geht leer aus")
    void nichtDoppeltZaehlen() {
        Long ls1 = lieferung("LS-1", "8", ab);
        Long alt = rechnungAn("RE-1", "10", ls1);
        Long neu = rechnungAn("RE-2", "2", ab);
        kontrolliere(ls1);
        kontrolliere(lieferung("LS-2", "2", ab));

        assertThat(zurueckgestellt(alt)).isNull();
        assertThat(zurueckgestellt(neu).text()).startsWith("2 Stk");

        lieferung("LS-3", "2", ab);
        assertThat(zurueckgestellt(neu)).as("von RE-1 gehen nur die 2 ab, die LS-1 nicht deckt").isNull();
    }

    @Test
    @DisplayName("Mail und Papier: Doppel von Lieferschein oder Rechnung nehmen sich nichts weg und zählen einmal")
    void doppel() {
        Long ls1 = lieferung("LS-1", "8", ab);
        lieferung("ls-1", "8", ab);
        Long mail = rechnungAn("RE-1", "10", ls1);
        kontrolliere(ls1);
        assertThat(zurueckgestellt(mail)).as("Papier von LS-1 ist keine Nachlieferung").isNotNull();

        Long andere = rechnungAn("RE-9", "2", ab);
        assertThat(zurueckgestellt(andere)).as("Papier von LS-1 gehört trotzdem RE-1").isNotNull();

        Long papier = rechnungAn("re-1", "10", ab);
        verknuepfe(papier, lieferung("LS-2", "2", ab));
        assertThat(zurueckgestellt(mail)).isNull();
        assertThat(zurueckgestellt(papier)).isNull();
    }

    @Test
    @DisplayName("Mangel an der älteren Lieferung so behalten: Ihre Rechnung greift nicht auf die Nachlieferung zu")
    void geklaerteLieferungBrauchtNichts() {
        Long ls1 = lieferung("LS-1", "10", ab);
        rechnungAn("RE-1", "10", ls1);
        meldeFalscheMenge(ls1, ROHR, "8");
        klaere(ls1, "SO_BEHALTEN");
        Long neu = rechnungAn("RE-2", "2", ab);
        kontrolliere(lieferung("LS-2", "2", ab));

        assertThat(zurueckgestellt(neu)).isNull();
    }

    @Test
    @DisplayName("Offene Posten, Nachweis und Sammelüberweisung sind sich einig, auch bei „frei nach Klärung“")
    void ueberallDasselbe() {
        Long ls1 = lieferschein("LS-1", ware(ROHR, "8"), ware(FLACHSTAHL, "5"));
        verknuepfe(ls1, ab);
        Long re = rechnung("RE-1", ware(ROHR, "10"), ware(FLACHSTAHL, "5"));
        verknuepfe(re, ls1);
        kontrolliere(ls1, mangel(position(ls1, FLACHSTAHL), WareneingangMangel.BESCHAEDIGT, "5", null));
        pruefe(ls1, re, true, false);

        Long ls2 = lieferung("LS-2", "2", ab);
        pruefe(ls1, re, true, true);

        klaere(ls1, "SO_BEHALTEN");
        pruefe(ls1, re, false, false);
        aendere(ls2, d -> d.setAusgeblendet(true));
        pruefe(ls1, re, true, false);
    }

    @Test
    @DisplayName("Viele Nachlieferungen, gleich viele Abfragen")
    void festeZahlAbfragen() {
        List<Long> rechnungen = new ArrayList<>(vorgaenge(2));
        long wenige = abfragenFuer(rechnungen);
        rechnungen.addAll(vorgaenge(10));

        assertThat(abfragenFuer(rechnungen)).isEqualTo(wenige);
    }

    private void pruefe(Long lieferung, Long rechnung, boolean zurueckgestellt, boolean freiNachKlaerung) {
        assertThat(zurueckgestellt(rechnung) != null).isEqualTo(zurueckgestellt);
        assertThat(nachweis(lieferung).dokumente()).filteredOn(d -> d.id().equals(rechnung)).singleElement()
                .extracting(Dokument::zurueckgestellt, Dokument::freiNachKlaerung)
                .containsExactly(zurueckgestellt, freiNachKlaerung);
        assertThat(UeberweisungsPruefung.ZURUECKGESTELLT.equals(sperrgrund(rechnung))).isEqualTo(zurueckgestellt);
    }

    private String sperrgrund(Long rechnung) {
        aendere(rechnung, d -> {
            d.getGeschaeftsdaten().setGenehmigt(true);
            d.getGeschaeftsdaten().setBetragBrutto(new BigDecimal("100.00"));
        });
        LieferantDokumentZugriffService zugriff = mock(LieferantDokumentZugriffService.class);
        when(zugriff.sichtbareTypen(any(), any())).thenReturn(Optional.of(ALLE));
        Abteilung buero = new Abteilung();
        buero.setDarfRechnungenGenehmigen(true);
        Mitarbeiter erikaImBuero = new Mitarbeiter();
        erikaImBuero.getAbteilungen().add(buero);
        AnmeldeCodes codes = mock(AnmeldeCodes.class);
        when(codes.findeAktiven("t")).thenReturn(Optional.of(erikaImBuero));
        BankverbindungenJeLieferant konten = mock(BankverbindungenJeLieferant.class);
        when(konten.fuer(any())).thenReturn(Map.of());
        SammelueberweisungService sammel = new SammelueberweisungService(geschaeftsdaten, zugriff,
                new RechnungsGenehmigungRecht(codes, mock(FrontendUserProfileService.class)), konten, rueckstellung,
                mock(FirmeninformationRepository.class), new SepaSchemaPruefung(), Clock.systemDefaultZone());
        return tx.execute(s -> sammel.vorschau(
                new SammelueberweisungVorschauAnfrage(List.of(rechnung), LocalDate.now()), "t", null))
                .posten().getFirst().sperrgrund();
    }

    private long abfragenFuer(List<Long> rechnungen) {
        return tx.execute(s -> {
            var geladen = geschaeftsdaten.findAllById(rechnungen);
            geladen.forEach(gd -> gd.getDokument().getTyp());
            return abfragen(() -> assertThat(rueckstellung.fuer(geladen)).hasSize(rechnungen.size()));
        });
    }

    /** Je zwei Lieferscheine und zwei Rechnungen, die neuere wartet noch auf Ware. */
    private List<Long> vorgaenge(int anzahl) {
        List<Long> rechnungen = new ArrayList<>();
        for (int i = 0; i < anzahl; i++) {
            Long auftrag = bestellung("AB-X" + i, ware(ROHR, "20"));
            Long ls1 = lieferung("LS-X" + i, "8", auftrag);
            rechnungAn("RE-X" + i, "10", ls1);
            rechnungen.add(rechnungAn("RE-Y" + i, "5", auftrag));
            lieferung("LS-Y" + i, "2", auftrag);
            kontrolliere(ls1);
        }
        return rechnungen;
    }

    private Long lieferung(String nummer, String rohre, Long bestellung) {
        Long ls = lieferschein(nummer, ware(ROHR, rohre));
        verknuepfe(ls, bestellung);
        return ls;
    }

    private Long rechnungAn(String nummer, String rohre, Long beleg) {
        Long re = rechnung(nummer, ware(ROHR, rohre));
        verknuepfe(re, beleg);
        return re;
    }
}
