package org.example.kalkulationsprogramm.service.mahnwesen;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.junit.jupiter.api.Test;

/** Garantierte Abstände zwischen den Mahnstufen ({@link Mahnfolge}). */
class MahnfolgeTest
{
    /** Fixes "heute" fuer deterministische Tests (Dummy-Datum, keine Echtdaten). */
    private static final LocalDate HEUTE = LocalDate.of(2026, 6, 11);

    private static Firmeninformation firmaMitAbstaenden(int bisZe, int nachZe, int nachM1)
    {
        Firmeninformation firma = new Firmeninformation();
        firma.setMahnverfahrenAktiv(true);
        firma.setTageBisZahlungserinnerung(bisZe);
        firma.setTageBisErsteMahnung(nachZe);
        firma.setTageBisZweiteMahnung(nachM1);
        return firma;
    }

    private static ProjektGeschaeftsdokument offeneRechnung()
    {
        ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
        rechnung.setDokumentid("RE-2026/06/0001");
        rechnung.setGeschaeftsdokumentart("Rechnung");
        rechnung.setBezahlt(false);
        return rechnung;
    }

    private static ProjektGeschaeftsdokument mahnDokument(Mahnstufe stufe, LocalDate emailVersandDatum)
    {
        ProjektGeschaeftsdokument mahnung = new ProjektGeschaeftsdokument();
        mahnung.setGeschaeftsdokumentart("Mahnung");
        mahnung.setMahnstufe(stufe);
        mahnung.setEmailVersandDatum(emailVersandDatum);
        return mahnung;
    }

    @Test
    void zahlungserinnerungSobaldSchwelleNachFaelligkeitErreicht()
    {
        Firmeninformation firma = firmaMitAbstaenden(7, 7, 7);

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                offeneRechnung(), firma, 7, HEUTE);

