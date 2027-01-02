package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.Projekt.FehlendeLohnabrechnungDto;
import org.example.kalkulationsprogramm.dto.Projekt.MonatsumsatzDto;
import org.example.kalkulationsprogramm.dto.Projekt.UmsatzStatistikDto;
import org.example.kalkulationsprogramm.repository.BelegausgabenJeMonat;
import org.example.kalkulationsprogramm.repository.BelegausgabenRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LohnsummeJeMonat;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzHerkunft;
import org.example.kalkulationsprogramm.service.lohn.LohnnebenkostenSaetze;
import org.example.kalkulationsprogramm.service.lohn.SvSaetze;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.example.kalkulationsprogramm.repository.KundenabzugJeMonat;
import org.example.kalkulationsprogramm.repository.KundenabzugRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Monatswerte der Erfolgsanalyse: Umsatz, Eingangsrechnungen, Kassenbons und tatsächlich gezahlte Löhne. */
class ErfolgsanalyseMonateTest {

    private LieferantGeschaeftsdokumentRepository eingangsrechnungen;
    private ErfolgsanalyseLohnkosten lohnkosten;
    private FehlendeLohnabrechnungenLader luecken;
    private BelegausgabenRepository belege;
    private KundenabzugRepository kundenabzuege;
    private ErfolgsanalyseMonate erfolgsanalyse;

    @BeforeEach
    void setUp() {
        eingangsrechnungen = mock(LieferantGeschaeftsdokumentRepository.class);
        lohnkosten = mock(ErfolgsanalyseLohnkosten.class);
        luecken = mock(FehlendeLohnabrechnungenLader.class);
        belege = mock(BelegausgabenRepository.class);
        kundenabzuege = mock(KundenabzugRepository.class);
        erfolgsanalyse = erfolgsanalyse(Steuerart.REGEL);
        when(luecken.fuer(anyInt(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new FehlendeLohnabrechnungen.Ergebnis(List.of(), false));
        when(lohnkosten.fuerJahr(anyInt())).thenAnswer(inv -> LohnkostenJahr.aus(inv.getArgument(0), List.of(),
                ohneNebenkosten(), null));
    }

    private ErfolgsanalyseMonate erfolgsanalyse(Steuerart steuerart) {
        return new ErfolgsanalyseMonate(eingangsrechnungen, lohnkosten, luecken,
                new ErfolgsanalyseBelegausgaben(belege), TestSteuer.ermittlung(steuerart), kundenabzuege);
    }

    private void belegeImJahr(int jahr, BelegausgabenJeMonat... zeilen) {
        when(belege.summeJeMonat(LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 31))).thenReturn(List.of(zeilen));
    }

    private static BelegausgabenJeMonat belegsumme(int monat, String netto, String brutto) {
        return new BelegausgabenJeMonat(monat, netto == null ? null : new BigDecimal(netto),
                brutto == null ? null : new BigDecimal(brutto));
    }

    private UmsatzStatistikDto fuelle(int jahr, Integer monat, List<UmsatzRechnung> rechnungen,
            List<UmsatzRechnung> vorjahr, boolean mitLohn) {
        UmsatzStatistikDto statistik = new UmsatzStatistikDto();
        erfolgsanalyse.fuelle(statistik, jahr, monat, rechnungen, vorjahr, mitLohn);
        return statistik;
    }

    private List<MonatsumsatzDto> monate(int jahr, Integer monat, List<UmsatzRechnung> rechnungen,
            List<UmsatzRechnung> vorjahr, boolean mitLohn) {
        return fuelle(jahr, monat, rechnungen, vorjahr, mitLohn).getMonatsUmsaetze();
    }

    private static LohnnebenkostenSaetze ohneNebenkosten() {
        return new LohnnebenkostenSaetze(SvSaetze.leer(), BgSatzHerkunft.keiner());
    }

    private static UmsatzRechnung ausgangsrechnung(int jahr, int monat, String netto) {
        return ausgangsrechnung(jahr, monat, netto, null);
    }

    private static UmsatzRechnung ausgangsrechnung(int jahr, int monat, String netto,
            org.example.kalkulationsprogramm.domain.Projekt projekt) {
        return new UmsatzRechnung(LocalDate.of(jahr, monat, 10), new BigDecimal(netto).doubleValue(), projekt, null);
    }

    private static LieferantGeschaeftsdokument eingangsrechnung(int jahr, int monat, String netto, boolean bezahlt) {
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setDokumentDatum(LocalDate.of(jahr, monat, 12));
        gd.setBetragNetto(new BigDecimal(netto));
        gd.setBezahlt(bezahlt);
        return gd;
    }

    private void eingangsrechnungenImJahr(int jahr, LieferantGeschaeftsdokument... docs) {
        when(eingangsrechnungen.findRechnungenByDatumBetween(LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 31)))
                .thenReturn(List.of(docs));
    }

