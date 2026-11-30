package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ProjektArt;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.InterneQuelle;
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
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Fachregel 12 (docs/stundensatz-rechner-api.md): Im laufenden Jahr gilt der eigene interne Anteil
 * aus den Zeitbuchungen, sobald mindestens 20 Stunden gebucht sind. Jahr 2026 ohne Zeitkonto:
 * Soll 259 × 8 = 2072 h, Urlaub 25 × 8 = 200 h, Krankheit 8 × 8 = 64 h → Basis 1808 h.
 * Dummy-Person: Max Mustermann.
 */
class VerrechnungslohnInternerAnteilTest {

    private static final int JAHR = 2026;
    private static final Set<LocalDate> FEIERTAGE = Set.of(LocalDate.of(JAHR, 1, 1), LocalDate.of(JAHR, 12, 25));
    private static final BigDecimal QUOTE = new BigDecimal("0.05");

    private ZeitbuchungRepository zeitbuchungen;
    private VerrechnungslohnStundenBlock block;

    @BeforeEach
    void setUp() {
        AbwesenheitRepository abwesenheiten = mock(AbwesenheitRepository.class);
        when(abwesenheiten.sumStundenByMitarbeiterIdAndTypAndDatumBetween(any(), any(), any(), any()))
                .thenReturn(BigDecimal.ZERO);
        when(abwesenheiten.sumStundenOhnePhasenTypen(any(), any(), any(), any(), any())).thenReturn(BigDecimal.ZERO);
        zeitbuchungen = mock(ZeitbuchungRepository.class);
        when(zeitbuchungen.sumStundenByMitarbeiterAndProjektArtAndZeitraum(any(), any(), any(), anyList()))
                .thenReturn(BigDecimal.ZERO);
        block = new VerrechnungslohnStundenBlock(abwesenheiten, zeitbuchungen, mock(FeiertagService.class));
    }

    private void gebucht(String produktiv, String intern) {
        when(zeitbuchungen.sumStundenByMitarbeiterAndProjektArtAndZeitraum(eq(7L), any(), any(),
                argThat(arten -> arten != null && arten.stream().allMatch(ProjektArt::isProduktiv))))
                .thenReturn(new BigDecimal(produktiv));
        when(zeitbuchungen.sumStundenByMitarbeiterAndProjektArtAndZeitraum(eq(7L), any(), any(),
                argThat(arten -> arten != null && arten.stream().noneMatch(ProjektArt::isProduktiv))))
                .thenReturn(new BigDecimal(intern));
    }

    private static Mitarbeiter max() {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(7L);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setJahresUrlaub(25);
        return m;
    }

    private MitarbeiterStundenZeile rechne(Mitarbeiter m, Modus modus) {
        return block.berechne(new MitarbeiterJahr(m, JAHR, modus, Map.of(), Set.of()), FEIERTAGE, QUOTE,
                new ArrayList<>());
    }

    @Test
    void eigenerAnteilAusDenBuchungen() {
        gebucht("104", "173");

        MitarbeiterStundenZeile z = rechne(max(), Modus.HOCHRECHNUNG);

        // 1808 × 173 / 277 = 1129,18
        assertThat(z.getInterneStunden()).isEqualByComparingTo("1129.18");
        assertThat(z.getVerkaeuflicheStunden()).isEqualByComparingTo("678.82");
        assertThat(z.getInterneQuelle()).isEqualTo(InterneQuelle.ZEITBUCHUNGEN);
        assertThat(z.getInterneAnteilProzent()).isEqualByComparingTo("62.5");
        assertThat(z.isInterneIstDefault()).isFalse();
    }

    @Test
    void abGenau20StundenZaehlenDieBuchungen() {
        gebucht("15", "5");

        MitarbeiterStundenZeile z = rechne(max(), Modus.HOCHRECHNUNG);

        assertThat(z.getInterneStunden()).isEqualByComparingTo("452.00");
        assertThat(z.getVerkaeuflicheStunden()).isEqualByComparingTo("1356.00");
        assertThat(z.getInterneAnteilProzent()).isEqualByComparingTo("25.0");
    }

