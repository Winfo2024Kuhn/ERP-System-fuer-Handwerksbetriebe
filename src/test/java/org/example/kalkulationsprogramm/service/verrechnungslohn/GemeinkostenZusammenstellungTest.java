package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto;
import org.example.kalkulationsprogramm.service.festekosten.FesteKostenJeMonat;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.GemeinkostenQuelle;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.GemeinkostenZeile;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.ZeilenQuelle;
import org.example.kalkulationsprogramm.service.verrechnungslohn.BwaGemeinkostenQuelle.BwaJahreswert;
import org.example.kalkulationsprogramm.service.verrechnungslohn.VerrechnungslohnGemeinkostenBlock.Posten;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Fachregel 1 und 8: BWA ersetzt die Belege (nie beides addiert), eigene Beträge gehen vor. */
class GemeinkostenZusammenstellungTest {

    private BwaGemeinkostenQuelle bwaQuelle;
    private VerrechnungslohnGemeinkostenBlock belegBlock;
    private GemeinkostenZusammenstellung zusammenstellung;
    private FesteKostenJeMonat festeKosten;

    @BeforeEach
    void setUp() {
        bwaQuelle = mock(BwaGemeinkostenQuelle.class);
        belegBlock = mock(VerrechnungslohnGemeinkostenBlock.class);
        festeKosten = mock(FesteKostenJeMonat.class);
        zusammenstellung = new GemeinkostenZusammenstellung(bwaQuelle, belegBlock, festeKosten);
        when(belegBlock.berechne(2026)).thenReturn(new VerrechnungslohnGemeinkostenBlock.Ergebnis(List.of(
                new Posten(4L, "Fuhrpark", new BigDecimal("3000.00"), true),
                new Posten(5L, "Versicherungen & Beiträge", BigDecimal.ZERO.setScale(2), false)),
                new BigDecimal("3000.004")));
    }

    private static GemeinkostenZeile zeile(VerrechnungslohnErgebnisDto dto, String schluessel) {
        return dto.getGemeinkostenZeilen().stream().filter(z -> z.getSchluessel().equals(schluessel)).findFirst()
                .orElseThrow();
    }

    @Test
    void ohneBwaKommenDieKostenAusDenBelegen() {
        when(bwaQuelle.fuerJahr(2026)).thenReturn(Optional.empty());
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();

        zusammenstellung.fuelle(dto, 2026, Map.of("KS:5", new BigDecimal("800.00")));

        assertThat(dto.getGemeinkostenQuelle()).isEqualTo(GemeinkostenQuelle.BELEGE);
        assertThat(dto.getBwaStand()).isNull();
        GemeinkostenZeile fuhrpark = zeile(dto, "KS:4");
        assertThat(fuhrpark.getQuelle()).isEqualTo(ZeilenQuelle.BELEGE);
        assertThat(fuhrpark.isGestreckt()).isTrue();
        assertThat(fuhrpark.isFehltVermutlich()).isFalse();
        GemeinkostenZeile versicherung = zeile(dto, "KS:5");
        assertThat(versicherung.getBetragAutomatisch()).isEqualByComparingTo("0");
        assertThat(versicherung.getBetragEigen()).isEqualByComparingTo("800.00");
        assertThat(versicherung.getBetrag()).isEqualByComparingTo("800.00");
        assertThat(versicherung.getQuelle()).isEqualTo(ZeilenQuelle.EIGEN);
        assertThat(versicherung.isFehltVermutlich()).isFalse();
        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("3800.00");
        assertThat(dto.getBelegeVergleichSumme()).isEqualByComparingTo("3000.00");
    }