    private void loehneImJahr(int jahr, LohnsummeJeMonat... zeilen) {
        when(lohnkosten.fuerJahr(jahr)).thenReturn(LohnkostenJahr.aus(jahr, List.of(zeilen), ohneNebenkosten(), null));
    }

    private static LohnsummeJeMonat lohn(int monat, String brutto) {
        return new LohnsummeJeMonat(monat, Beschaeftigungsart.REGULAER, null, new BigDecimal(brutto));
    }

    @Test
    void liefertZwoelfMonateOhneMonatsfilterSonstBisZumMonat() {
        assertThat(monate(2026, null, List.of(), List.of(), true)).hasSize(12);
        assertThat(monate(2026, 3, List.of(), List.of(), true)).extracting(MonatsumsatzDto::getMonat)
                .containsExactly(1, 2, 3);
    }

    @Test
    void umsatzJeMonatNettoAusGestelltenRechnungenBeiderJahre() {
        List<MonatsumsatzDto> ergebnis = monate(2026, null,
                List.of(ausgangsrechnung(2026, 3, "10000.00"), ausgangsrechnung(2026, 3, "10000.00")),
                List.of(ausgangsrechnung(2025, 3, "5000.00")), true);

        MonatsumsatzDto maerz = ergebnis.get(2);
        assertThat(maerz.getDiesesJahr()).isEqualTo(20000.00, offset(0.001));
        assertThat(maerz.getLetztesJahr()).isEqualTo(5000.00, offset(0.001));
        assertThat(ergebnis.get(3).getDiesesJahr()).isZero();
    }

    @Test
    void gutschriftUndStornoMindernDenUmsatzIhresMonats() {
        List<MonatsumsatzDto> ergebnis = monate(2026, null, List.of(ausgangsrechnung(2026, 3, "1000.00"),
                ausgangsrechnung(2026, 3, "-200.00"), ausgangsrechnung(2026, 4, "-1000.00")), List.of(), true);

        assertThat(ergebnis.get(2).getDiesesJahr()).isEqualTo(800.00, offset(0.001));
        assertThat(ergebnis.get(3).getDiesesJahr()).isEqualTo(-1000.00, offset(0.001));
    }

    @Test
    void eingangsrechnungenNettoNurBezahlteUndMitSkontoAusDemGezahltenBetrag() {
        LieferantGeschaeftsdokument mitSkonto = eingangsrechnung(2026, 3, "1000.00", true);
        mitSkonto.setMitSkonto(true);
        mitSkonto.setTatsaechlichGezahlt(new BigDecimal("1166.20"));
        mitSkonto.setMwstSatz(new BigDecimal("0.19"));
        eingangsrechnungenImJahr(2026, eingangsrechnung(2026, 3, "6000.00", true), mitSkonto,
                eingangsrechnung(2026, 3, "500.00", false));
        eingangsrechnungenImJahr(2025, eingangsrechnung(2025, 3, "4000.00", true));

        MonatsumsatzDto maerz = monate(2026, null, List.of(), List.of(), true).get(2);

        // 6000 + 1166,20 / 1,19 = 6000 + 980; die offene Rechnung zählt nicht
        assertThat(maerz.getLieferantenkosten()).isEqualTo(6980.00, offset(0.001));
        assertThat(maerz.getLieferantenkostenVorjahr()).isEqualTo(4000.00, offset(0.001));
    }

