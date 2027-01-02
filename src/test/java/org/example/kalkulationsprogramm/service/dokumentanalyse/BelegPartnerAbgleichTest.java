package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentAnalyseTestAufbau.mitDaten;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdArtikelPosition;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Derselbe Beleg liegt zweimal vor (PDF und XML): Was ein Beleg beim Auslesen vom anderen übernimmt.
 * Freigegebene Partner, aufgeteilte Positionen und die Bankverbindung prüft {@code BelegPartnerGleicheNummerTest}.
 */
class BelegPartnerAbgleichTest {

    private static final String NUMMER = "RE-2026-0001";

    @TempDir
    Path ablage;

    private DokumentAnalyseTestAufbau analyse;

    @BeforeEach
    void setUp() {
        analyse = new DokumentAnalyseTestAufbau(ablage);
    }

    private LieferantGeschaeftsdokument partner(long id, LieferantDokumentTyp typ, String nummer, String quelle) {
        return mitDaten(analyse.beleg(id, typ, "partner-" + id + ".pdf"), nummer, quelle);
    }

    private void gleicheNummerHaben(String nummer, LieferantGeschaeftsdokument... daten) {
        when(analyse.geschaeftsdaten.findByLieferantIdAndDokumentNummer(1L, nummer)).thenReturn(List.of(daten));
    }

    private void kiLiest(String art, String nummer, String weitere) {
        analyse.kiAntwortet("{\"dokumentTyp\":\"%s\",\"dokumentNummer\":\"%s\"%s}".formatted(art, nummer, weitere));
    }

    private ZugferdDaten zugferdLiest(String art, String nummer) {
        ZugferdDaten daten = new ZugferdDaten();
        daten.setRechnungsnummer(nummer);
        daten.setBetrag(new BigDecimal("119.00"));
        daten.setGeschaeftsdokumentart(art);
        daten.setArtikelPositionen(List.of(new ZugferdArtikelPosition("A-1", "Flachstahl", BigDecimal.ONE, "Stk",
                new BigDecimal("100.00"), null, new BigDecimal("100.00"))));
        when(analyse.zugferd.extract(any(), any())).thenReturn(daten);
        return daten;
    }

