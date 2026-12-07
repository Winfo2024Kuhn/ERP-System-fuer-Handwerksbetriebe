package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Lohnart;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.DatenLuecke;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.LohnQuelle;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.LueckenArt;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.MitarbeiterLohnZeile;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.MitarbeiterStundenZeile;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.Modus;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterStundenlohnRepository;
import org.example.kalkulationsprogramm.repository.SvSatzRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.FeiertagService;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Stundensatz-Rechner mit festem Monatslohn bzw. Minijob-Grenze und „keine verkaufbaren Stunden“
 * (Ehegattengehalt, V452). Dummy-Person: Erika Musterfrau, Minijob im Büro.
 */
class VerrechnungslohnFesterMonatslohnTest {

    private LohnabrechnungRepository lohnabrechnungen;
    private ZeitbuchungRepository zeitbuchungen;
    private VerrechnungslohnLohnBlock lohnBlock;
    private VerrechnungslohnStundenBlock stundenBlock;
    private VerrechnungslohnLohnBlock.LohnKontext kontext;

    @BeforeEach
    void setUp() {
        lohnabrechnungen = mock(LohnabrechnungRepository.class);
        zeitbuchungen = mock(ZeitbuchungRepository.class);
        MinijobGrenzeService grenzen = mock(MinijobGrenzeService.class);
        // Grenzwechsel zum 1.1.2027: 2026 gilt 603 €, ab 2027 633 €.
        when(grenzen.betragAm(any())).thenAnswer(inv -> {
            LocalDate tag = inv.getArgument(0);
            return Optional.of(new BigDecimal(tag.getYear() >= 2027 ? "633.00" : "603.00"));
        });
        SvSatzRepository svSaetze = mock(SvSatzRepository.class);
        when(svSaetze.findFirstBySatzTypAndGueltigAbLessThanEqualOrderByGueltigAbDesc(any(), any()))
                .thenReturn(Optional.empty());
        FirmeninformationRepository firma = mock(FirmeninformationRepository.class);
        when(firma.findById(anyLong())).thenReturn(Optional.empty());
        lohnBlock = new VerrechnungslohnLohnBlock(mock(MitarbeiterStundenlohnRepository.class), lohnabrechnungen,
                new org.example.kalkulationsprogramm.service.lohn.LohnnebenkostenSaetzeLader(svSaetze,
                        new org.example.kalkulationsprogramm.service.bgbescheid.BgSatzRegelLader(
                                mock(org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository.class), firma)),
                new MitarbeiterMonatslohn(grenzen, Clock.systemDefaultZone()));
        kontext = lohnBlock.kontext(2026);

        AbwesenheitRepository abwesenheiten = mock(AbwesenheitRepository.class);
        when(abwesenheiten.sumStundenByMitarbeiterIdAndTypAndDatumBetween(any(), any(), any(), any()))
                .thenReturn(BigDecimal.ZERO);
        when(abwesenheiten.sumStundenOhnePhasenTypen(any(), any(), any(), any(), any())).thenReturn(BigDecimal.ZERO);
        stundenBlock = new VerrechnungslohnStundenBlock(abwesenheiten, zeitbuchungen, mock(FeiertagService.class));
    }