        assertThat(stufe).isEqualTo(Mahnstufe.ZAHLUNGSERINNERUNG);
    }

    @Test
    void keineZahlungserinnerungVorDerSchwelle()
    {
        Firmeninformation firma = firmaMitAbstaenden(7, 7, 7);

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                offeneRechnung(), firma, 6, HEUTE);

        assertThat(stufe).isNull();
    }

    @Test
    void ersteMahnungWennAbstandSeitVersandDerZahlungserinnerungErreicht()
    {
        Firmeninformation firma = firmaMitAbstaenden(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(7)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 14, HEUTE);

        assertThat(stufe).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    @Test
    void keineErsteMahnungSolangeAbstandNichtErreicht()
    {
        Firmeninformation firma = firmaMitAbstaenden(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        // Rechnung ist schon 100 Tage ueberfaellig — frueher haette das die
        // 1. Mahnung sofort am Folgetag der Zahlungserinnerung ausgeloest.
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(6)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 100, HEUTE);

        assertThat(stufe).isNull();
    }

    @Test
    void fallbackAufRechnungsdatumWennVersandDatumFehlt()
    {
        Firmeninformation firma = firmaMitAbstaenden(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        ProjektGeschaeftsdokument zahlungserinnerung = mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, null);
        zahlungserinnerung.setRechnungsdatum(HEUTE.minusDays(7));
        rechnung.getMahnungen().add(zahlungserinnerung);

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 14, HEUTE);

        assertThat(stufe).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    @Test
    void fallbackAufUploadDatumWennAuchRechnungsdatumFehlt()
    {
        Firmeninformation firma = firmaMitAbstaenden(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        ProjektGeschaeftsdokument zahlungserinnerung = mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, null);
        zahlungserinnerung.setUploadDatum(HEUTE.minusDays(7));
        rechnung.getMahnungen().add(zahlungserinnerung);

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 14, HEUTE);

        assertThat(stufe).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    @Test
    void mahnungGanzOhneDatenEskaliertNichtAmSelbenTag()
    {
        Firmeninformation firma = firmaMitAbstaenden(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        // Weder Versand- noch Rechnungs- noch Upload-Datum → Stufe gilt als
        // heute versendet, der Abstand kann am selben Tag nicht erreicht sein.
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, null));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 50, HEUTE);

        assertThat(stufe).isNull();
    }

    @Test
    void zweiteMahnungRelativZumVersandDerErstenMahnung()
    {
        Firmeninformation firma = firmaMitAbstaenden(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(20)));
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ERSTE_MAHNUNG, HEUTE.minusDays(7)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 30, HEUTE);

        assertThat(stufe).isEqualTo(Mahnstufe.ZWEITE_MAHNUNG);
    }

    @Test
    void keineZweiteMahnungSolangeAbstandZurErstenNichtErreicht()
    {
        Firmeninformation firma = firmaMitAbstaenden(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(20)));
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ERSTE_MAHNUNG, HEUTE.minusDays(6)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 30, HEUTE);

        assertThat(stufe).isNull();
    }

    @Test
    void abstandNullWirdAufEinenTagGeklemmt_keineSameDayEskalation()
    {
        // Abstand 0 nach der Zahlungserinnerung: Math.max(1, 0) klemmt auf 1 Tag.
        Firmeninformation firma = firmaMitAbstaenden(7, 0, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 7, HEUTE);

        assertThat(stufe).isNull();
    }

    @Test
    void abstandNullEskaliertFruehestensAmFolgetag()
    {
        Firmeninformation firma = firmaMitAbstaenden(7, 0, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(1)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 8, HEUTE);

        assertThat(stufe).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    @Test
    void beiMehrerenDokumentenDerselbenStufeZaehltDasSpaetesteDatum()
    {
        // Manuelle + automatische Zahlungserinnerung koexistieren; die
        // Listen-Reihenfolge aus der DB ist zufaellig. Konservativ zaehlt
        // das spaetere Datum — der Abstand (7 Tage) ist hier erst 5 Tage alt.
        Firmeninformation firma = firmaMitAbstaenden(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(20)));
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(5)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 30, HEUTE);

        assertThat(stufe).isNull();
    }

    @Test
    void alleStufenVersendetLiefertNull()
    {
        Firmeninformation firma = firmaMitAbstaenden(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(30)));
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ERSTE_MAHNUNG, HEUTE.minusDays(20)));
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZWEITE_MAHNUNG, HEUTE.minusDays(10)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 60, HEUTE);

        assertThat(stufe).isNull();
    }

    // ===== Mahnung per Post: erst drucken, dann eskalieren =====

    private static ProjektGeschaeftsdokument briefMahnung(LocalDate angelegt, LocalDate gedrucktAm)
    {
        ProjektGeschaeftsdokument mahnung = mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, null);
        mahnung.setPerPost(true);
        mahnung.setRechnungsdatum(angelegt);
        mahnung.setGedrucktAm(gedrucktAm);
        return mahnung;
    }

    private static Mahnstufe folgeAuf(ProjektGeschaeftsdokument... mahnungen)
    {
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().addAll(java.util.List.of(mahnungen));
        return Mahnfolge.naechsteStufe(rechnung, firmaMitAbstaenden(7, 7, 7), 100, HEUTE);
    }

    @Test
    void ungedruckteMahnungPerPostHaeltDieNaechsteStufeAn()
    {
        assertThat(folgeAuf(briefMahnung(HEUTE.minusDays(60), null))).isNull();
    }

    @Test
    void gedruckteMahnungPerPostZaehltAbDemDruckdatum()
    {
        assertThat(folgeAuf(briefMahnung(HEUTE.minusDays(60), HEUTE.minusDays(6)))).isNull();
        assertThat(folgeAuf(briefMahnung(HEUTE.minusDays(60), HEUTE.minusDays(7)))).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    @Test
    void gedrucktUndGemailtDerselbenStufe_spaetestesDatumZaehlt()
    {
        ProjektGeschaeftsdokument gemailt = mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(20));
        assertThat(folgeAuf(gemailt, briefMahnung(HEUTE.minusDays(60), HEUTE.minusDays(5)))).isNull();
        assertThat(folgeAuf(gemailt, briefMahnung(HEUTE.minusDays(60), HEUTE.minusDays(8))))
                .isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
        // Ein offener Brief hält an, auch wenn eine zweite Mahnung derselben Stufe schon raus ist.
        assertThat(folgeAuf(gemailt, briefMahnung(HEUTE.minusDays(60), null))).isNull();
    }

    @Test
    void vonHandGemailteMahnungPerPostGiltAlsZugestellt()
    {
        ProjektGeschaeftsdokument mahnung = briefMahnung(HEUTE.minusDays(60), null);
        mahnung.setEmailVersandDatum(HEUTE.minusDays(7));
        assertThat(folgeAuf(mahnung)).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }
}
