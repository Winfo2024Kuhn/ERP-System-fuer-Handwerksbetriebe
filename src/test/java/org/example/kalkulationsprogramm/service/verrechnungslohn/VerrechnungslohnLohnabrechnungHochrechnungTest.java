package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Lohnart;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.DatenLuecke;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.LohnQuelle;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.MitarbeiterLohnZeile;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.Modus;
import org.example.kalkulationsprogramm.domain.SvSatz;
import org.example.kalkulationsprogramm.domain.SvSatzTyp;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterStundenlohnRepository;
import org.example.kalkulationsprogramm.repository.SvSatzRepository;
import org.example.kalkulationsprogramm.service.lohn.MinijobGrenzeService;
import org.example.kalkulationsprogramm.service.lohn.MitarbeiterMonatslohn;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Laufendes Jahr (HOCHRECHNUNG): Liegen Lohnabrechnungen vor, wird ihr Brutto aufs Jahr
 * hochgerechnet (Summe × 12 / Monate mit Abrechnung) statt Stundenlohn × Sollstunden.
 * Dummy-Personen: Max Mustermann, Erika Musterfrau.
 */
class VerrechnungslohnLohnabrechnungHochrechnungTest {

    private LohnabrechnungRepository lohnabrechnungen;
    private SvSatzRepository svSaetze;
    private VerrechnungslohnLohnBlock lohnBlock;

    @BeforeEach
    void setUp() {
        lohnabrechnungen = mock(LohnabrechnungRepository.class);
        svSaetze = mock(SvSatzRepository.class);
        when(svSaetze.findFirstBySatzTypAndGueltigAbLessThanEqualOrderByGueltigAbDesc(any(), any()))
                .thenReturn(Optional.empty());
        // Nur RV gesamt 20 % → AG-Anteil 10 %, damit AG-SV sichtbar mitgerechnet wird.
        SvSatz rv = new SvSatz();
        rv.setProzent(new BigDecimal("20.00"));
        when(svSaetze.findFirstBySatzTypAndGueltigAbLessThanEqualOrderByGueltigAbDesc(eq(SvSatzTyp.RV_GESAMT), any()))
                .thenReturn(Optional.of(rv));
        FirmeninformationRepository firma = mock(FirmeninformationRepository.class);
        when(firma.findById(anyLong())).thenReturn(Optional.empty());
        MinijobGrenzeService grenzen = mock(MinijobGrenzeService.class);
        when(grenzen.betragAm(any())).thenReturn(Optional.of(new BigDecimal("603.00")));
        lohnBlock = new VerrechnungslohnLohnBlock(mock(MitarbeiterStundenlohnRepository.class), lohnabrechnungen,
                new org.example.kalkulationsprogramm.service.lohn.LohnnebenkostenSaetzeLader(svSaetze,
                        new org.example.kalkulationsprogramm.service.bgbescheid.BgSatzRegelLader(
                                mock(org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository.class), firma)),
                new MitarbeiterMonatslohn(grenzen, Clock.systemDefaultZone()));
    }

    private void abrechnungen(Object[]... zeilen) {
        when(lohnabrechnungen.summeUndMonateJeMitarbeiter(2026)).thenReturn(List.of(zeilen));
    }

    private static Mitarbeiter max() {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(2L);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setBeschaeftigungsart(Beschaeftigungsart.REGULAER);
        m.setStundenlohn(new BigDecimal("20.00"));
        return m;
    }

    private static MitarbeiterJahr jahr(Mitarbeiter m, Modus modus, Set<LocalDate> ausgeklammert) {
        return new MitarbeiterJahr(m, 2026, modus, Map.of(), ausgeklammert);
    }

    @Test
    void bruttoWirdAusDenAbrechnungenAufsJahrHochgerechnet() {
        abrechnungen(new Object[]{2L, new BigDecimal("27000.00"), 9L});
        List<DatenLuecke> luecken = new ArrayList<>();

        MitarbeiterLohnZeile zeile = lohnBlock.berechne(jahr(max(), Modus.HOCHRECHNUNG, Set.of()),
                lohnBlock.kontext(2026), luecken);

        assertThat(zeile.getQuelle()).isEqualTo(LohnQuelle.LOHNABRECHNUNG_HOCHGERECHNET);
        assertThat(zeile.getLohnabrechnungenMonate()).isEqualTo(9);
        assertThat(zeile.getBruttoJahr()).isEqualByComparingTo("36000.00");
        assertThat(zeile.isBruttoIstDefault()).isFalse();
        assertThat(zeile.getAgAnteilSv()).isEqualByComparingTo("3600.00");
        assertThat(zeile.getGesamtkosten()).isEqualByComparingTo("39600.00");
        assertThat(luecken).isEmpty();
    }

    @Test
    void krankengeldTageKuerzenNichtNochEinmal() {
        abrechnungen(new Object[]{2L, new BigDecimal("27000.00"), 9L});
        Set<LocalDate> krank = Set.of(LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 3), LocalDate.of(2026, 3, 4));

        MitarbeiterLohnZeile zeile = lohnBlock.berechne(jahr(max(), Modus.HOCHRECHNUNG, krank),
                lohnBlock.kontext(2026), new ArrayList<>());

