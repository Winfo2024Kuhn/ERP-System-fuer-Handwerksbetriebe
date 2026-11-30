package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.DatenLuecke;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.LueckenArt;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.MitarbeiterStundenZeile;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.Modus;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Fachregel 11 (docs/stundensatz-rechner-api.md): Der Geschäftsführer gibt seine produktiven
 * Stunden pro Woche an, statt ein Zeitkonto zu führen. Jahr 2026: 261 Werktage, mit zwei
 * Werktags-Feiertagen (1.1., 25.12.) bleiben 259. Dummy-Person: Max Mustermann.
 */
class VerrechnungslohnProduktiveStundenTest {

    private static final int JAHR = 2026;
    private static final Set<LocalDate> FEIERTAGE = Set.of(LocalDate.of(JAHR, 1, 1), LocalDate.of(JAHR, 12, 25));
    private static final BigDecimal INTERNE_QUOTE = new BigDecimal("0.05");

    private AbwesenheitRepository abwesenheiten;
    private ZeitbuchungRepository zeitbuchungen;
    private VerrechnungslohnStundenBlock block;

    @BeforeEach
    void setUp() {
        abwesenheiten = mock(AbwesenheitRepository.class);
        when(abwesenheiten.sumStundenByMitarbeiterIdAndTypAndDatumBetween(any(), any(), any(), any()))
                .thenReturn(BigDecimal.ZERO);
        when(abwesenheiten.sumStundenOhnePhasenTypen(any(), any(), any(), any(), any())).thenReturn(BigDecimal.ZERO);
        zeitbuchungen = mock(ZeitbuchungRepository.class);
        when(zeitbuchungen.sumStundenByMitarbeiterAndProjektArtAndZeitraum(any(), any(), any(), anyList()))
                .thenReturn(BigDecimal.ZERO);
        block = new VerrechnungslohnStundenBlock(abwesenheiten, zeitbuchungen, mock(FeiertagService.class));
    }