    @Test
    void kleinunternehmerZaehltEingangsrechnungenMitUmsatzsteuer() {
        erfolgsanalyse = erfolgsanalyse(Steuerart.KLEINUNTERNEHMER);
        LieferantGeschaeftsdokument gezahlt = eingangsrechnung(2026, 3, "1000.00", true);
        gezahlt.setBetragBrutto(new BigDecimal("1190.00"));
        gezahlt.setTatsaechlichGezahlt(new BigDecimal("1166.20"));
        LieferantGeschaeftsdokument mitBrutto = eingangsrechnung(2026, 3, "100.00", true);
        mitBrutto.setBetragBrutto(new BigDecimal("107.00"));
        LieferantGeschaeftsdokument nurNetto = eingangsrechnung(2026, 3, "200.00", true);
        LieferantGeschaeftsdokument gutschrift = eingangsrechnung(2026, 3, "-50.00", true);
        gutschrift.setBetragBrutto(new BigDecimal("-59.50"));
        eingangsrechnungenImJahr(2026, gezahlt, mitBrutto, nurNetto, gutschrift);
        eingangsrechnungenImJahr(2025, eingangsrechnung(2025, 3, "100.00", true));

        MonatsumsatzDto maerz = monate(2026, null, List.of(), List.of(), false).get(2);

        // 1166,20 gezahlt + 107 brutto + 200 × 1,19 − 59,50; das Vorjahr nach heutiger Einstellung
        assertThat(maerz.getLieferantenkosten()).isEqualTo(1451.70, offset(0.001));
        assertThat(maerz.getLieferantenkostenVorjahr()).isEqualTo(119.00, offset(0.001));
    }

    @Test
    void belegausgabenStehenNettoInEinemEigenenPosten() {
        belegeImJahr(2026, belegsumme(3, "80.00", "95.20"), belegsumme(12, "10.00", "11.90"));
        belegeImJahr(2025, belegsumme(3, "50.00", "59.50"));

        List<MonatsumsatzDto> ergebnis = monate(2026, null, List.of(), List.of(), false);

        MonatsumsatzDto maerz = ergebnis.get(2);
        assertThat(maerz.getBelegausgaben()).isEqualTo(80.00);
        assertThat(maerz.getBelegausgabenVorjahr()).isEqualTo(50.00);
        assertThat(maerz.getLieferantenkosten()).isZero();
        assertThat(ergebnis.get(11).getBelegausgaben()).isEqualTo(10.00);
        assertThat(ergebnis.get(0).getBelegausgaben()).isZero();
        assertThat(ergebnis.get(0).getBelegausgabenVorjahr()).isZero();
    }

    @Test
    void kleinunternehmerZaehltBelegausgabenMitUmsatzsteuerInBeidenJahren() {
        erfolgsanalyse = erfolgsanalyse(Steuerart.KLEINUNTERNEHMER);
        belegeImJahr(2026, belegsumme(3, "80.00", "95.20"));
        belegeImJahr(2025, belegsumme(3, "50.00", "59.50"));

        MonatsumsatzDto maerz = monate(2026, 3, List.of(), List.of(), false).get(2);

        assertThat(maerz.getBelegausgaben()).isEqualTo(95.20);
        assertThat(maerz.getBelegausgabenVorjahr()).isEqualTo(59.50);
    }

    @Test
    void belegeEinesMonatsGanzOhneBetragZaehlenNull() {
        belegeImJahr(2026, belegsumme(3, null, null));

        assertThat(monate(2026, 3, List.of(), List.of(), false).get(2).getBelegausgaben()).isZero();
    }

