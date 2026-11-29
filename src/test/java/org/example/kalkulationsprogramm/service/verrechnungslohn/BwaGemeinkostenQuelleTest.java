package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.repository.BwaPositionRepository;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.example.kalkulationsprogramm.service.verrechnungslohn.BwaGemeinkostenQuelle.BwaJahreswert;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Fachregel 2: Jahreswert aus der neuesten zählenden BWA, sonst Summe der Monate; hochgerechnet × 12 / m. */
class BwaGemeinkostenQuelleTest {

    private BwaUploadRepository uploads;
    private BwaPositionRepository positionen;
    private BwaGemeinkostenQuelle quelle;
    private final List<Object[]> werte = new ArrayList<>();

    @BeforeEach
    void setUp() {
        uploads = mock(BwaUploadRepository.class);
        positionen = mock(BwaPositionRepository.class);
        quelle = new BwaGemeinkostenQuelle(uploads, positionen);
        when(positionen.werteFuerRechner(anyCollection())).thenReturn(werte);
    }

    private static BwaUpload bwa(long id, Integer monat) {
        BwaUpload b = new BwaUpload();
        b.setId(id);
        b.setJahr(2026);
        b.setMonat(monat);
        return b;
    }

    private void zeile(long bwaId, BwaKostengruppe gruppe, String monat, String kumuliert, BwaLeseQuelle q) {
        werte.add(new Object[]{bwaId, gruppe, monat == null ? null : new BigDecimal(monat),
                kumuliert == null ? null : new BigDecimal(kumuliert), q});
    }

    @Test
    void ohneZaehlendeBwaLeer() {
        when(uploads.findZaehlendeMitZeilen(2026)).thenReturn(List.of());
        assertThat(quelle.fuerJahr(2026)).isEmpty();
    }

    @Test
    void kumuliertDerNeuestenBwaWirdAufsJahrHochgerechnet() {
        when(uploads.findZaehlendeMitZeilen(2026)).thenReturn(List.of(bwa(10, 6), bwa(5, 9)));
        zeile(5, BwaKostengruppe.VERSICHERUNG_BEITRAG, "350", "3150.00", BwaLeseQuelle.LOKAL);
        zeile(5, BwaKostengruppe.VERSICHERUNG_BEITRAG, null, "900.00", BwaLeseQuelle.LOKAL);
        zeile(5, BwaKostengruppe.FAHRZEUG, "20", "180.00", BwaLeseQuelle.HAND);
        zeile(10, BwaKostengruppe.FAHRZEUG, "20", "99999.00", BwaLeseQuelle.LOKAL); // ältere BWA zählt nicht

        BwaJahreswert wert = quelle.fuerJahr(2026).orElseThrow();

        assertThat(wert.bwaId()).isEqualTo(5L);
        assertThat(wert.monat()).isEqualTo(9);
        assertThat(wert.anzahlMonate()).isEqualTo(9);
        assertThat(wert.hochgerechnet()).isTrue();
        assertThat(wert.faktor()).isEqualByComparingTo("1.3333");
        assertThat(wert.betraege().get(BwaKostengruppe.VERSICHERUNG_BEITRAG)).isEqualByComparingTo("5400.00");
        assertThat(wert.betraege().get(BwaKostengruppe.FAHRZEUG)).isEqualByComparingTo("240.00");
        assertThat(wert.leseQuelle()).isEqualTo(BwaLeseQuelle.LOKAL);
    }

    @Test
    void dezemberBleibtUnveraendert() {
        when(uploads.findZaehlendeMitZeilen(2026)).thenReturn(List.of(bwa(5, 12)));
        zeile(5, BwaKostengruppe.RAUM, "1000", "12000.00", BwaLeseQuelle.KI);

        BwaJahreswert wert = quelle.fuerJahr(2026).orElseThrow();

        assertThat(wert.hochgerechnet()).isFalse();
        assertThat(wert.faktor()).isEqualByComparingTo("1");
        assertThat(wert.betraege().get(BwaKostengruppe.RAUM)).isEqualByComparingTo("12000.00");
        assertThat(wert.leseQuelle()).isEqualTo(BwaLeseQuelle.KI);
    }

    @Test
    void jahreswerteOhneMonatZaehlenAlsZwoelfMonate() {
        when(uploads.findZaehlendeMitZeilen(2026)).thenReturn(List.of(bwa(4, 11), bwa(5, null)));
        zeile(5, BwaKostengruppe.RAUM, null, "13000.00", BwaLeseQuelle.HAND);

        BwaJahreswert wert = quelle.fuerJahr(2026).orElseThrow();

        assertThat(wert.bwaId()).isEqualTo(5L);
        assertThat(wert.monat()).isNull();
        assertThat(wert.anzahlMonate()).isEqualTo(12);
        assertThat(wert.betraege().get(BwaKostengruppe.RAUM)).isEqualByComparingTo("13000.00");
    }

    @Test
    void handzeileNurMitMonatsbetragZaehltFuerAlleMonateBisDahin() {
        when(uploads.findZaehlendeMitZeilen(2026)).thenReturn(List.of(bwa(5, 6)));
        zeile(5, BwaKostengruppe.VERSICHERUNG_BEITRAG, null, "600.00", BwaLeseQuelle.LOKAL);
        zeile(5, BwaKostengruppe.VERSICHERUNG_BEITRAG, "50.00", null, BwaLeseQuelle.HAND);

        BwaJahreswert wert = quelle.fuerJahr(2026).orElseThrow();

        // (600 + 50 × 6) × 12 / 6
        assertThat(wert.betraege().get(BwaKostengruppe.VERSICHERUNG_BEITRAG)).isEqualByComparingTo("1800.00");
    }