    @Test
    void mitBwaZaehltNurDieBwaUndDieBelegeSindNurVergleich() {
        when(bwaQuelle.fuerJahr(2026)).thenReturn(Optional.of(new BwaJahreswert(7L, 9, 9, true,
                new BigDecimal("1.3333"), Map.of(BwaKostengruppe.VERSICHERUNG_BEITRAG, new BigDecimal("4200.00"),
                BwaKostengruppe.FAHRZEUG, new BigDecimal("6000.00")), BwaLeseQuelle.LOKAL)));
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();

        zusammenstellung.fuelle(dto, 2026, Map.of("BWA:FAHRZEUG", new BigDecimal("5100.00"), "KS:4", BigDecimal.TEN));

        assertThat(dto.getGemeinkostenQuelle()).isEqualTo(GemeinkostenQuelle.BWA);
        assertThat(dto.getGemeinkostenZeilen()).hasSize(BwaKostengruppe.values().length);
        assertThat(dto.getGemeinkostenZeilen().getFirst().getSchluessel()).isEqualTo("BWA:RAUM");
        GemeinkostenZeile raum = zeile(dto, "BWA:RAUM");
        assertThat(raum.getBezeichnung()).isEqualTo("Miete, Strom & Werkstatt");
        assertThat(raum.isFehltVermutlich()).isTrue();
        assertThat(raum.getQuelle()).isEqualTo(ZeilenQuelle.BWA);
        assertThat(zeile(dto, "BWA:FAHRZEUG").getBetrag()).isEqualByComparingTo("5100.00");
        assertThat(zeile(dto, "BWA:FAHRZEUG").getBetragAutomatisch()).isEqualByComparingTo("6000.00");
        // 4200 + 5100; die Belege (3000) und der eigene Belegbetrag (KS:4) zählen nicht.
        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("9300.00");
        assertThat(dto.getBelegeVergleichSumme()).isEqualByComparingTo("3000.00");
        assertThat(dto.getBwaStand().getBwaId()).isEqualTo(7L);
        assertThat(dto.getBwaStand().getMonat()).isEqualTo(9);
        assertThat(dto.getBwaStand().getAnzahlMonate()).isEqualTo(9);
        assertThat(dto.getBwaStand().isHochgerechnet()).isTrue();
        assertThat(dto.getBwaStand().getFaktor()).isEqualByComparingTo("1.3333");
        assertThat(dto.getBwaStand().getLeseQuelle()).isEqualTo(BwaLeseQuelle.LOKAL);
        assertThat(dto.getBwaStand().getJahr()).isEqualTo(2026);
    }

    private static BwaJahreswert jahreswert(long id, Integer monat, int monate, Map<BwaKostengruppe, BigDecimal> betraege) {
        return new BwaJahreswert(id, monat, monate, monate < 12,
                BigDecimal.valueOf(12).divide(BigDecimal.valueOf(monate), 4, java.math.RoundingMode.HALF_UP),
                betraege, BwaLeseQuelle.LOKAL);
    }

    @Test
    void abschreibungUntermJahrKommtAusDerDezemberBwaDesVorjahres() {
        when(bwaQuelle.fuerJahr(2026)).thenReturn(Optional.of(jahreswert(7L, 9, 9,
                Map.of(BwaKostengruppe.RAUM, new BigDecimal("12000.00")))));
        when(bwaQuelle.abschreibungAusJahresabschluss(2025)).thenReturn(Optional.of(new BigDecimal("8400.00")));
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();

        zusammenstellung.fuelle(dto, 2026, Map.of());

        GemeinkostenZeile afa = zeile(dto, "BWA:ABSCHREIBUNG");
        assertThat(afa.getBetragAutomatisch()).isEqualByComparingTo("8400.00");
        assertThat(afa.getBetrag()).isEqualByComparingTo("8400.00");
        assertThat(afa.getQuelle()).isEqualTo(ZeilenQuelle.BWA_VORJAHR);
        assertThat(afa.isFehltVermutlich()).isFalse();
        assertThat(dto.isAbschreibungFehlt()).isFalse();
        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("20400.00");
    }

    @Test
    void eigeneAbschreibungGehtVorDemVorjahr() {
        when(bwaQuelle.fuerJahr(2026)).thenReturn(Optional.of(jahreswert(7L, 9, 9, Map.of())));
        when(bwaQuelle.abschreibungAusJahresabschluss(2025)).thenReturn(Optional.of(new BigDecimal("8400.00")));
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();

        zusammenstellung.fuelle(dto, 2026, Map.of("BWA:ABSCHREIBUNG", new BigDecimal("5000.00")));

        GemeinkostenZeile afa = zeile(dto, "BWA:ABSCHREIBUNG");
        assertThat(afa.getBetragAutomatisch()).isEqualByComparingTo("8400.00");
        assertThat(afa.getBetrag()).isEqualByComparingTo("5000.00");
        assertThat(afa.getQuelle()).isEqualTo(ZeilenQuelle.EIGEN);
        assertThat(dto.isAbschreibungFehlt()).isFalse();
    }

    @Test
    void ohneJahresabschlussImVorjahrFehltDieAbschreibung() {
        when(bwaQuelle.fuerJahr(2026)).thenReturn(Optional.of(jahreswert(7L, 9, 9, Map.of())));
        when(bwaQuelle.abschreibungAusJahresabschluss(2025)).thenReturn(Optional.empty());
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();

        zusammenstellung.fuelle(dto, 2026, Map.of());

        GemeinkostenZeile afa = zeile(dto, "BWA:ABSCHREIBUNG");
        assertThat(afa.getBetragAutomatisch()).isEqualByComparingTo("0");
        assertThat(afa.getQuelle()).isEqualTo(ZeilenQuelle.BWA);
        assertThat(afa.isFehltVermutlich()).isTrue();
        assertThat(dto.isAbschreibungFehlt()).isTrue();
    }