    @Test
    void eingangsrechnungMitProjektzuordnungZaehltGenauEinmal() {
        // Früher zog die Erfolgsanalyse projektzugeordnete Rechnungen doppelt ab:
        // als „Projektmaterial“ und als Lieferantenkosten.
        org.example.kalkulationsprogramm.domain.Projekt projekt = new org.example.kalkulationsprogramm.domain.Projekt();
        projekt.setId(5L);
        org.example.kalkulationsprogramm.domain.LieferantDokument dokument =
                new org.example.kalkulationsprogramm.domain.LieferantDokument();
        org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil anteil =
                new org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil();
        anteil.setProjekt(projekt);
        anteil.setDokument(dokument);
        anteil.setProzent(100);
        anteil.setBerechneterBetrag(new BigDecimal("2000.00"));
        dokument.getProjektAnteile().add(anteil);
        LieferantGeschaeftsdokument zugeordnet = eingangsrechnung(2026, 3, "2000.00", true);
        zugeordnet.setDokument(dokument);
        eingangsrechnungenImJahr(2026, zugeordnet);
        UmsatzRechnung ausgang = ausgangsrechnung(2026, 3, "10000.00", projekt);

        MonatsumsatzDto maerz = monate(2026, null, List.of(ausgang), List.of(), true).get(2);

        assertThat(maerz.getLieferantenkosten()).isEqualTo(2000.00, offset(0.001));
    }

    @Test
    void skontoOhneMwstSatzRechnetMitNeunzehnProzent() {
        LieferantGeschaeftsdokument mitSkonto = eingangsrechnung(2026, 3, "1000.00", true);
        mitSkonto.setMitSkonto(true);
        mitSkonto.setTatsaechlichGezahlt(new BigDecimal("1190.00"));
        eingangsrechnungenImJahr(2026, mitSkonto);

        assertThat(monate(2026, null, List.of(), List.of(), true).get(2).getLieferantenkosten())
                .isEqualTo(1000.00, offset(0.001));
    }

    @Test
    void gezahlterBetragZaehltAuchOhneSkontoUeberDasVerhaeltnisNettoZuBrutto() {
        // Issue #545: Kürzung ohne Skonto – 1.100 € statt 1.190 € gezahlt
        LieferantGeschaeftsdokument gekuerzt = eingangsrechnung(2026, 3, "1000.00", true);
        gekuerzt.setBetragBrutto(new BigDecimal("1190.00"));
        gekuerzt.setMwstSatz(new BigDecimal("0.07"));
        gekuerzt.setMitSkonto(false);
        gekuerzt.setTatsaechlichGezahlt(new BigDecimal("1100.00"));
        eingangsrechnungenImJahr(2026, gekuerzt);

        // 1100 × 1000 / 1190 (Verhältnis hat Vorrang vor dem MwSt-Satz)
        assertThat(monate(2026, null, List.of(), List.of(), true).get(2).getLieferantenkosten())
                .isEqualTo(924.37, offset(0.01));
    }

    @Test
    void gutschriftZaehltImmerMitIhremNettobetrag() {
        LieferantGeschaeftsdokument gutschrift = eingangsrechnung(2026, 3, "-100.00", true);
        gutschrift.setBetragBrutto(new BigDecimal("-119.00"));
        gutschrift.setTatsaechlichGezahlt(new BigDecimal("50.00"));
        var dokument = new org.example.kalkulationsprogramm.domain.LieferantDokument();
        dokument.setTyp(org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.GUTSCHRIFT);
        gutschrift.setDokument(dokument);
        eingangsrechnungenImJahr(2026, gutschrift);

        assertThat(monate(2026, null, List.of(), List.of(), true).get(2).getLieferantenkosten())
                .isEqualTo(-100.00, offset(0.001));
    }

    @Test
    void gezahlterBetragOhneBruttoRechnetMitMwstSatzDerRechnung() {
        LieferantGeschaeftsdokument ohneBrutto = eingangsrechnung(2026, 3, "1000.00", true);
        ohneBrutto.setMwstSatz(new BigDecimal("0.07"));
        ohneBrutto.setTatsaechlichGezahlt(new BigDecimal("1070.00"));
        eingangsrechnungenImJahr(2026, ohneBrutto);

        assertThat(monate(2026, null, List.of(), List.of(), true).get(2).getLieferantenkosten())
                .isEqualTo(1000.00, offset(0.001));
    }