    private static Mitarbeiter max(boolean geschaeftsfuehrer, String stundenProWoche) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(7L);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setIstGeschaeftsfuehrer(geschaeftsfuehrer);
        m.setJahresUrlaub(25);
        m.setProduktiveStundenProWoche(stundenProWoche == null ? null : new BigDecimal(stundenProWoche));
        return m;
    }

    private MitarbeiterStundenZeile rechne(Mitarbeiter m, Modus modus, Map<LocalDate, ZeitkontoVersion> versionen,
                                           List<DatenLuecke> luecken) {
        return block.berechne(new MitarbeiterJahr(m, JAHR, modus, versionen, Set.of()), FEIERTAGE, INTERNE_QUOTE, luecken);
    }

    private static Map<LocalDate, ZeitkontoVersion> vollesZeitkonto() {
        ZeitkontoVersion v = mock(ZeitkontoVersion.class);
        when(v.getSollstundenFuerTag(anyInt())).thenAnswer(inv -> (int) inv.getArgument(0) <= 5
                ? new BigDecimal("8.00") : BigDecimal.ZERO);
        Map<LocalDate, ZeitkontoVersion> versionen = new HashMap<>();
        for (LocalDate d = LocalDate.of(JAHR, 1, 1); d.getYear() == JAHR; d = d.plusDays(1)) {
            versionen.put(d, v);
        }
        return versionen;
    }

    @Test
    void hochrechnungMitWochenangabeRechnetMoBisFrOhneFeiertageUndOhneInterneQuote() {
        List<DatenLuecke> luecken = new ArrayList<>();

        MitarbeiterStundenZeile zeile = rechne(max(true, "30"), Modus.HOCHRECHNUNG, Map.of(), luecken);

        // 259 Werktage × 6 h
        assertThat(zeile.getSollstunden()).isEqualByComparingTo("1554.00");
        assertThat(zeile.getFeiertagsstunden()).isEqualByComparingTo("12.00");
        // Standards mit Wochenstunden / 5: 25 Urlaubstage × 6 h, 8 Krankheitstage × 6 h
        assertThat(zeile.getUrlaubsstunden()).isEqualByComparingTo("150.00");
        assertThat(zeile.getKrankheitsstunden()).isEqualByComparingTo("48.00");
        assertThat(zeile.getInterneStunden()).isEqualByComparingTo("0");
        assertThat(zeile.isInterneIstDefault()).isFalse();
        assertThat(zeile.isSollIstDefault()).isFalse();
        assertThat(zeile.getVerkaeuflicheStunden()).isEqualByComparingTo("1356.00");
        assertThat(zeile.getProduktiveStundenProWoche()).isEqualByComparingTo("30");
        assertThat(zeile.isStundenAusWochenangabe()).isTrue();
        assertThat(luecken).isEmpty();
    }

    @Test
    void gebuchterUrlaubUndKrankheitWerdenAbgezogen() {
        when(abwesenheiten.sumStundenByMitarbeiterIdAndTypAndDatumBetween(eq(7L), any(), any(), any()))
                .thenReturn(new BigDecimal("60.00"));
        when(abwesenheiten.sumStundenOhnePhasenTypen(eq(7L), any(), any(), any(), any()))
                .thenReturn(new BigDecimal("12.00"));

        MitarbeiterStundenZeile zeile = rechne(max(true, "30"), Modus.HOCHRECHNUNG, Map.of(), new ArrayList<>());

        assertThat(zeile.getUrlaubsstunden()).isEqualByComparingTo("60.00");
        assertThat(zeile.getKrankheitsstunden()).isEqualByComparingTo("12.00");
        assertThat(zeile.isUrlaubIstDefault()).isFalse();
        assertThat(zeile.isKrankheitIstDefault()).isFalse();
        assertThat(zeile.getVerkaeuflicheStunden()).isEqualByComparingTo("1482.00");
    }

    @Test
    void wochenangabeGehtAuchVorEinVorhandenesZeitkonto() {
        MitarbeiterStundenZeile zeile = rechne(max(true, "20"), Modus.HOCHRECHNUNG, vollesZeitkonto(), new ArrayList<>());

        assertThat(zeile.getSollstunden()).isEqualByComparingTo("1036.00");
        assertThat(zeile.isStundenAusWochenangabe()).isTrue();
    }

    @Test
    void wochenangabeNullErgibtNullStunden() {
        List<DatenLuecke> luecken = new ArrayList<>();

        MitarbeiterStundenZeile zeile = rechne(max(true, "0"), Modus.HOCHRECHNUNG, Map.of(), luecken);

        assertThat(zeile.getSollstunden()).isEqualByComparingTo("0");
        assertThat(zeile.getUrlaubsstunden()).isEqualByComparingTo("0");
        assertThat(zeile.getKrankheitsstunden()).isEqualByComparingTo("0");
        assertThat(zeile.getVerkaeuflicheStunden()).isEqualByComparingTo("0");
        assertThat(luecken).isEmpty();
    }

    @Test
    void rueckwirkendMitZeitbuchungenNimmtDieBuchungen() {
        when(zeitbuchungen.sumStundenByMitarbeiterAndProjektArtAndZeitraum(eq(7L), any(), any(),
                argThat(arten -> arten.stream().allMatch(a -> a.isProduktiv())))).thenReturn(new BigDecimal("900.00"));
        when(zeitbuchungen.sumStundenByMitarbeiterAndProjektArtAndZeitraum(eq(7L), any(), any(),
                argThat(arten -> arten.stream().noneMatch(a -> a.isProduktiv())))).thenReturn(new BigDecimal("100.00"));
        List<DatenLuecke> luecken = new ArrayList<>();

        MitarbeiterStundenZeile zeile = rechne(max(true, "30"), Modus.RUECKWIRKEND, Map.of(), luecken);

        assertThat(zeile.getVerkaeuflicheStunden()).isEqualByComparingTo("900.00");
        assertThat(zeile.getInterneStunden()).isEqualByComparingTo("100.00");
        assertThat(zeile.isStundenAusWochenangabe()).isFalse();
        assertThat(zeile.getSollstunden()).isEqualByComparingTo("1554.00");
        assertThat(luecken).isEmpty();
    }

    @Test
    void rueckwirkendOhneZeitbuchungenRechnetAusDerWochenangabe() {
        List<DatenLuecke> luecken = new ArrayList<>();

        MitarbeiterStundenZeile zeile = rechne(max(true, "30"), Modus.RUECKWIRKEND, Map.of(), luecken);

        assertThat(zeile.getVerkaeuflicheStunden()).isEqualByComparingTo("1356.00");
        assertThat(zeile.getInterneStunden()).isEqualByComparingTo("0");
        assertThat(zeile.isStundenAusWochenangabe()).isTrue();
        assertThat(luecken).isEmpty();
    }

    @Test
    void ohneAngabeUndOhneZeitkontoKommtDerHinweisProduktiveStundenFehlen() {
        List<DatenLuecke> luecken = new ArrayList<>();

        MitarbeiterStundenZeile zeile = rechne(max(true, null), Modus.HOCHRECHNUNG, Map.of(), luecken);

        // wie bisher: 8 h je Werktag, interne Quote 5 %
        assertThat(zeile.getSollstunden()).isEqualByComparingTo("2072.00");
        assertThat(zeile.getInterneStunden()).isEqualByComparingTo("103.60");
        assertThat(zeile.isSollIstDefault()).isTrue();
        assertThat(zeile.getProduktiveStundenProWoche()).isNull();
        assertThat(zeile.isStundenAusWochenangabe()).isFalse();
        assertThat(luecken).singleElement().satisfies(l -> {
            assertThat(l.getArt()).isEqualTo(LueckenArt.PRODUKTIVE_STUNDEN_FEHLEN);
            assertThat(l.getMitarbeiterId()).isEqualTo(7L);
            assertThat(l.getProblem()).isEqualTo("Bitte beim Mitarbeiter angeben, wie viele Stunden pro Woche "
                    + "Max Mustermann selbst produktiv arbeitet (Baustelle, Werkstatt). Bis dahin rechnet das "
                    + "Programm mit 8 h pro Werktag.");
        });
    }

    @Test
    void ohneAngabeMitVollemZeitkontoKeinHinweis() {
        List<DatenLuecke> luecken = new ArrayList<>();

        MitarbeiterStundenZeile zeile = rechne(max(true, null), Modus.HOCHRECHNUNG, vollesZeitkonto(), luecken);

        assertThat(zeile.getSollstunden()).isEqualByComparingTo("2072.00");
        assertThat(luecken).isEmpty();
    }

    @Test
    void ohneAngabeRueckwirkendOhneBuchungenBehaeltZeitbuchungenFehlen() {
        List<DatenLuecke> luecken = new ArrayList<>();

        rechne(max(true, null), Modus.RUECKWIRKEND, Map.of(), luecken);

        assertThat(luecken).extracting(DatenLuecke::getArt)
                .containsExactly(LueckenArt.PRODUKTIVE_STUNDEN_FEHLEN, LueckenArt.ZEITBUCHUNGEN_FEHLEN);
    }

    @Test
    void mitarbeiterOhneGeschaeftsfuehrerIgnoriertEinenAltenWert() {
        List<DatenLuecke> luecken = new ArrayList<>();

        MitarbeiterStundenZeile zeile = rechne(max(false, "30"), Modus.HOCHRECHNUNG, Map.of(), luecken);

        assertThat(zeile.getSollstunden()).isEqualByComparingTo("2072.00");
        assertThat(zeile.getProduktiveStundenProWoche()).isNull();
        assertThat(zeile.isStundenAusWochenangabe()).isFalse();
        assertThat(luecken).extracting(DatenLuecke::getArt).containsExactly(LueckenArt.ARBEITSZEITEN_FEHLEN);
    }

    @Test
    void nurBueroBleibtBeiNullOhneHinweis() {
        Mitarbeiter gf = max(true, "30");
        gf.setKeineVerkaufbarenStunden(true);
        List<DatenLuecke> luecken = new ArrayList<>();

        MitarbeiterStundenZeile zeile = rechne(gf, Modus.HOCHRECHNUNG, Map.of(), luecken);

        assertThat(zeile.getVerkaeuflicheStunden()).isEqualByComparingTo("0");
        assertThat(zeile.isStundenAusWochenangabe()).isFalse();
        assertThat(luecken).isEmpty();

        Mitarbeiter ohneAngabe = max(true, null);
        ohneAngabe.setKeineVerkaufbarenStunden(true);
        rechne(ohneAngabe, Modus.HOCHRECHNUNG, Map.of(), luecken);
        assertThat(luecken).isEmpty();
    }
}