    @Test
    void eigeneNullBeiFehlenderAbschreibungBleibtEinHinweis() {
        when(bwaQuelle.fuerJahr(2026)).thenReturn(Optional.of(jahreswert(7L, 9, 9, Map.of())));
        when(bwaQuelle.abschreibungAusJahresabschluss(2025)).thenReturn(Optional.empty());
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();

        zusammenstellung.fuelle(dto, 2026, Map.of("BWA:ABSCHREIBUNG", BigDecimal.ZERO));

        assertThat(dto.isAbschreibungFehlt()).isTrue();
    }

    @Test
    void eigeneAbschreibungOhneAutomatikBehebtDenHinweis() {
        when(bwaQuelle.fuerJahr(2026)).thenReturn(Optional.of(jahreswert(7L, 9, 9, Map.of())));
        when(bwaQuelle.abschreibungAusJahresabschluss(2025)).thenReturn(Optional.empty());
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();

        zusammenstellung.fuelle(dto, 2026, Map.of("BWA:ABSCHREIBUNG", new BigDecimal("3000.00")));

        assertThat(dto.isAbschreibungFehlt()).isFalse();
    }

    @Test
    void abschreibungImLaufendenJahrGehtVorUndFragtDasVorjahrNicht() {
        when(bwaQuelle.fuerJahr(2026)).thenReturn(Optional.of(jahreswert(7L, 9, 9,
                Map.of(BwaKostengruppe.ABSCHREIBUNG, new BigDecimal("900.00")))));
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();

        zusammenstellung.fuelle(dto, 2026, Map.of());

        assertThat(zeile(dto, "BWA:ABSCHREIBUNG").getQuelle()).isEqualTo(ZeilenQuelle.BWA);
        assertThat(dto.isAbschreibungFehlt()).isFalse();
        org.mockito.Mockito.verify(bwaQuelle, org.mockito.Mockito.never()).abschreibungAusJahresabschluss(2025);
    }

    @Test
    void beiBelegenGibtEsKeinenAbschreibungsHinweis() {
        when(bwaQuelle.fuerJahr(2026)).thenReturn(Optional.empty());
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();

        zusammenstellung.fuelle(dto, 2026, Map.of());

        assertThat(dto.isAbschreibungFehlt()).isFalse();
    }

    @Test
    void festeKostenFuellenNurGruppenOhneBwaWertUndOhneEigenenWert() {
        when(bwaQuelle.fuerJahr(2026)).thenReturn(Optional.of(jahreswert(7L, 11, 11,
                Map.of(BwaKostengruppe.VERSICHERUNG_BEITRAG, new BigDecimal("4200.00")))));
        when(festeKosten.jahressummeJeGruppe(2026)).thenReturn(Map.of(
                BwaKostengruppe.RAUM, new BigDecimal("12000.00"),
                BwaKostengruppe.VERSICHERUNG_BEITRAG, new BigDecimal("999.00"),
                BwaKostengruppe.ZINSEN_BANK, new BigDecimal("240.00")));
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();

        zusammenstellung.fuelle(dto, 2026, Map.of("BWA:ZINSEN_BANK", new BigDecimal("300.00")));

        GemeinkostenZeile raum = zeile(dto, "BWA:RAUM");
        assertThat(raum.getQuelle()).isEqualTo(ZeilenQuelle.FESTE_KOSTEN);
        assertThat(raum.getBetrag()).isEqualByComparingTo("12000.00");
        assertThat(raum.isFehltVermutlich()).isFalse();
        GemeinkostenZeile versicherung = zeile(dto, "BWA:VERSICHERUNG_BEITRAG");
        assertThat(versicherung.getQuelle()).isEqualTo(ZeilenQuelle.BWA);
        assertThat(versicherung.getBetrag()).isEqualByComparingTo("4200.00");
        GemeinkostenZeile bank = zeile(dto, "BWA:ZINSEN_BANK");
        assertThat(bank.getQuelle()).isEqualTo(ZeilenQuelle.EIGEN);
        assertThat(bank.getBetrag()).isEqualByComparingTo("300.00");
        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("16500.00");
    }

    @Test
    void ohneBwaKommenFesteKostenAlsEigeneZeilenZuDenBelegen() {
        when(bwaQuelle.fuerJahr(2026)).thenReturn(Optional.empty());
        when(festeKosten.jahressummeJeGruppe(2026)).thenReturn(Map.of(BwaKostengruppe.RAUM, new BigDecimal("12000.00")));
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();

        zusammenstellung.fuelle(dto, 2026, Map.of());

        assertThat(dto.getGemeinkostenQuelle()).isEqualTo(GemeinkostenQuelle.BELEGE);
        GemeinkostenZeile raum = zeile(dto, "BWA:RAUM");
        assertThat(raum.getQuelle()).isEqualTo(ZeilenQuelle.FESTE_KOSTEN);
        assertThat(raum.getBezeichnung()).isEqualTo("Miete, Strom & Werkstatt");
        assertThat(dto.getGemeinkostenZeilen()).hasSize(3);
        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("15000.00");
    }
}