        assertThat(zeile.getAusgeklammerteTage()).isEqualTo(3);
        assertThat(zeile.getGesamtkosten()).isEqualByComparingTo("39600.00");
    }

    @Test
    void echteAbrechnungenGehenVorDerMinijobGrenze() {
        Mitarbeiter erika = max();
        erika.setVorname("Erika");
        erika.setNachname("Musterfrau");
        erika.setBeschaeftigungsart(Beschaeftigungsart.MINIJOB);
        erika.setLohnart(Lohnart.MINIJOB_GRENZE);
        abrechnungen(new Object[]{2L, new BigDecimal("1500.00"), 3L});

        MitarbeiterLohnZeile zeile = lohnBlock.berechne(jahr(erika, Modus.HOCHRECHNUNG, Set.of()),
                lohnBlock.kontext(2026), new ArrayList<>());

        assertThat(zeile.getQuelle()).isEqualTo(LohnQuelle.LOHNABRECHNUNG_HOCHGERECHNET);
        assertThat(zeile.getBruttoJahr()).isEqualByComparingTo("6000.00");
    }

    @Test
    void ohneAbrechnungenBleibtDerStundenlohnHochgerechnet() {
        abrechnungen(new Object[]{99L, new BigDecimal("27000.00"), 9L}); // andere Person

        MitarbeiterLohnZeile zeile = lohnBlock.berechne(jahr(max(), Modus.HOCHRECHNUNG, Set.of()),
                lohnBlock.kontext(2026), new ArrayList<>());

        assertThat(zeile.getQuelle()).isEqualTo(LohnQuelle.STUNDENLOHN_HOCHRECHNUNG);
        assertThat(zeile.isBruttoIstDefault()).isTrue();
        assertThat(zeile.getLohnabrechnungenMonate()).isZero();
    }

    @Test
    void geschaeftsfuehrerBleibtKalkulatorisch() {
        Mitarbeiter gf = max();
        gf.setIstGeschaeftsfuehrer(true);
        gf.setBeschaeftigungsart(Beschaeftigungsart.GF_SV_FREI);
        gf.setKalkulatorischerLohnMonat(new BigDecimal("4000.00"));
        abrechnungen(new Object[]{2L, new BigDecimal("27000.00"), 9L});

        MitarbeiterLohnZeile zeile = lohnBlock.berechne(jahr(gf, Modus.HOCHRECHNUNG, Set.of()),
                lohnBlock.kontext(2026), new ArrayList<>());

        assertThat(zeile.getQuelle()).isEqualTo(LohnQuelle.KALKULATORISCH);
        assertThat(zeile.getBruttoJahr()).isEqualByComparingTo("48000.00");
    }

    @Test
    void rueckwirkendBleibtUnveraendert() {
        abrechnungen(new Object[]{2L, new BigDecimal("27000.00"), 9L});
        when(lohnabrechnungen.sumBruttolohnByMitarbeiterIdAndJahr(2L, 2026)).thenReturn(new BigDecimal("27000.00"));
        when(lohnabrechnungen.countByMitarbeiterIdAndJahr(2L, 2026)).thenReturn(9L);

        MitarbeiterLohnZeile zeile = lohnBlock.berechne(jahr(max(), Modus.RUECKWIRKEND, Set.of()),
                lohnBlock.kontext(2026), new ArrayList<>());

        assertThat(zeile.getQuelle()).isEqualTo(LohnQuelle.LOHNABRECHNUNG);
        assertThat(zeile.isBruttoIstDefault()).isTrue();
    }

    @Test
    void abrechnungenWerdenEinmalFuerAlleGeladen() {
        abrechnungen(new Object[]{2L, new BigDecimal("27000.00"), 9L});
        VerrechnungslohnLohnBlock.LohnKontext kontext = lohnBlock.kontext(2026);

        lohnBlock.berechne(jahr(max(), Modus.HOCHRECHNUNG, Set.of()), kontext, new ArrayList<>());
        Mitarbeiter zweiter = max();
        zweiter.setId(3L);
        lohnBlock.berechne(jahr(zweiter, Modus.HOCHRECHNUNG, Set.of()), kontext, new ArrayList<>());

        verify(lohnabrechnungen, times(1)).summeUndMonateJeMitarbeiter(2026);
        verify(lohnabrechnungen, never()).sumBruttolohnByMitarbeiterIdAndJahr(any(), any());
    }

    @Test
    void hochrechnungRechnetZwoelfDurchMonate() {
        assertThat(new LohnabrechnungenJahr(new BigDecimal("1000.00"), 3).bruttoJahr()).isEqualByComparingTo("4000.00");
        assertThat(new LohnabrechnungenJahr(new BigDecimal("1000.00"), 7).bruttoJahr()).isEqualByComparingTo("1714.29");
        assertThat(new LohnabrechnungenJahr(new BigDecimal("1000.00"), 0).zaehlt()).isFalse();
        assertThat(new LohnabrechnungenJahr(BigDecimal.ZERO, 3).zaehlt()).isFalse();
        assertThat(new LohnabrechnungenJahr(null, 3).zaehlt()).isFalse();
        assertThat(new LohnabrechnungenJahr(new BigDecimal("1.00"), 1).zaehlt()).isTrue();
    }
}