    @Test
    void unter20StundenGiltDieEingestellteQuote() {
        gebucht("10", "9.99");

        MitarbeiterStundenZeile z = rechne(max(), Modus.HOCHRECHNUNG);

        assertThat(z.getInterneStunden()).isEqualByComparingTo("103.60");
        assertThat(z.getVerkaeuflicheStunden()).isEqualByComparingTo("1704.40");
        assertThat(z.getInterneQuelle()).isEqualTo(InterneQuelle.STANDARD);
        assertThat(z.getInterneAnteilProzent()).isEqualByComparingTo("5.0");
        assertThat(z.isInterneIstDefault()).isTrue();
    }

    @Test
    void ohneBuchungenGiltDieEingestellteQuote() {
        MitarbeiterStundenZeile z = rechne(max(), Modus.HOCHRECHNUNG);

        assertThat(z.getInterneQuelle()).isEqualTo(InterneQuelle.STANDARD);
        assertThat(z.getInterneStunden()).isEqualByComparingTo("103.60");
    }

    @Test
    void rundungEinDrittel() {
        gebucht("14", "7");

        MitarbeiterStundenZeile z = rechne(max(), Modus.HOCHRECHNUNG);

        assertThat(z.getInterneStunden()).isEqualByComparingTo("602.67");
        assertThat(z.getVerkaeuflicheStunden()).isEqualByComparingTo("1205.33");
        assertThat(z.getInterneAnteilProzent()).isEqualByComparingTo("33.3");
    }

    @Test
    void nurInternGebuchtErgibtNullVerkaufbar() {
        gebucht("0", "30");

        MitarbeiterStundenZeile z = rechne(max(), Modus.HOCHRECHNUNG);

        assertThat(z.getVerkaeuflicheStunden()).isEqualByComparingTo("0");
        assertThat(z.getInterneAnteilProzent()).isEqualByComparingTo("100.0");
    }

    @Test
    void geschaeftsfuehrerMitWochenangabeBleibtOhneIntern() {
        gebucht("100", "100");
        Mitarbeiter gf = max();
        gf.setIstGeschaeftsfuehrer(true);
        gf.setProduktiveStundenProWoche(new BigDecimal("30"));

        MitarbeiterStundenZeile z = rechne(gf, Modus.HOCHRECHNUNG);

        assertThat(z.getInterneStunden()).isEqualByComparingTo("0");
        assertThat(z.getVerkaeuflicheStunden()).isEqualByComparingTo("1356.00");
        assertThat(z.getInterneQuelle()).isEqualTo(InterneQuelle.KEINE);
        assertThat(z.getInterneAnteilProzent()).isEqualByComparingTo("0");
    }

    @Test
    void nurBueroBleibtBeiNull() {
        gebucht("100", "100");
        Mitarbeiter buero = max();
        buero.setKeineVerkaufbarenStunden(true);

        MitarbeiterStundenZeile z = rechne(buero, Modus.HOCHRECHNUNG);

        assertThat(z.getVerkaeuflicheStunden()).isEqualByComparingTo("0");
        assertThat(z.getInterneQuelle()).isEqualTo(InterneQuelle.KEINE);
        assertThat(z.getInterneAnteilProzent()).isEqualByComparingTo("0");
    }

    @Test
    void rueckwirkendUnveraendertMitQuelleZeitbuchungen() {
        gebucht("900", "100");

        MitarbeiterStundenZeile z = rechne(max(), Modus.RUECKWIRKEND);

        assertThat(z.getInterneStunden()).isEqualByComparingTo("100");
        assertThat(z.getVerkaeuflicheStunden()).isEqualByComparingTo("900.00");
        assertThat(z.getInterneQuelle()).isEqualTo(InterneQuelle.ZEITBUCHUNGEN);
        assertThat(z.getInterneAnteilProzent()).isEqualByComparingTo("10.0");
        assertThat(z.isInterneIstDefault()).isFalse();
    }
}
