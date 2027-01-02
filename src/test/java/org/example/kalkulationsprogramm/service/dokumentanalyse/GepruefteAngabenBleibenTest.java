package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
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
 * Was ein Mensch geprüft und gespeichert hat, ändert kein späteres Auslesen: Die KI las 119 €, gespeichert wurden
 * 191 €. Positionen dürfen weiter gelesen werden.
 */
class GepruefteAngabenBleibenTest {

    private static final String KI_ANTWORT = """
            {"dokumentTyp":"GUTSCHRIFT","dokumentNummer":"RE-FALSCH","dokumentDatum":"2026-01-01",
             "betragNetto":100,"betragBrutto":119,"mwstSatz":0.19,"liefertermin":"2026-02-02",
             "bestellnummer":"BEST-KI","referenzNummer":"REF-KI","zahlungsziel":"2026-03-03",
             "zahlungsart":"KREDITKARTE","skontoTage":8,"skontoProzent":3,"nettoTage":14,"bereitsGezahlt":true,
             "aiConfidence":0.5,
             "artikelPositionen":[{"bezeichnung":"Flachstahl 30x5","menge":2,"mengeneinheit":"Stk"}]}
            """;

    @TempDir
    Path ablage;

    private DokumentAnalyseTestAufbau aufbau;

    @BeforeEach
    void baueAuf() {
        aufbau = new DokumentAnalyseTestAufbau(ablage);
    }