    private static Mitarbeiter erika(Lohnart art, boolean keineVerkaufbaren) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(5L);
        m.setVorname("Erika");
        m.setNachname("Musterfrau");
        m.setBeschaeftigungsart(Beschaeftigungsart.MINIJOB);
        m.setLohnart(art);
        m.setFesterMonatslohn(art == Lohnart.MONATSLOHN ? new BigDecimal("450.00") : null);
        m.setKeineVerkaufbarenStunden(keineVerkaufbaren);
        m.setStundenlohn(new BigDecimal("15.00"));
        return m;
    }

    private static MitarbeiterJahr jahr(Mitarbeiter m, int jahr, Modus modus) {
        return new MitarbeiterJahr(m, jahr, modus, Map.of(), Set.of());
    }

    @Test
    void minijobGrenzeHochrechnungIstSummeDerZwoelfGrenzen() {
        List<DatenLuecke> luecken = new ArrayList<>();
        MitarbeiterLohnZeile zeile = lohnBlock.berechne(jahr(erika(Lohnart.MINIJOB_GRENZE, true), 2026,
                Modus.HOCHRECHNUNG), kontext, luecken);

        assertThat(zeile.getBruttoJahr()).isEqualByComparingTo("7236.00");
        assertThat(zeile.getQuelle()).isEqualTo(LohnQuelle.MINIJOB_GRENZE);
        assertThat(zeile.isBruttoIstDefault()).isFalse();
        assertThat(luecken).isEmpty();
    }

    @Test
    void grenzwechselZumJahresbeginnWirktImNeuenJahr() {
        MitarbeiterLohnZeile zeile = lohnBlock.berechne(jahr(erika(Lohnart.MINIJOB_GRENZE, true), 2027,
                Modus.HOCHRECHNUNG), kontext, new ArrayList<>());

        assertThat(zeile.getBruttoJahr()).isEqualByComparingTo("7596.00");
    }

    @Test
    void festerMonatslohnHatEigeneQuelle() {
        MitarbeiterLohnZeile zeile = lohnBlock.berechne(jahr(erika(Lohnart.MONATSLOHN, false), 2026,
                Modus.HOCHRECHNUNG), kontext, new ArrayList<>());

        assertThat(zeile.getBruttoJahr()).isEqualByComparingTo("5400.00");
        assertThat(zeile.getQuelle()).isEqualTo(LohnQuelle.FESTER_MONATSLOHN);
    }

    @Test
    void rueckwirkendOhneAbrechnungenNimmtFestenMonatslohnOhneLuecke() {
        when(lohnabrechnungen.sumBruttolohnByMitarbeiterIdAndJahr(anyLong(), anyInt())).thenReturn(null);
        when(lohnabrechnungen.countByMitarbeiterIdAndJahr(anyLong(), anyInt())).thenReturn(0L);
        List<DatenLuecke> luecken = new ArrayList<>();

        MitarbeiterLohnZeile zeile = lohnBlock.berechne(jahr(erika(Lohnart.MINIJOB_GRENZE, true), 2026,
                Modus.RUECKWIRKEND), kontext, luecken);

        assertThat(zeile.getQuelle()).isEqualTo(LohnQuelle.MINIJOB_GRENZE);
        assertThat(zeile.getBruttoJahr()).isEqualByComparingTo("7236.00");
        assertThat(luecken).isEmpty();
    }

    @Test
    void rueckwirkendGehenEchteAbrechnungenVor() {
        when(lohnabrechnungen.sumBruttolohnByMitarbeiterIdAndJahr(anyLong(), anyInt())).thenReturn(new BigDecimal("7000.00"));
        when(lohnabrechnungen.countByMitarbeiterIdAndJahr(anyLong(), anyInt())).thenReturn(12L);

        MitarbeiterLohnZeile zeile = lohnBlock.berechne(jahr(erika(Lohnart.MINIJOB_GRENZE, true), 2026,
                Modus.RUECKWIRKEND), kontext, new ArrayList<>());

        assertThat(zeile.getQuelle()).isEqualTo(LohnQuelle.LOHNABRECHNUNG);
        assertThat(zeile.getBruttoJahr()).isEqualByComparingTo("7000.00");
    }

    @Test
    void geschaeftsfuehrerBleibtKalkulatorisch() {
        Mitarbeiter gf = erika(Lohnart.MONATSLOHN, false);
        gf.setIstGeschaeftsfuehrer(true);
        gf.setBeschaeftigungsart(Beschaeftigungsart.GF_SV_FREI);
        gf.setKalkulatorischerLohnMonat(new BigDecimal("4000.00"));

        MitarbeiterLohnZeile zeile = lohnBlock.berechne(jahr(gf, 2026, Modus.HOCHRECHNUNG), kontext, new ArrayList<>());

        assertThat(zeile.getQuelle()).isEqualTo(LohnQuelle.KALKULATORISCH);
        assertThat(zeile.getBruttoJahr()).isEqualByComparingTo("48000.00");
    }

    @Test
    void keineVerkaufbarenStundenHochrechnung() {
        List<DatenLuecke> luecken = new ArrayList<>();
        MitarbeiterStundenZeile zeile = stundenBlock.berechne(jahr(erika(Lohnart.MINIJOB_GRENZE, true), 2026,
                Modus.HOCHRECHNUNG), Set.of(), new BigDecimal("0.10"), luecken);

        assertThat(zeile.isKeineVerkaufbarenStunden()).isTrue();
        assertThat(zeile.getVerkaeuflicheStunden()).isEqualByComparingTo("0");
        assertThat(zeile.getSollstunden()).isPositive();
        // Ohne Arbeitszeiten (8 h-Annahme) gäbe es sonst den Hinweis ARBEITSZEITEN_FEHLEN.
        assertThat(luecken).isEmpty();
    }

    @Test
    void keineVerkaufbarenStundenRueckwirkendOhneZeitbuchungsHinweis() {
        when(zeitbuchungen.sumStundenByMitarbeiterAndProjektArtAndZeitraum(any(), any(), any(), any()))
                .thenReturn(BigDecimal.ZERO);
        List<DatenLuecke> luecken = new ArrayList<>();

        MitarbeiterStundenZeile zeile = stundenBlock.berechne(jahr(erika(Lohnart.MINIJOB_GRENZE, true), 2026,
                Modus.RUECKWIRKEND), Set.of(), BigDecimal.ZERO, luecken);

        assertThat(zeile.getVerkaeuflicheStunden()).isEqualByComparingTo("0");
        assertThat(luecken).extracting(DatenLuecke::getArt)
                .doesNotContain(LueckenArt.ZEITBUCHUNGEN_FEHLEN, LueckenArt.ARBEITSZEITEN_FEHLEN);
    }

    @Test
    void keineVerkaufbarenStundenAuchWennProduktivGebuchtWurde() {
        when(zeitbuchungen.sumStundenByMitarbeiterAndProjektArtAndZeitraum(any(), any(), any(), any()))
                .thenReturn(new BigDecimal("120.00"));

        MitarbeiterStundenZeile zeile = stundenBlock.berechne(jahr(erika(Lohnart.MINIJOB_GRENZE, true), 2026,
                Modus.RUECKWIRKEND), Set.of(), BigDecimal.ZERO, new ArrayList<>());

        assertThat(zeile.getVerkaeuflicheStunden()).isEqualByComparingTo("0");
    }

    @Test
    void ohneSchalterBleibtAllesWieBisher() {
        List<DatenLuecke> luecken = new ArrayList<>();
        MitarbeiterStundenZeile zeile = stundenBlock.berechne(jahr(erika(Lohnart.STUNDENLOHN, false), 2026,
                Modus.HOCHRECHNUNG), Set.of(), new BigDecimal("0.10"), luecken);

        assertThat(zeile.isKeineVerkaufbarenStunden()).isFalse();
        assertThat(zeile.getVerkaeuflicheStunden()).isPositive();
        assertThat(luecken).extracting(DatenLuecke::getArt).contains(LueckenArt.ARBEITSZEITEN_FEHLEN);
    }
}
