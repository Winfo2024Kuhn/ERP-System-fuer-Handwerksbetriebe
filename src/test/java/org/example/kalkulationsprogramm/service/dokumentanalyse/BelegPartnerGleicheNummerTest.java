package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.service.AufteilungsUebernahme;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.junit.jupiter.api.Test;

/** Zwei Dateien zum selben Beleg (z. B. PDF und XML): Wer gibt wem welche Daten, was bleibt beim eigenen Dokument. */
class BelegPartnerGleicheNummerTest extends AnalyseMitKiAntwortBasis {

    @SuppressWarnings("unchecked")
    @Test
    @org.junit.jupiter.api.DisplayName("Duplikat: KI-Analyse ersetzt keine ZUGFeRD-Positionen")
    void kiErsetztKeineStrukturiertenPositionen() throws Exception {
        LieferantDokument dokument = musterDokument(607L);
        LieferantGeschaeftsdokument ausXml = new LieferantGeschaeftsdokument();
        ausXml.setId(700L);
        ausXml.setDokumentNummer("RE-2026-0903");
        ausXml.setDatenquelle("XML");
        when(lieferantGeschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(1L, "RE-2026-0903"))
                .thenReturn(List.of(ausXml));
        stelleKiAntwortBereit(dokument, """
                {"dokumentTyp":"RECHNUNG","dokumentNummer":"RE-2026-0903","betragNetto":10,"betragBrutto":11.9,
                 "confidence":0.9,"artikelPositionen":[{"bezeichnung":"Flachstahl","gesamtpreisNetto":10}]}""");

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(dokument);

        assertThat(result).isNotSameAs(ausXml);
        assertThat(result.getDokument()).isSameAs(dokument);
        verify(positionService, never())
                .ersetzePositionen(org.mockito.ArgumentMatchers.same(ausXml), any(), any());
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Neue Fassung einer AB überschreibt die alte nicht")
    void geaenderteAbUeberschreibtDieAlteNicht() throws Exception {
        LieferantDokument neu = musterDokument(609L);
        neu.setTyp(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        LieferantDokument alt = musterDokument(702L);
        alt.setTyp(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        LieferantGeschaeftsdokument alteDaten = new LieferantGeschaeftsdokument();
        alteDaten.setId(702L);
        alteDaten.setDokument(alt);
        alteDaten.setDokumentNummer("AB-1184");
        alteDaten.setBetragBrutto(new BigDecimal("1190.00"));
        when(lieferantGeschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(1L, "AB-1184"))
                .thenReturn(List.of(alteDaten));
        stelleKiAntwortBereit(neu, """
                {"dokumentTyp":"AUFTRAGSBESTAETIGUNG","dokumentNummer":"AB-1184","betragBrutto":1166.20,
                 "confidence":0.9,"artikelPositionen":[]}""");

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(neu);

        assertThat(result).isNotSameAs(alteDaten);
        assertThat(result.getBetragBrutto()).isEqualByComparingTo("1166.20");
        assertThat(alteDaten.getBetragBrutto()).isEqualByComparingTo("1190.00");
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Duplikat: Zeugnis mit Nummer eines Lieferscheins ueberschreibt dessen Daten nicht")
    void zeugnisMitNummerEinesLieferscheinsBleibtEigenstaendig() throws Exception {
        LieferantDokument zeugnis = musterDokument(608L);
        zeugnis.setTyp(LieferantDokumentTyp.WERKSTOFFZEUGNIS);
        LieferantDokument lieferschein = musterDokument(701L);
        lieferschein.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        LieferantGeschaeftsdokument lieferscheinDaten = new LieferantGeschaeftsdokument();
        lieferscheinDaten.setId(701L);
        lieferscheinDaten.setDokument(lieferschein);
        lieferscheinDaten.setDokumentNummer("4107891");
        when(lieferantGeschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(1L, "4107891"))
                .thenReturn(List.of(lieferscheinDaten));
        stelleKiAntwortBereit(zeugnis, """
                {"dokumentTyp":"WERKSTOFFZEUGNIS","dokumentNummer":"4107891","confidence":0.9,
                 "artikelPositionen":[{"bezeichnung":"Flachstahl","werkstoff":"S235JR","charge":"123456"}]}""");

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(zeugnis);

        assertThat(result).isNotSameAs(lieferscheinDaten);
        assertThat(zeugnis.getTyp()).isEqualTo(LieferantDokumentTyp.WERKSTOFFZEUGNIS);
        verify(positionService, org.mockito.Mockito.never())
                .ersetzePositionen(org.mockito.ArgumentMatchers.same(lieferscheinDaten), any(), any());
        verify(positionService).ersetzePositionen(org.mockito.ArgumentMatchers.same(result),
                org.mockito.ArgumentMatchers.eq(LieferantDokumentTyp.WERKSTOFFZEUGNIS), any());
    }

    @Test
    @org.junit.jupiter.api.DisplayName("bindeAnDokument: fehlende KI-Werte ueberschreiben vorhandene nicht, Pruefmarke folgt dem Ergebnis")
    void bindeAnDokumentBehaeltVorhandeneWerte() {
        LieferantDokument dokument = musterDokument(612L);
        LieferantGeschaeftsdokument vorhanden = vorhandeneDaten(dokument);
        vorhanden.setDokumentNummer("ALT-1");
        vorhanden.setBetragBrutto(new BigDecimal("50.00"));
        vorhanden.setManuellePruefungErforderlich(true);
        LieferantGeschaeftsdokument neu = new LieferantGeschaeftsdokument();
        neu.setDokumentNummer("NEU-1");
        neu.setAusgelesenePositionen(List.of());

        LieferantGeschaeftsdokument result = BelegPartnerAbgleich.bindeAnDokument(dokument, neu);

        assertThat(result).isSameAs(vorhanden);
        assertThat(result.getDokumentNummer()).isEqualTo("NEU-1");
        assertThat(result.getBetragBrutto()).isEqualByComparingTo("50.00");
        // Vollstaendig erkannt: die alte Pruefmarke entfaellt
        assertThat(result.getManuellePruefungErforderlich()).isFalse();
        assertThat(result.getAusgelesenePositionen()).isEmpty();
    }

    @Test
    @org.junit.jupiter.api.DisplayName("bindeAnDokument: Zahlungs-, Freigabe- und Pruefstand bleiben bei Reanalyse erhalten")
    void bindeAnDokumentBehaeltZahlungsUndFreigabestand() {
        LieferantDokument dokument = musterDokument(613L);
        LieferantGeschaeftsdokument vorhanden = vorhandeneDaten(dokument);
        vorhanden.setBereitsGezahlt(true);
        vorhanden.setBezahlt(true);
        vorhanden.setBezahltAm(LocalDate.of(2026, 3, 20));
        vorhanden.setTatsaechlichGezahlt(new BigDecimal("116.62"));
        vorhanden.setMitSkonto(true);
        vorhanden.setGenehmigt(true);
        vorhanden.setLagerbestellung(true);
        vorhanden.setVerifiziert(true);
        vorhanden.setAufteilungPruefenSeit(LocalDateTime.of(2026, 12, 31, 9, 0));
        LieferantGeschaeftsdokument neu = new LieferantGeschaeftsdokument();
        neu.setDokumentNummer("RE-2026-0613");

        BelegPartnerAbgleich.bindeAnDokument(dokument, neu);

        assertThat(vorhanden.getBereitsGezahlt()).isTrue();
        assertThat(vorhanden.getBezahlt()).isTrue();
        assertThat(vorhanden.getBezahltAm()).isEqualTo(LocalDate.of(2026, 3, 20));
        assertThat(vorhanden.getTatsaechlichGezahlt()).isEqualByComparingTo("116.62");
        assertThat(vorhanden.getMitSkonto()).isTrue();
        assertThat(vorhanden.getGenehmigt()).isTrue();
        assertThat(vorhanden.getLagerbestellung()).isTrue();
        assertThat(vorhanden.getVerifiziert()).isTrue();
        assertThat(vorhanden.getAufteilungPruefenSeit()).as("neu aufteilen").isNotNull();
    }

    @Test
    @org.junit.jupiter.api.DisplayName("bindeAnDokument: Haken von Hand raus, Neu-Analyse erkennt Zahlung -> Rechnung bleibt offen")
    void bindeAnDokumentAendertZahlstatusNicht() {
        LieferantDokument dokument = musterDokument(614L);
        LieferantGeschaeftsdokument vorhanden = vorhandeneDaten(dokument);
        vorhanden.setzeBezahltVonHand(false);
        LieferantGeschaeftsdokument neu = new LieferantGeschaeftsdokument();
        neu.setBereitsGezahlt(true);
        neu.setBezahlt(true);

        BelegPartnerAbgleich.bindeAnDokument(dokument, neu);

        assertThat(vorhanden.getBezahlt()).isFalse();
        assertThat(vorhanden.getBereitsGezahlt()).isFalse();
        assertThat(vorhanden.getBezahltAm()).isNull();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"AI_FAILED", "AI_PARSE_FAILED", "AI_ERROR"})
    @org.junit.jupiter.api.DisplayName("bindeAnDokument: fehlgeschlagene KI laesst den Bestand unveraendert")
    void bindeAnDokumentIgnoriertKiFehlschlag(String fehlerQuelle) {
        LieferantDokument dokument = musterDokument(615L);
        LieferantGeschaeftsdokument vorhanden = vorhandeneDaten(dokument);
        vorhanden.setDokumentNummer("RE-2026-0615");
        vorhanden.setDatenquelle("AI");
        vorhanden.setAiRawJson("{\"dokumentNummer\":\"RE-2026-0615\"}");
        LieferantGeschaeftsdokument neu = new LieferantGeschaeftsdokument();
        neu.setDatenquelle(fehlerQuelle);
        neu.setManuellePruefungErforderlich(true);
        neu.setAiRawJson("{kaputt");
        neu.setAusgelesenePositionen(List.of());

        LieferantGeschaeftsdokument result = BelegPartnerAbgleich.bindeAnDokument(dokument, neu);

        assertThat(result).isSameAs(vorhanden);
        assertThat(result.getDatenquelle()).isEqualTo("AI");
        assertThat(result.getManuellePruefungErforderlich()).isFalse();
        assertThat(result.getAiRawJson()).isEqualTo("{\"dokumentNummer\":\"RE-2026-0615\"}");
        assertThat(result.getAusgelesenePositionen()).isNull();
    }

    /** Geschaeftsdaten eines anderen Dokuments (z. B. XML zum PDF) mit derselben Belegnummer. */
    private LieferantGeschaeftsdokument partnerDaten(long id, String nummer, String datenquelle) {
        LieferantDokument partner = musterDokument(id);
        partner.setTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument daten = vorhandeneDaten(partner);
        daten.setId(id);
        daten.setDokumentNummer(nummer);
        daten.setDatenquelle(datenquelle);
        when(lieferantGeschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(1L, nummer))
                .thenReturn(List.of(daten));
        return daten;
    }

    @Test
    @org.junit.jupiter.api.DisplayName("PDF+XML-Paar: KI-Analyse behaelt eigene Geschaeftsdaten und uebernimmt die XML-Kopfdaten")
    void kiAnalyseMitXmlPartnerBehaeltEigeneGeschaeftsdaten() throws Exception {
        LieferantDokument pdf = musterDokument(617L);
        pdf.setTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument eigene = vorhandeneDaten(pdf);
        eigene.setId(617L);
        eigene.setBezahlt(true);
        LieferantGeschaeftsdokument ausXml = partnerDaten(717L, "RE-2026-0617", "XML");
        ausXml.setBetragBrutto(new BigDecimal("238.00"));
        ausXml.setDokumentDatum(LocalDate.of(2026, 9, 1));
        stelleKiAntwortBereit(pdf, """
                {"dokumentTyp":"RECHNUNG","dokumentNummer":"RE-2026-0617","betragBrutto":230.00,"confidence":0.9,
                 "artikelPositionen":[{"bezeichnung":"Flachstahl","gesamtpreisNetto":200}]}""");

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(pdf);

        assertThat(result).isSameAs(eigene);
        assertThat(pdf.getGeschaeftsdaten()).isSameAs(eigene);
        assertThat(eigene.getBetragBrutto()).isEqualByComparingTo("238.00");
        assertThat(eigene.getDokumentDatum()).isEqualTo(LocalDate.of(2026, 9, 1));
        assertThat(eigene.getBezahlt()).isTrue();
        assertThat(ausXml.getBetragBrutto()).isEqualByComparingTo("238.00");
        verify(lieferantGeschaeftsdokumentRepository, never()).saveAndFlush(org.mockito.ArgumentMatchers.same(ausXml));
        verify(positionService, never())
                .ersetzePositionen(org.mockito.ArgumentMatchers.same(ausXml), any(), any());
        verify(positionService).ersetzePositionen(org.mockito.ArgumentMatchers.same(eigene),
                org.mockito.ArgumentMatchers.eq(LieferantDokumentTyp.RECHNUNG),
                org.mockito.ArgumentMatchers.argThat(positionen -> positionen != null && positionen.size() == 1));
    }

    @Test
    @org.junit.jupiter.api.DisplayName("PDF+XML-Paar: ZUGFeRD-Analyse behaelt eigene Geschaeftsdaten und verbessert die des KI-Partners")
    void zugferdMitKiPartnerBehaeltEigeneGeschaeftsdaten() throws Exception {
        LieferantDokument pdf = musterDokument(618L);
        pdf.setTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument eigene = vorhandeneDaten(pdf);
        eigene.setId(618L);
        LieferantGeschaeftsdokument ausKi = partnerDaten(718L, "RE-2026-0618", "AI");
        ausKi.setBetragBrutto(new BigDecimal("100.00"));
        ausKi.setAiConfidence(0.6);
        ausKi.setBezahlt(true);
        stelleZugferdBereit(pdf, zugferdRechnung("RE-2026-0618", "Rechnung"));

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(pdf);

        assertThat(result).isSameAs(eigene);
        assertThat(pdf.getGeschaeftsdaten()).isSameAs(eigene);
        assertThat(eigene.getDatenquelle()).isEqualTo("ZUGFERD");
        assertThat(eigene.getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(ausKi.getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(ausKi.getAiConfidence()).isEqualTo(1.0);
        assertThat(ausKi.getBezahlt()).isTrue();
        var reihenfolge = org.mockito.Mockito.inOrder(lieferantGeschaeftsdokumentRepository);
        reihenfolge.verify(lieferantGeschaeftsdokumentRepository).saveAndFlush(org.mockito.ArgumentMatchers.same(eigene));
        reihenfolge.verify(lieferantGeschaeftsdokumentRepository).saveAndFlush(org.mockito.ArgumentMatchers.same(ausKi));
        verify(positionService).ersetzePositionen(org.mockito.ArgumentMatchers.same(eigene),
                org.mockito.ArgumentMatchers.eq(LieferantDokumentTyp.RECHNUNG),
                org.mockito.ArgumentMatchers.argThat(positionen -> positionen != null && positionen.size() == 1));
        verify(positionService).ersetzePositionen(org.mockito.ArgumentMatchers.same(ausKi),
                org.mockito.ArgumentMatchers.eq(LieferantDokumentTyp.RECHNUNG),
                org.mockito.ArgumentMatchers.argThat(positionen -> positionen != null && positionen.size() == 1));
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Freigegebene Rechnung mit gleicher Nummer: eine andere Datei aendert sie nicht")
    void zugferdAendertFreigegebenenPartnerNicht() throws Exception {
        LieferantDokument pdf = musterDokument(619L);
        pdf.setTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument eigene = vorhandeneDaten(pdf);
        eigene.setId(619L);
        LieferantGeschaeftsdokument freigegeben = partnerDaten(719L, "RE-2026-0619", "AI");
        freigegeben.setBetragBrutto(new BigDecimal("100.00"));
        freigegeben.setGenehmigt(true);
        org.mockito.Mockito.doAnswer(a -> {
            LieferantGeschaeftsdokument gd = a.getArgument(0);
            gd.setBankverbindung(new org.example.kalkulationsprogramm.domain.LieferantBankverbindung());
            return null;
        }).when(bankverbindungAbgleich).gleicheAb(org.mockito.ArgumentMatchers.same(eigene), any(), any());
        stelleZugferdBereit(pdf, zugferdRechnung("RE-2026-0619", "Rechnung"));

        ketteMitEchtemMapper.service().analysiereDokument(pdf);

        assertThat(eigene.getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(freigegeben.getBetragBrutto()).isEqualByComparingTo("100.00");
        assertThat(freigegeben.getBankverbindung()).isNull();
        verify(lieferantGeschaeftsdokumentRepository, never())
                .saveAndFlush(org.mockito.ArgumentMatchers.same(freigegeben));
    }

    @Test
    @org.junit.jupiter.api.DisplayName("PDF+XML-Paar: der KI-Partner zeigt auf die Bankverbindung aus der E-Rechnung")
    void zugferdGibtKiPartnerDieGeleseneBankverbindung() throws Exception {
        LieferantDokument pdf = musterDokument(620L);
        pdf.setTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument eigene = vorhandeneDaten(pdf);
        eigene.setId(620L);
        LieferantGeschaeftsdokument ausKi = partnerDaten(720L, "RE-2026-0620", "AI");
        var konto = new org.example.kalkulationsprogramm.domain.LieferantBankverbindung();
        konto.setId(33L);
        org.mockito.Mockito.doAnswer(a -> {
            LieferantGeschaeftsdokument gd = a.getArgument(0);
            gd.setBankverbindung(konto);
            return null;
        }).when(bankverbindungAbgleich).gleicheAb(org.mockito.ArgumentMatchers.same(eigene), any(), any());
        stelleZugferdBereit(pdf, zugferdRechnung("RE-2026-0620", "Rechnung"));

        ketteMitEchtemMapper.service().analysiereDokument(pdf);

        assertThat(eigene.getBankverbindung()).isSameAs(konto);
        assertThat(ausKi.getBankverbindung()).isSameAs(konto);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.NullSource
    @org.junit.jupiter.params.provider.EnumSource(value = LieferantDokumentTyp.class, names = "GUTSCHRIFT")
    @org.junit.jupiter.api.DisplayName("PDF+XML-Gutschrift: der KI-Partner bekommt die ZUGFeRD-Betraege als Minderung")
    void zugferdGutschriftGibtPartnerNegativeBetraege(LieferantDokumentTyp partnerTyp) throws Exception {
        LieferantDokument pdf = musterDokument(619L);
        LieferantGeschaeftsdokument ausKi = partnerDaten(719L, "GS-2026-0619", "AI");
        ausKi.getDokument().setTyp(partnerTyp);
        ausKi.setBetragBrutto(new BigDecimal("-100.00"));
        stelleZugferdBereit(pdf, zugferdRechnung("GS-2026-0619", "Gutschrift"));

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(pdf);

        assertThat(result.getBetragBrutto()).isEqualByComparingTo("-119.00");
        assertThat(ausKi.getBetragBrutto()).isEqualByComparingTo("-119.00");
    }

    @Test
    @org.junit.jupiter.api.DisplayName("PDF+XML-Paar: Positionen mit Projektaufteilung beim Partner bleiben erhalten")
    void zugferdErsetztAufgeteiltePartnerPositionenNicht() throws Exception {
        LieferantDokument pdf = musterDokument(620L);
        LieferantGeschaeftsdokument ausKi = partnerDaten(720L, "RE-2026-0620", "AI");
        var aufgeteilt = new org.example.kalkulationsprogramm.domain.LieferantDokumentPosition();
        aufgeteilt.setProjekt(new org.example.kalkulationsprogramm.domain.Projekt());
        when(positionService.findePositionen(720L)).thenReturn(List.of(aufgeteilt));
        stelleZugferdBereit(pdf, zugferdRechnung("RE-2026-0620", "Rechnung"));

        ketteMitEchtemMapper.service().analysiereDokument(pdf);

        assertThat(ausKi.getBetragBrutto()).isEqualByComparingTo("119.00");
        verify(positionService, never())
                .ersetzePositionen(org.mockito.ArgumentMatchers.same(ausKi), any(), any());
    }

    /** Die E-Rechnung nennt 119,00 brutto; gebucht ist am Partner der angegebene Betrag. */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"119.00, false", "100.00, true"})
    @org.junit.jupiter.api.DisplayName("PDF+XML-Paar: passt der neue Betrag nicht zur Aufteilung des Partners, wird das gemeldet")
    void zugferdMeldetAbweichendeAufteilungDesPartners(String gebucht, boolean hinweis) throws Exception {
        LieferantDokument pdf = musterDokument(622L);
        LieferantGeschaeftsdokument ausKi = partnerDaten(722L, "RE-2026-0622", "AI");
        var projekt = new org.example.kalkulationsprogramm.domain.Projekt();
        projekt.setId(1L);
        var position = new org.example.kalkulationsprogramm.domain.LieferantDokumentPosition();
        position.setId(1L);
        position.setGesamtpreisNetto(new BigDecimal("100.00"));
        position.setProjekt(projekt);
        var anteil = new org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil();
        anteil.setId(1L);
        anteil.setProjekt(projekt);
        anteil.setBerechneterBetrag(new BigDecimal(gebucht));
        var positionen = mock(org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository.class);
        when(positionen.findByGeschaeftsdokumentId(722L)).thenReturn(List.of(position));
        var anteile = mock(org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository.class);
        when(anteile.findByDokumentId(722L)).thenReturn(List.of(anteil));
        var echt = new LieferantDokumentPositionService(positionen, ereignis -> { }, new AufteilungsUebernahme(
                positionen, anteile, lieferantGeschaeftsdokumentRepository, java.time.Clock.systemDefaultZone()));
        when(positionService.findePositionen(722L)).thenReturn(List.of(position));
        org.mockito.Mockito.doAnswer(a -> {
            echt.pruefeAufteilung(a.getArgument(0));
            return null;
        }).when(positionService).pruefeAufteilung(any());
        stelleZugferdBereit(pdf, zugferdRechnung("RE-2026-0622", "Rechnung"));

        ketteMitEchtemMapper.service().analysiereDokument(pdf);

        assertThat(ausKi.getAufteilungPruefenSeit() != null).isEqualTo(hinweis);
        assertThat(position.getProjekt()).isSameAs(projekt);
        assertThat(anteil.getBerechneterBetrag()).isEqualByComparingTo(gebucht);
        verify(positionService, never()).ersetzePositionen(org.mockito.ArgumentMatchers.same(ausKi), any(), any());
    }

    @Test
    @org.junit.jupiter.api.DisplayName("PDF+XML-Paar: strukturierter Partner behaelt seine eigenen Positionen")
    void zugferdErsetztStrukturiertePartnerPositionenNicht() throws Exception {
        LieferantDokument pdf = musterDokument(621L);
        LieferantGeschaeftsdokument ausXml = partnerDaten(721L, "RE-2026-0621", "XML");
        stelleZugferdBereit(pdf, zugferdRechnung("RE-2026-0621", "Rechnung"));

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(pdf);

        assertThat(result).isNotSameAs(ausXml);
        verify(positionService, never())
                .ersetzePositionen(org.mockito.ArgumentMatchers.same(ausXml), any(), any());
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Duplikat: KI-Lieferschein ohne Typ uebernimmt keine Daten einer XML-Rechnung gleicher Nummer")
    void kiLieferscheinUebernimmtKeineRechnungsdaten() throws Exception {
        LieferantDokument lieferschein = musterDokument(622L);
        LieferantGeschaeftsdokument rechnung = partnerDaten(722L, "4711", "XML");
        rechnung.setBetragBrutto(new BigDecimal("238.00"));
        stelleKiAntwortBereit(lieferschein, """
                {"dokumentTyp":"LIEFERSCHEIN","dokumentNummer":"4711","confidence":0.9}""");

        LieferantGeschaeftsdokument result = ketteMitEchtemMapper.service().analysiereDokument(lieferschein);

        assertThat(lieferschein.getTyp()).isEqualTo(LieferantDokumentTyp.LIEFERSCHEIN);
        assertThat(result.getBetragBrutto()).isNull();
    }

    private ZugferdDaten zugferdRechnung(String nummer, String art) {
        ZugferdDaten zugferd = new ZugferdDaten();
        zugferd.setRechnungsnummer(nummer);
        zugferd.setBetrag(new BigDecimal("119.00"));
        zugferd.setGeschaeftsdokumentart(art);
        zugferd.setArtikelPositionen(List.of(new org.example.kalkulationsprogramm.dto.Zugferd.ZugferdArtikelPosition(
                "A-1", "Flachstahl", BigDecimal.ONE, "Stk", new BigDecimal("100.00"), null,
                new BigDecimal("100.00"))));
        return zugferd;
    }

    /** Wie {@link #stelleKiAntwortBereit}, nur mit ZUGFeRD-Treffer statt KI-Aufruf. */
    private void stelleZugferdBereit(LieferantDokument dokument, ZugferdDaten zugferd) {
        when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(zugferd);
        when(dokumentRepository.findById(dokument.getId())).thenReturn(Optional.of(dokument));
        when(dokumentRepository.saveAndFlush(any(LieferantDokument.class))).thenAnswer(inv -> inv.getArgument(0));
        when(lieferantGeschaeftsdokumentRepository.saveAndFlush(any(LieferantGeschaeftsdokument.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @org.junit.jupiter.api.DisplayName("Duplikat: gleicher Typ oder offener Typ darf zusammengefuehrt werden")
    void gleicherBelegTyp() {
        LieferantDokument rechnung = musterDokument(609L);
        rechnung.setTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantDokument andereRechnung = musterDokument(702L);
        andereRechnung.setTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantDokument lieferschein = musterDokument(703L);
        lieferschein.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        LieferantGeschaeftsdokument gleich = new LieferantGeschaeftsdokument();
        gleich.setDokument(andereRechnung);
        LieferantGeschaeftsdokument anders = new LieferantGeschaeftsdokument();
        anders.setDokument(lieferschein);
        LieferantGeschaeftsdokument ohneDokument = new LieferantGeschaeftsdokument();

        assertThat(BelegPartnerAbgleich.gleicherBelegTyp(rechnung.getTyp(), gleich)).isTrue();
        assertThat(BelegPartnerAbgleich.gleicherBelegTyp(rechnung.getTyp(), anders)).isFalse();
        assertThat(BelegPartnerAbgleich.gleicherBelegTyp(rechnung.getTyp(), ohneDokument)).isTrue();
        rechnung.setTyp(LieferantDokumentTyp.SONSTIG);
        assertThat(BelegPartnerAbgleich.gleicherBelegTyp(rechnung.getTyp(), anders)).isTrue();
        rechnung.setTyp(null);
        assertThat(BelegPartnerAbgleich.gleicherBelegTyp(rechnung.getTyp(), anders)).isTrue();
    }
}