    @Test
    @DisplayName("KI liest 119 €, gespeichert sind 191 €: Es bleiben 191 €, auch leere Felder bleiben leer")
    void kiAendertGeprueftesNicht() throws Exception {
        LieferantDokument dokument = aufbau.belegMitPdf(1L, LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument geprueft = geprueft(dokument, "KI");
        aufbau.kiAntwortet(KI_ANTWORT);

        LieferantGeschaeftsdokument ergebnis = aufbau.reanalysiere(1L);

        assertThat(ergebnis).isSameAs(geprueft);
        pruefeUnveraendert(dokument, geprueft);
        verify(aufbau.positionen).ersetzePositionen(same(geprueft), same(LieferantDokumentTyp.RECHNUNG),
                argThat(gelesen -> gelesen != null && gelesen.size() == 1));
    }

    @Test
    @DisplayName("KI-Ausfall: Angaben und Positionen bleiben")
    void ohneKiBleibtAlles() throws Exception {
        LieferantDokument dokument = aufbau.belegMitPdf(1L, LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument geprueft = geprueft(dokument, "KI");
        aufbau.ohneKi();

        aufbau.reanalysiere(1L);

        pruefeUnveraendert(dokument, geprueft);
        verify(aufbau.positionen).ersetzePositionen(same(geprueft), same(LieferantDokumentTyp.RECHNUNG), same(null));
    }

    @Test
    @DisplayName("ZUGFeRD-Daten ändern Geprüftes nicht, die Positionen werden gelesen")
    void zugferdAendertGeprueftesNicht() throws Exception {
        LieferantDokument dokument = aufbau.belegMitPdf(1L, LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument geprueft = geprueft(dokument, "ZUGFERD");
        when(aufbau.zugferd.extract(any(), any())).thenReturn(zugferd());

        aufbau.reanalysiere(1L);

        pruefeUnveraendert(dokument, geprueft);
        verify(aufbau.positionen).ersetzePositionen(same(geprueft), same(LieferantDokumentTyp.RECHNUNG),
                argThat(gelesen -> gelesen != null && gelesen.size() == 1));
    }

    @Test
    @DisplayName("XML-Rechnung ändert Geprüftes nicht, auch nicht die Art „Sonstiges“")
    void xmlAendertGeprueftesNicht() throws Exception {
        LieferantDokument dokument = aufbau.beleg(1L, LieferantDokumentTyp.SONSTIG, "rechnung.xml");
        aufbau.datei("rechnung.xml", DokumentAnalyseTestAufbau.musterXml("xrechnung-cii.xml"));
        LieferantGeschaeftsdokument geprueft = geprueft(dokument, "XML");

        aufbau.reanalysiere(1L);

        pruefeUnveraendert(dokument, geprueft);
        assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.SONSTIG);
    }

    @Test
    @DisplayName("PDF und XML derselben Rechnung: Die neue Datei ändert den geprüften Beleg nicht")
    void partnerAendertGeprueftesNicht() throws Exception {
        LieferantDokument vorhandenes = aufbau.beleg(7L, LieferantDokumentTyp.RECHNUNG, "alt.pdf");
        LieferantGeschaeftsdokument geprueft = geprueft(vorhandenes, "KI");
        LieferantDokument neu = aufbau.belegMitPdf(8L, LieferantDokumentTyp.RECHNUNG);
        ZugferdDaten zugferd = zugferd();
        zugferd.setRechnungsnummer("RE-2026-0191");
        when(aufbau.zugferd.extract(any(), any())).thenReturn(zugferd);
        when(aufbau.geschaeftsdaten.findByLieferantIdAndDokumentNummer(1L, "RE-2026-0191"))
                .thenReturn(List.of(geprueft));

        LieferantGeschaeftsdokument ergebnis = aufbau.reanalysiere(8L);

        assertThat(ergebnis.getBetragBrutto()).isEqualByComparingTo("119");
        pruefeUnveraendert(vorhandenes, geprueft);
        verify(aufbau.geschaeftsdaten, never()).saveAndFlush(same(geprueft));
        assertThat(neu.getGeschaeftsdaten()).isSameAs(ergebnis);
    }

    @Test
    @DisplayName("Ein geprüfter Beleg übernimmt auch vom Partner gleicher Nummer nichts")
    void geprueftesUebernimmtNichtsVomPartner() throws Exception {
        LieferantDokument dokument = aufbau.belegMitPdf(1L, LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument geprueft = geprueft(dokument, "KI");
        LieferantGeschaeftsdokument ausXml = DokumentAnalyseTestAufbau.mitDaten(
                aufbau.beleg(9L, LieferantDokumentTyp.RECHNUNG, "partner.xml"), "RE-FALSCH", "XML");
        ausXml.setBetragBrutto(new BigDecimal("119"));
        when(aufbau.geschaeftsdaten.findByLieferantIdAndDokumentNummer(1L, "RE-FALSCH")).thenReturn(List.of(ausXml));
        aufbau.kiAntwortet(KI_ANTWORT.replace("GUTSCHRIFT", "RECHNUNG"));

        aufbau.reanalysiere(1L);

        pruefeUnveraendert(dokument, geprueft);
    }

    @Test
    @DisplayName("Das geprüfte Bankkonto bleibt; nur wo keins steht, darf das Auslesen eins finden")
    void bankverbindungBleibt() throws Exception {
        LieferantDokument dokument = aufbau.belegMitPdf(1L, LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument geprueft = geprueft(dokument, "KI");
        LieferantBankverbindung konto = new LieferantBankverbindung();
        geprueft.setBankverbindung(konto);
        aufbau.kiAntwortet(KI_ANTWORT, KI_ANTWORT);

        aufbau.reanalysiere(1L);
        verify(aufbau.bankverbindungen, never()).gleicheAb(any(), any(), any());
        assertThat(geprueft.getBankverbindung()).isSameAs(konto);

        geprueft.setBankverbindung(null);
        aufbau.reanalysiere(1L);
        verify(aufbau.bankverbindungen).gleicheAb(same(geprueft), same(dokument), any());
    }

    /** Ohne Zahlungsziel, Skonto, Bestell- und Referenznummer: Das hat der Mensch absichtlich leer gelassen. */
    private static LieferantGeschaeftsdokument geprueft(LieferantDokument dokument, String datenquelle) {
        LieferantGeschaeftsdokument daten = DokumentAnalyseTestAufbau.mitDaten(dokument, "RE-2026-0191", datenquelle);
        daten.setDokumentDatum(LocalDate.of(2026, 10, 1));
        daten.setBetragNetto(new BigDecimal("160.50"));
        daten.setBetragBrutto(new BigDecimal("191.00"));
        daten.setMwstSatz(new BigDecimal("0.19"));
        daten.setBezahlt(false);
        daten.setBereitsGezahlt(false);
        daten.alsVonHandGeprueftMarkieren();
        return daten;
    }

    private static void pruefeUnveraendert(LieferantDokument dokument, LieferantGeschaeftsdokument daten) {
        assertThat(dokument.getGeschaeftsdaten()).isSameAs(daten);
        assertThat(daten.getDokumentNummer()).isEqualTo("RE-2026-0191");
        assertThat(daten.getDokumentDatum()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(daten.getBetragNetto()).isEqualByComparingTo("160.50");
        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("191.00");
        assertThat(daten.getMwstSatz()).isEqualByComparingTo("0.19");
        assertThat(daten.getLiefertermin()).isNull();
        assertThat(daten.getBestellnummer()).isNull();
        assertThat(daten.getReferenzNummer()).isNull();
        assertThat(daten.getZahlungsziel()).isNull();
        assertThat(daten.getZahlungsart()).isNull();
        assertThat(daten.getSkontoTage()).isNull();
        assertThat(daten.getSkontoProzent()).isNull();
        assertThat(daten.getNettoTage()).isNull();
        assertThat(daten.getBezahlt()).isFalse();
        assertThat(daten.getBereitsGezahlt()).isFalse();
        assertThat(daten.getTatsaechlichGezahlt()).isNull();
        assertThat(daten.getManuellePruefungErforderlich()).isFalse();
    }

    private static ZugferdDaten zugferd() {
        ZugferdDaten daten = new ZugferdDaten();
        daten.setRechnungsnummer("RE-XML");
        daten.setRechnungsdatum(LocalDate.of(2026, 1, 1));
        daten.setBetrag(new BigDecimal("119.00"));
        daten.setBetragNetto(new BigDecimal("100.00"));
        daten.setMwstSatz(new BigDecimal("0.07"));
        daten.setFaelligkeitsdatum(LocalDate.of(2026, 3, 3));
        daten.setSkontoTage(8);
        daten.setSkontoProzent(new BigDecimal("3"));
        daten.setNettoTage(14);
        daten.setBestellnummer("BEST-XML");
        daten.setReferenzNummer("REF-XML");
        daten.setBereitsGezahlt(true);
        daten.setGeschaeftsdokumentart("Gutschrift");
        ZugferdArtikelPosition position = new ZugferdArtikelPosition();
        position.setBezeichnung("Flachstahl 30x5");
        position.setMenge(BigDecimal.ONE);
        daten.setArtikelPositionen(List.of(position));
        return daten;
    }
}
