package org.example.kalkulationsprogramm.service.mahnwesen;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.junit.jupiter.api.Test;

/** Die nächste Mahnstufe folgt erst, wenn die Frist auf der vorigen abgelaufen ist ({@link Mahnfolge}). */
class MahnfolgeTest
{
    /** Fixes "heute" fuer deterministische Tests (Dummy-Datum, keine Echtdaten). */
    private static final LocalDate HEUTE = LocalDate.of(2026, 6, 11);

    private static Firmeninformation firmaMitFristen(int bisZe, int fristZe, int fristM1)
    {
        Firmeninformation firma = new Firmeninformation();
        firma.setMahnverfahrenAktiv(true);
        firma.setTageBisZahlungserinnerung(bisZe);
        firma.setTageBisErsteMahnung(fristZe);
        firma.setTageBisZweiteMahnung(fristM1);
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
        Firmeninformation firma = firmaMitFristen(7, 7, 7);

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                offeneRechnung(), firma, 7, HEUTE);

        assertThat(stufe).isEqualTo(Mahnstufe.ZAHLUNGSERINNERUNG);
    }

    @Test
    void keineZahlungserinnerungVorDerSchwelle()
    {
        Firmeninformation firma = firmaMitFristen(7, 7, 7);

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                offeneRechnung(), firma, 6, HEUTE);

        assertThat(stufe).isNull();
    }

    @Test
    void ersteMahnungAmTagNachAblaufDerFristAufDerZahlungserinnerung()
    {
        Firmeninformation firma = firmaMitFristen(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(8)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 14, HEUTE);

        assertThat(stufe).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    @Test
    void keineErsteMahnungAmLetztenTagDerFrist()
    {
        Firmeninformation firma = firmaMitFristen(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        // Rechnung ist schon 100 Tage ueberfaellig — frueher haette das die
        // 1. Mahnung sofort am Folgetag der Zahlungserinnerung ausgeloest.
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(7)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 100, HEUTE);

        assertThat(stufe).isNull();
    }

    @Test
    void fallbackAufRechnungsdatumWennVersandDatumFehlt()
    {
        Firmeninformation firma = firmaMitFristen(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        ProjektGeschaeftsdokument zahlungserinnerung = mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, null);
        zahlungserinnerung.setRechnungsdatum(HEUTE.minusDays(8));
        rechnung.getMahnungen().add(zahlungserinnerung);

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 14, HEUTE);

        assertThat(stufe).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    @Test
    void fallbackAufUploadDatumWennAuchRechnungsdatumFehlt()
    {
        Firmeninformation firma = firmaMitFristen(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        ProjektGeschaeftsdokument zahlungserinnerung = mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, null);
        zahlungserinnerung.setUploadDatum(HEUTE.minusDays(8));
        rechnung.getMahnungen().add(zahlungserinnerung);

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 14, HEUTE);

        assertThat(stufe).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    @Test
    void mahnungGanzOhneDatenEskaliertNichtAmSelbenTag()
    {
        Firmeninformation firma = firmaMitFristen(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        // Weder Versand- noch Rechnungs- noch Upload-Datum → Stufe gilt als
        // heute versendet, die Frist kann am selben Tag nicht abgelaufen sein.
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, null));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 50, HEUTE);

        assertThat(stufe).isNull();
    }

    @Test
    void zweiteMahnungAmTagNachAblaufDerFristAufDerErstenMahnung()
    {
        Firmeninformation firma = firmaMitFristen(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(20)));
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ERSTE_MAHNUNG, HEUTE.minusDays(8)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 30, HEUTE);

        assertThat(stufe).isEqualTo(Mahnstufe.ZWEITE_MAHNUNG);
    }

    @Test
    void keineZweiteMahnungAmLetztenTagDerFrist()
    {
        Firmeninformation firma = firmaMitFristen(7, 7, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(20)));
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ERSTE_MAHNUNG, HEUTE.minusDays(7)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 30, HEUTE);

        assertThat(stufe).isNull();
    }

    @Test
    void fristNullGiltAlsEinTag()
    {
        // Frist 0 gilt als 1 Tag; der Tag, an dem sie endet, gehört noch dem Kunden.
        Firmeninformation firma = firmaMitFristen(7, 0, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(1)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 7, HEUTE);

        assertThat(stufe).isNull();
    }

    @Test
    void fristNullEskaliertFruehestensNachEinemGanzenTag()
    {
        Firmeninformation firma = firmaMitFristen(7, 0, 7);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(2)));

        Mahnstufe stufe = Mahnfolge.naechsteStufe(
                rechnung, firma, 8, HEUTE);

        assertThat(stufe).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    @Test
    void beiMehrerenDokumentenDerselbenStufeZaehltDasSpaetesteDatum()
    {
        // Manuelle + automatische Zahlungserinnerung koexistieren; die
        // Listen-Reihenfolge aus der DB ist zufaellig. Konservativ zaehlt
        // das spaetere Datum — die Frist (7 Tage) laeuft hier erst 5 Tage.
        Firmeninformation firma = firmaMitFristen(7, 7, 7);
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
        Firmeninformation firma = firmaMitFristen(7, 7, 7);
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
        return Mahnfolge.naechsteStufe(rechnung, firmaMitFristen(7, 7, 7), 100, HEUTE);
    }

    @Test
    void ungedruckteMahnungPerPostHaeltDieNaechsteStufeAn()
    {
        assertThat(folgeAuf(briefMahnung(HEUTE.minusDays(60), null))).isNull();
    }

    @Test
    void gedruckteMahnungPerPostZaehltAbDemDruckdatum()
    {
        assertThat(folgeAuf(briefMahnung(HEUTE.minusDays(60), HEUTE.minusDays(7)))).isNull();
        assertThat(folgeAuf(briefMahnung(HEUTE.minusDays(60), HEUTE.minusDays(8)))).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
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
        mahnung.setEmailVersandDatum(HEUTE.minusDays(8));
        assertThat(folgeAuf(mahnung)).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    /** Beispiel aus dem Betrieb: angelegt 29.12., gedruckt 2.1. mit Frist bis 8.1., also frühestens am 9.1. weiter. */
    @Test
    void briefMitFristBis8JanuarWirdFruehestensAm9JanuarGemahnt()
    {
        ProjektGeschaeftsdokument brief = briefMahnung(LocalDate.of(2027, 1, 2), LocalDate.of(2027, 1, 2));
        brief.setFaelligkeitsdatum(LocalDate.of(2027, 1, 8));
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.getMahnungen().add(brief);
        Firmeninformation firma = firmaMitFristen(7, 6, 7);

        assertThat(Mahnfolge.naechsteStufe(rechnung, firma, 30, LocalDate.of(2027, 1, 8))).isNull();
        assertThat(Mahnfolge.naechsteStufe(rechnung, firma, 31, LocalDate.of(2027, 1, 9)))
                .isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    /** Die Frist wurde inzwischen verkürzt: Es gilt, was dem Kunden geschrieben wurde. */
    @Test
    void schriftlichGenannteFristWirdNieUeberholt()
    {
        ProjektGeschaeftsdokument mahnung = mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(20));
        mahnung.setFaelligkeitsdatum(HEUTE);
        assertThat(folgeAuf(mahnung)).isNull();

        mahnung.setFaelligkeitsdatum(HEUTE.minusDays(1));
        assertThat(folgeAuf(mahnung)).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    /** Auf dem Schreiben stand eine kürzere Frist als eingestellt: Es gilt die spätere. */
    @Test
    void eingestellteFristZaehltWennSieSpaeterEndet()
    {
        ProjektGeschaeftsdokument mahnung = mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(7));
        mahnung.setFaelligkeitsdatum(HEUTE.minusDays(5));
        assertThat(folgeAuf(mahnung)).isNull();

        mahnung.setEmailVersandDatum(HEUTE.minusDays(8));
        assertThat(folgeAuf(mahnung)).isEqualTo(Mahnstufe.ERSTE_MAHNUNG);
    }

    /** Je Schreiben zählt das spätere Datum, über alle Schreiben der Stufe das späteste. */
    @Test
    void spaetesteFristAllerSchreibenDerStufeZaehlt()
    {
        ProjektGeschaeftsdokument langeFrist = mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(30));
        langeFrist.setFaelligkeitsdatum(HEUTE.plusDays(3));
        ProjektGeschaeftsdokument spaeterVerschickt = mahnDokument(Mahnstufe.ZAHLUNGSERINNERUNG, HEUTE.minusDays(10));
        assertThat(folgeAuf(langeFrist, spaeterVerschickt)).isNull();
    }
}