    @Test
    void adminSiehtLohnkostenBeiderJahre() {
        loehneImJahr(2026, lohn(3, "3200.00"));
        loehneImJahr(2025, lohn(3, "3000.00"));

        List<MonatsumsatzDto> ergebnis = monate(2026, null, List.of(), List.of(), true);

        assertThat(ergebnis.get(2).getLohnkosten()).isEqualTo(3200.00, offset(0.001));
        assertThat(ergebnis.get(2).getLohnkostenVorjahr()).isEqualTo(3000.00, offset(0.001));
        assertThat(ergebnis.get(3).getLohnkosten()).isZero();
    }

    @Test
    void fehlendeLohnabrechnungenKommenAlsListeMit() {
        FehlendeLohnabrechnungDto fehlt = new FehlendeLohnabrechnungDto(1L, "Max Mustermann", 2026, 2);
        when(luecken.fuer(2026, null)).thenReturn(new FehlendeLohnabrechnungen.Ergebnis(List.of(fehlt), false));

        UmsatzStatistikDto statistik = fuelle(2026, null, List.of(), List.of(), true);

        assertThat(statistik.getFehlendeLohnabrechnungen()).containsExactly(fehlt);
        assertThat(statistik.getKeineLohnabrechnungenImJahr()).isFalse();
    }

    @Test
    void vergangenesJahrOhneJedeAbrechnungKommtAlsHinweis() {
        when(luecken.fuer(2024, 6)).thenReturn(new FehlendeLohnabrechnungen.Ergebnis(List.of(), true));

        UmsatzStatistikDto statistik = fuelle(2024, 6, List.of(), List.of(), true);

        assertThat(statistik.getKeineLohnabrechnungenImJahr()).isTrue();
        assertThat(statistik.getFehlendeLohnabrechnungen()).isEmpty();
    }

    @Test
    void ohneLuecken() {
        UmsatzStatistikDto statistik = fuelle(2026, null, List.of(), List.of(), true);

        assertThat(statistik.getFehlendeLohnabrechnungen()).isEmpty();
        assertThat(statistik.getMonatsUmsaetze().get(0).getLohnkosten()).isZero();
    }

    @Test
    void nichtAdminBekommtKeineLohnzahlenUndLaedtSieNichtEinmal() {
        loehneImJahr(2026, lohn(1, "3200.00"));

        UmsatzStatistikDto statistik = fuelle(2026, null, List.of(), List.of(), false);

        assertThat(statistik.getMonatsUmsaetze()).allSatisfy(m -> {
            assertThat(m.getLohnkosten()).isNull();
            assertThat(m.getLohnkostenVorjahr()).isNull();
        });
        assertThat(statistik.getFehlendeLohnabrechnungen()).isNull();
        assertThat(statistik.getKeineLohnabrechnungenImJahr()).isNull();
        verify(lohnkosten, never()).fuerJahr(anyInt());
        verify(luecken, never()).fuer(anyInt(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void kundenabzuegeJeMonatStehenNebenDemUmsatz() {
        when(kundenabzuege.summeJeMonat(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(List.of(new KundenabzugJeMonat(3, new BigDecimal("20.00"))));
        when(kundenabzuege.summeJeMonat(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31)))
                .thenReturn(List.of(new KundenabzugJeMonat(3, new BigDecimal("5.50"))));

        List<MonatsumsatzDto> ergebnis = monate(2026, null, List.of(ausgangsrechnung(2026, 3, "1000.00")), List.of(),
                false);

        assertThat(ergebnis.get(2).getKundenabzuege()).isEqualTo(20.00, offset(0.001));
        assertThat(ergebnis.get(2).getKundenabzuegeVorjahr()).isEqualTo(5.50, offset(0.001));
        assertThat(ergebnis.get(2).getDiesesJahr()).isEqualTo(1000.00, offset(0.001));
        assertThat(ergebnis.get(3).getKundenabzuege()).isZero();
    }
}