    @Test
    void ohneKumuliertWerdenDieMonateSummiertJeMonatNurDieNeuesteBwa() {
        when(uploads.findZaehlendeMitZeilen(2026)).thenReturn(List.of(bwa(7, 2), bwa(6, 2), bwa(3, 1)));
        zeile(3, BwaKostengruppe.BUERO_TELEFON, "100", null, BwaLeseQuelle.HAND);
        zeile(6, BwaKostengruppe.BUERO_TELEFON, "999", null, BwaLeseQuelle.HAND); // ersetzt durch BWA 7
        zeile(7, BwaKostengruppe.BUERO_TELEFON, "110", null, BwaLeseQuelle.HAND);

        BwaJahreswert wert = quelle.fuerJahr(2026).orElseThrow();

        assertThat(wert.bwaId()).isEqualTo(7L);
        assertThat(wert.anzahlMonate()).isEqualTo(2);
        assertThat(wert.faktor()).isEqualByComparingTo("6");
        assertThat(wert.betraege().get(BwaKostengruppe.BUERO_TELEFON)).isEqualByComparingTo("1260.00");
        assertThat(wert.leseQuelle()).isEqualTo(BwaLeseQuelle.HAND);
    }

    @Test
    void gutschriftenMindernDieGruppe() {
        when(uploads.findZaehlendeMitZeilen(2026)).thenReturn(List.of(bwa(5, 12)));
        zeile(5, BwaKostengruppe.FAHRZEUG, null, "1000.00", BwaLeseQuelle.LOKAL);
        zeile(5, BwaKostengruppe.FAHRZEUG, null, "-200.00", BwaLeseQuelle.LOKAL);

        assertThat(quelle.fuerJahr(2026).orElseThrow().betraege().get(BwaKostengruppe.FAHRZEUG))
                .isEqualByComparingTo("800.00");
    }

    @Test
    void privatanteilMindertDieGruppeHoechstensBisNull() {
        when(uploads.findZaehlendeMitZeilen(2026)).thenReturn(List.of(bwa(5, 9)));
        zeile(5, BwaKostengruppe.FAHRZEUG, null, "9000.00", BwaLeseQuelle.LOKAL);
        zeile(5, BwaKostengruppe.FAHRZEUG, null, "-3000.00", BwaLeseQuelle.LOKAL); // 8921 Kfz-Privatanteil
        zeile(5, BwaKostengruppe.BUERO_TELEFON, null, "100.00", BwaLeseQuelle.LOKAL);
        zeile(5, BwaKostengruppe.BUERO_TELEFON, null, "-150.00", BwaLeseQuelle.LOKAL); // 8922 größer als die Kosten

        BwaJahreswert wert = quelle.fuerJahr(2026).orElseThrow();

        // (9000 − 3000) × 12 / 9
        assertThat(wert.betraege().get(BwaKostengruppe.FAHRZEUG)).isEqualByComparingTo("8000.00");
        assertThat(wert.betraege().get(BwaKostengruppe.BUERO_TELEFON)).isEqualByComparingTo("0.00");
    }

    private static BwaUpload bwa(long id, int jahr, Integer monat) {
        BwaUpload b = bwa(id, monat);
        b.setJahr(jahr);
        return b;
    }

    @Test
    void abschreibungAusDerDezemberBwaUnveraendert() {
        when(uploads.findZaehlendeMitZeilen(2025)).thenReturn(List.of(bwa(3, 2025, 12)));
        zeile(3, BwaKostengruppe.ABSCHREIBUNG, "700.00", "8400.00", BwaLeseQuelle.LOKAL);

        assertThat(quelle.abschreibungAusJahresabschluss(2025)).hasValueSatisfying(
                betrag -> assertThat(betrag).isEqualByComparingTo("8400.00"));
    }

    @Test
    void abschreibungAusJahreswertenOhneMonat() {
        when(uploads.findZaehlendeMitZeilen(2025)).thenReturn(List.of(bwa(3, 2025, null)));
        zeile(3, BwaKostengruppe.ABSCHREIBUNG, null, "6000.00", BwaLeseQuelle.HAND);

        assertThat(quelle.abschreibungAusJahresabschluss(2025)).hasValueSatisfying(
                betrag -> assertThat(betrag).isEqualByComparingTo("6000.00"));
    }

    @Test
    void keineAbschreibungAusEinerBwaVorDezember() {
        when(uploads.findZaehlendeMitZeilen(2025)).thenReturn(List.of(bwa(3, 2025, 11)));
        zeile(3, BwaKostengruppe.ABSCHREIBUNG, null, "8400.00", BwaLeseQuelle.LOKAL);

        assertThat(quelle.abschreibungAusJahresabschluss(2025)).isEmpty();
    }

    @Test
    void keineAbschreibungOhneBetragOderOhneBwa() {
        when(uploads.findZaehlendeMitZeilen(2025)).thenReturn(List.of(bwa(3, 2025, 12)));
        zeile(3, BwaKostengruppe.RAUM, null, "8400.00", BwaLeseQuelle.LOKAL);
        when(uploads.findZaehlendeMitZeilen(2024)).thenReturn(List.of());

        assertThat(quelle.abschreibungAusJahresabschluss(2025)).isEmpty();
        assertThat(quelle.abschreibungAusJahresabschluss(2024)).isEmpty();
    }
}