    @Test
    @DisplayName("E-Rechnung verbessert den KI-Partner: nur sechs Kopfdaten, und nur wenn sie einen Wert hat")
    void eRechnungVerbessertKiPartner() throws Exception {
        LieferantGeschaeftsdokument partner = partner(100L, LieferantDokumentTyp.RECHNUNG, NUMMER, null);
        partner.setDokumentDatum(LocalDate.of(2026, 1, 1));
        partner.setReferenzNummer("AB-ALT");
        partner.setNettoTage(14);
        gleicheNummerHaben(NUMMER, partner);
        ZugferdDaten zugferd = zugferdLiest("Rechnung", NUMMER);
        zugferd.setBetragNetto(new BigDecimal("100.00"));
        zugferd.setFaelligkeitsdatum(LocalDate.of(2026, 4, 4));
        zugferd.setBestellnummer("B-1");
        zugferd.setMwstSatz(new BigDecimal("0.19"));
        zugferd.setNettoTage(30);

        analyse.analysiere(analyse.belegMitPdf(30L, LieferantDokumentTyp.RECHNUNG));

        assertThat(partner.getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(partner.getBetragNetto()).isEqualByComparingTo("100.00");
        assertThat(partner.getZahlungsziel()).isEqualTo(LocalDate.of(2026, 4, 4));
        assertThat(partner.getBestellnummer()).isEqualTo("B-1");
        // Ohne Wert in der E-Rechnung bleibt, was da war
        assertThat(partner.getDokumentDatum()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(partner.getReferenzNummer()).isEqualTo("AB-ALT");
        // Nicht Teil des Abgleichs
        assertThat(partner.getMwstSatz()).isNull();
        assertThat(partner.getNettoTage()).isEqualTo(14);
        assertThat(partner.getDatenquelle()).isNull();
        assertThat(partner.getAiConfidence()).as("bisher keine Angabe").isEqualTo(1.0);
        verify(analyse.geschaeftsdaten).saveAndFlush(same(partner));
        verify(analyse.positionen).ersetzePositionen(same(partner), eq(LieferantDokumentTyp.RECHNUNG), anyList());
    }

    @Test
    @DisplayName("Partner noch ohne Belegart: Kopfdaten ja, Positionen nein")
    void partnerOhneBelegart() throws Exception {
        LieferantGeschaeftsdokument partner = partner(100L, null, NUMMER, null);
        gleicheNummerHaben(NUMMER, partner);
        zugferdLiest("Rechnung", NUMMER);

        analyse.analysiere(analyse.belegMitPdf(31L, null));

        assertThat(partner.getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(partner.getDokument().getTyp()).isNull();
        verify(analyse.positionen, never()).ersetzePositionen(same(partner), any(), any());
    }

    @Test
    @DisplayName("Beleg unter „Sonstiges“ gilt nicht als Partner einer Rechnung mit gleicher Nummer")
    void sonstigesIstKeinPartner() throws Exception {
        LieferantGeschaeftsdokument sonstiges = partner(100L, LieferantDokumentTyp.SONSTIG, NUMMER, null);
        gleicheNummerHaben(NUMMER, sonstiges);
        zugferdLiest("Rechnung", NUMMER);

        assertThat(analyse.analysiere(analyse.belegMitPdf(38L, null))).isNotNull();

        assertThat(sonstiges.getBetragBrutto()).isNull();
        verify(analyse.geschaeftsdaten, never()).saveAndFlush(same(sonstiges));
    }

    @Test
    @DisplayName("KI übernimmt alle sechs Kopfdaten vom E-Rechnungs-Partner, Lücken dort bleiben beim eigenen Wert")
    void kiUebernimmtVomERechnungsPartner() throws Exception {
        LieferantGeschaeftsdokument partner = partner(100L, LieferantDokumentTyp.RECHNUNG, NUMMER, "ZUGFERD");
        partner.setBetragNetto(new BigDecimal("100.00"));
        partner.setBetragBrutto(new BigDecimal("119.00"));
        partner.setDokumentDatum(LocalDate.of(2026, 3, 5));
        partner.setZahlungsziel(LocalDate.of(2026, 4, 4));
        partner.setBestellnummer("B-1");
        gleicheNummerHaben(NUMMER, partner);
        kiLiest("RECHNUNG", NUMMER, ",\"betragBrutto\":110,\"bestellnummer\":\"B-9\",\"referenzNummer\":\"AB-9\"");

        LieferantGeschaeftsdokument daten = analyse.analysiere(analyse.belegMitPdf(32L, null));

        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(daten.getBetragNetto()).isEqualByComparingTo("100.00");
        assertThat(daten.getDokumentDatum()).isEqualTo(LocalDate.of(2026, 3, 5));
        assertThat(daten.getZahlungsziel()).isEqualTo(LocalDate.of(2026, 4, 4));
        assertThat(daten.getBestellnummer()).isEqualTo("B-1");
        assertThat(daten.getReferenzNummer()).isEqualTo("AB-9");
        assertThat(daten.getDatenquelle()).as("bleibt ein KI-Ergebnis").isNull();
        verify(analyse.geschaeftsdaten, never()).saveAndFlush(same(partner));
    }

    @Test
    @DisplayName("Auch von einer freigegebenen E-Rechnung wird gelesen, sie selbst bleibt unberührt")
    void kiUebernimmtVonFreigegebenerERechnung() throws Exception {
        LieferantGeschaeftsdokument partner = partner(100L, LieferantDokumentTyp.RECHNUNG, NUMMER, "XML");
        partner.setBetragBrutto(new BigDecimal("119.00"));
        partner.setGenehmigt(true);
        gleicheNummerHaben(NUMMER, partner);
        kiLiest("RECHNUNG", NUMMER, ",\"betragBrutto\":110");

        LieferantGeschaeftsdokument daten = analyse.analysiere(analyse.belegMitPdf(33L, null));

        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(daten.getGenehmigt()).isFalse();
        verify(analyse.geschaeftsdaten, never()).saveAndFlush(same(partner));
    }

    @Test
    @DisplayName("Zweimal KI: keiner übernimmt etwas vom anderen")
    void zweimalKi() throws Exception {
        LieferantGeschaeftsdokument partner = partner(100L, LieferantDokumentTyp.RECHNUNG, NUMMER, null);
        partner.setBetragBrutto(new BigDecimal("119.00"));
        gleicheNummerHaben(NUMMER, partner);
        kiLiest("RECHNUNG", NUMMER, ",\"betragBrutto\":110");

        LieferantGeschaeftsdokument daten = analyse.analysiere(analyse.belegMitPdf(34L, null));

        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("110");
        assertThat(partner.getBetragBrutto()).isEqualByComparingTo("119.00");
    }

    @Test
    @DisplayName("Mehrere Belege mit gleicher Nummer: Partner ist der älteste, nie der Beleg selbst")
    void aeltesterPartner() throws Exception {
        LieferantDokument beleg = analyse.belegMitPdf(35L, LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument eigene = mitDaten(beleg, NUMMER, null);
        LieferantGeschaeftsdokument juenger = partner(120L, LieferantDokumentTyp.RECHNUNG, NUMMER, null);
        LieferantGeschaeftsdokument aelter = partner(110L, LieferantDokumentTyp.RECHNUNG, NUMMER, null);
        gleicheNummerHaben(NUMMER, juenger, eigene, aelter);
        zugferdLiest("Rechnung", NUMMER);

        analyse.analysiere(beleg);

        assertThat(aelter.getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(juenger.getBetragBrutto()).isNull();
        verify(analyse.geschaeftsdaten).saveAndFlush(same(eigene));
        verify(analyse.geschaeftsdaten).saveAndFlush(same(aelter));
    }

    @Test
    @DisplayName("Andere Fassung einer Auftragsbestätigung mit gleicher Nummer bleibt auch bei einer E-Rechnung unberührt")
    void andereFassung() throws Exception {
        LieferantGeschaeftsdokument alt =
                partner(100L, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1184", null);
        alt.setBetragBrutto(new BigDecimal("150.00"));
        gleicheNummerHaben("AB-1184", alt);
        zugferdLiest("Auftragsbestätigung", "AB-1184");

        LieferantGeschaeftsdokument daten =
                analyse.analysiere(analyse.belegMitPdf(36L, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG));

        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(alt.getBetragBrutto()).isEqualByComparingTo("150.00");
        verify(analyse.geschaeftsdaten, never()).saveAndFlush(same(alt));
    }

    @Test
    @DisplayName("Ohne Belegnummer wird kein Partner gesucht")
    void ohneNummer() throws Exception {
        analyse.kiAntwortet("{\"dokumentTyp\":\"RECHNUNG\",\"betragBrutto\":110}");

        assertThat(analyse.analysiere(analyse.belegMitPdf(37L, null))).isNotNull();

        verify(analyse.geschaeftsdaten, never()).findByLieferantIdAndDokumentNummer(any(), anyString());
    }
}
