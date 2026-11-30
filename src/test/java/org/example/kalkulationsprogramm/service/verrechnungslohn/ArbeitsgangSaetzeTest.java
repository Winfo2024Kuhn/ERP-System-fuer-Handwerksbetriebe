package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Arbeitsgang;
import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.SatzVergleich;
import org.example.kalkulationsprogramm.repository.ArbeitsgangRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Fachregel 13: Sätze der Arbeitsgänge gegen den Vorschlag vergleichen und „nur Erhöhungen“ übernehmen. */
class ArbeitsgangSaetzeTest {

    private ArbeitsgangRepository arbeitsgaenge;
    private ArbeitsgangStundensatzRepository saetze;
    private ArbeitsgangSaetze dienst;

    private final Abteilung montage = abteilung(2L, "Montage");
    private final Arbeitsgang montieren = arbeitsgang(4L, "Montieren", montage);
    private final Arbeitsgang bohren = arbeitsgang(5L, "Bohren", null);
    private final Arbeitsgang planen = arbeitsgang(6L, "Planen", null);
    private final Arbeitsgang aufmass = arbeitsgang(7L, "Aufmaß", null);

    @BeforeEach
    void setUp() {
        arbeitsgaenge = mock(ArbeitsgangRepository.class);
        saetze = mock(ArbeitsgangStundensatzRepository.class);
        dienst = new ArbeitsgangSaetze(arbeitsgaenge, saetze);
        when(arbeitsgaenge.findAll()).thenReturn(List.of(planen, montieren, bohren, aufmass));
        when(saetze.findAll()).thenReturn(List.of(
                satz(1L, montieren, 2026, "72.00"),
                satz(2L, bohren, 2026, "90.00"),   // höher als der Vorschlag
                satz(3L, planen, 2026, "70.00"),
                satz(4L, planen, 2026, "75.00")));  // jüngster Eintrag zählt
        // aufmass: noch kein Satz
        when(saetze.save(any(ArbeitsgangStundensatz.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void vergleichtUndSortiertZuNiedrigeZuerst() {
        List<SatzVergleich> vergleich = dienst.vergleiche(2026, new BigDecimal("79.13"), Map.of(2L, new BigDecimal("4.50")));

        assertThat(vergleich).extracting(SatzVergleich::getBezeichnung)
                .containsExactly("Aufmaß", "Montieren", "Planen", "Bohren");
        SatzVergleich m = vergleich.get(1);
        assertThat(m.getArbeitsgangId()).isEqualTo(4L);
        assertThat(m.getAbteilungId()).isEqualTo(2L);
        assertThat(m.getAbteilungName()).isEqualTo("Montage");
        assertThat(m.getAktuellerSatz()).isEqualByComparingTo("72.00");
        assertThat(m.getVorschlag()).isEqualByComparingTo("83.63");
        assertThat(m.getDifferenzEuro()).isEqualByComparingTo("11.63");
        assertThat(m.getDifferenzProzent()).isEqualByComparingTo("16.2");
        assertThat(m.isZuNiedrig()).isTrue();
        assertThat(m.getSatzAusJahr()).isEqualTo(2026);

        SatzVergleich ohne = vergleich.get(0);
        assertThat(ohne.getAktuellerSatz()).isNull();
        assertThat(ohne.getDifferenzEuro()).isNull();
        assertThat(ohne.getDifferenzProzent()).isNull();
        assertThat(ohne.isZuNiedrig()).isTrue();
        assertThat(ohne.getSatzAusJahr()).isNull();

        assertThat(vergleich.get(2).getAktuellerSatz()).isEqualByComparingTo("75.00");
        SatzVergleich hoeher = vergleich.get(3);
        assertThat(hoeher.isZuNiedrig()).isFalse();
        assertThat(hoeher.getDifferenzEuro()).isEqualByComparingTo("-10.87");
    }

    @Test
    void gleicherSatzIstNichtZuNiedrig() {
        List<SatzVergleich> vergleich = dienst.vergleiche(2026, new BigDecimal("75.00"), Map.of());

        assertThat(vergleich).filteredOn(v -> v.getArbeitsgangId().equals(6L)).singleElement()
                .satisfies(v -> assertThat(v.isZuNiedrig()).isFalse());
    }

    @Test
    void ohneVerkaufspreisKeinVergleich() {
        assertThat(dienst.vergleiche(2026, BigDecimal.ZERO, Map.of())).isEmpty();
        verify(saetze, never()).findAll();
    }

    @Test
    void nurErhoehenSchreibtNurFehlendeUndZuNiedrigeSaetze() {
        int geschrieben = dienst.uebernimm(2026, new BigDecimal("80.00"), Map.of(), true);

        assertThat(geschrieben).isEqualTo(3);
        ArgumentCaptor<ArbeitsgangStundensatz> captor = ArgumentCaptor.forClass(ArbeitsgangStundensatz.class);
        verify(saetze, times(3)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(s -> s.getArbeitsgang().getId())
                .containsExactlyInAnyOrder(4L, 6L, 7L);
        assertThat(captor.getAllValues()).allSatisfy(s -> assertThat(s.getSatz()).isEqualByComparingTo("80.00"));
    }

    @Test
    void ohneNurErhoehenWerdenAlleGeschrieben() {
        assertThat(dienst.uebernimm(2026, new BigDecimal("80.00"), Map.of(), false)).isEqualTo(4);
    }

    // ==================== geltender Satz wie im übrigen Programm ====================

    private void nurMontieren(ArbeitsgangStundensatz... eintraege) {
        when(arbeitsgaenge.findAll()).thenReturn(List.of(montieren));
        when(saetze.findAll()).thenReturn(List.of(eintraege));
    }

    @Test
    void nurVorjahresSatzWirdVerglichen() {
        nurMontieren(satz(1L, montieren, 2024, "60.00"), satz(2L, montieren, 2025, "72.00"));

        SatzVergleich v = dienst.vergleiche(2026, new BigDecimal("79.13"), Map.of()).getFirst();

        assertThat(v.getAktuellerSatz()).isEqualByComparingTo("72.00");
        assertThat(v.getSatzAusJahr()).isEqualTo(2025);
        assertThat(v.getDifferenzEuro()).isEqualByComparingTo("7.13");
        assertThat(v.isZuNiedrig()).isTrue();
    }

    @Test
    void satzDesJahresGehtVor() {
        nurMontieren(satz(1L, montieren, 2025, "90.00"), satz(2L, montieren, 2026, "70.00"),
                satz(3L, montieren, 2027, "99.00"));

        SatzVergleich v = dienst.vergleiche(2026, new BigDecimal("79.13"), Map.of()).getFirst();

        assertThat(v.getAktuellerSatz()).isEqualByComparingTo("70.00");
        assertThat(v.getSatzAusJahr()).isEqualTo(2026);
    }

    @Test
    void nurSpaeteresJahrGiltAlsRueckfall() {
        nurMontieren(satz(1L, montieren, 2028, "85.00"), satz(2L, montieren, 2027, "82.00"));

        SatzVergleich v = dienst.vergleiche(2026, new BigDecimal("79.13"), Map.of()).getFirst();

        assertThat(v.getAktuellerSatz()).isEqualByComparingTo("82.00");
        assertThat(v.getSatzAusJahr()).isEqualTo(2027);
        assertThat(v.isZuNiedrig()).isFalse();
    }

    @Test
    void ganzOhneSatz() {
        nurMontieren();

        SatzVergleich v = dienst.vergleiche(2026, new BigDecimal("79.13"), Map.of()).getFirst();

        assertThat(v.getAktuellerSatz()).isNull();
        assertThat(v.getSatzAusJahr()).isNull();
        assertThat(v.isZuNiedrig()).isTrue();
    }

    @Test
    void nurErhoehenMitHoeheremVorjahresSatzSchreibtNichts() {
        nurMontieren(satz(1L, montieren, 2025, "90.00"));

        assertThat(dienst.uebernimm(2026, new BigDecimal("80.00"), Map.of(), true)).isZero();
        verify(saetze, never()).save(any());
    }

    @Test
    void nurErhoehenMitNiedrigeremVorjahresSatzLegtSatzFuerDasJahrAn() {
        nurMontieren(satz(1L, montieren, 2025, "70.00"));

        assertThat(dienst.uebernimm(2026, new BigDecimal("80.00"), Map.of(), true)).isEqualTo(1);
        ArgumentCaptor<ArbeitsgangStundensatz> captor = ArgumentCaptor.forClass(ArbeitsgangStundensatz.class);
        verify(saetze).save(captor.capture());
        assertThat(captor.getValue().getId()).isNull();
        assertThat(captor.getValue().getJahr()).isEqualTo(2026);
        assertThat(captor.getValue().getSatz()).isEqualByComparingTo("80.00");
    }

    @Test
    void uebernehmenUeberschreibtDenJuengstenSatzDesJahres() {
        nurMontieren(satz(1L, montieren, 2026, "60.00"), satz(5L, montieren, 2026, "65.00"));

        dienst.uebernimm(2026, new BigDecimal("80.00"), Map.of(), false);

        ArgumentCaptor<ArbeitsgangStundensatz> captor = ArgumentCaptor.forClass(ArbeitsgangStundensatz.class);
        verify(saetze).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(5L);
        verify(saetze, never()).findTopByArbeitsgangIdAndJahrOrderByIdDesc(anyLong(), anyInt());
    }

    private static Abteilung abteilung(Long id, String name) {
        Abteilung a = new Abteilung();
        a.setId(id);
        a.setName(name);
        return a;
    }

    private static Arbeitsgang arbeitsgang(Long id, String name, Abteilung abteilung) {
        Arbeitsgang ag = new Arbeitsgang();
        ag.setId(id);
        ag.setBeschreibung(name);
        ag.setAbteilung(abteilung);
        return ag;
    }

    private static ArbeitsgangStundensatz satz(Long id, Arbeitsgang ag, int jahr, String betrag) {
        ArbeitsgangStundensatz s = new ArbeitsgangStundensatz();
        s.setId(id);
        s.setArbeitsgang(ag);
        s.setJahr(jahr);
        s.setSatz(new BigDecimal(betrag));
        return s;
    }
}
