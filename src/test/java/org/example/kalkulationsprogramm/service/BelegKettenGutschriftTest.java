package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.beleg.BelegKettenNachlauf;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** Gescannte Gutschriften mindern die Kosten, wie die aus einer E-Mail: Am Dokument stehen die Beträge mit Minus. */
class BelegKettenGutschriftTest extends BelegKettenTestBasis {

    @Autowired private BelegKettenNachlauf nachlauf;

    /** Auf dem Papier steht die Gutschrift mal mit, mal ohne Minus. */
    @ParameterizedTest
    @ValueSource(strings = { "", "-" })
    void gutschriftStehtMitMinusAmDokument_undMindertDieKosten(String vorzeichen) {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long werkstatt = kostenstelle("Werkstatt");
        Long belegId = rechnungsBeleg(b -> {
            b.setStatus(BelegStatus.VALIDIERT);
            b.setDokumentTyp(LieferantDokumentTyp.GUTSCHRIFT);
            b.setBetragNetto(new BigDecimal(vorzeichen + "100.00"));
            b.setBetragBrutto(new BigDecimal(vorzeichen + "119.00"));
            b.setZahlungsart("Bar");
        });
        tx.executeWithoutResult(s -> {
            var b = belegRepository.findById(belegId).orElseThrow();
            em.persist(anteil(b, fuhrpark, 60, null, 1));
            em.persist(anteil(b, werkstatt, null, vorzeichen + "25.00", 1));
        });

        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));

        var daten = datenZu(belegId);
        assertThat(daten.getBetragNetto()).isEqualByComparingTo("-100.00");
        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("-119.00");
        assertThat(daten.getTatsaechlichGezahlt()).isNull();
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("-60.00");
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("-25.00");
    }

    @Test
    void direkteKostenstelleMitRest_mindertDieKosten() {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long werkstatt = kostenstelle("Werkstatt");
        Long belegId = rechnungsBeleg(b -> {
            b.setStatus(BelegStatus.VALIDIERT);
            b.setDokumentTyp(LieferantDokumentTyp.GUTSCHRIFT);
            b.setBetragNetto(new BigDecimal("-100.00"));
            b.setBetragBrutto(new BigDecimal("-119.00"));
            b.setKostenstelle(em.find(Kostenstelle.class, werkstatt));
        });
        tx.executeWithoutResult(s -> em.persist(
                anteil(belegRepository.findById(belegId).orElseThrow(), fuhrpark, 60, null, 1)));

        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("-60.00");
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("-40.00");
    }

    @Test
    void betragskorrekturBleibtMinus_undAnteileRechnenMit() {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long belegId = inDerKette("GUTSCHRIFT", null);
        ordneDokumentZu(datenZu(belegId).getId(), fuhrpark, 50, null);

        aendern(belegId, r -> {
            r.setBetragNetto(new BigDecimal("200.00"));
            r.setBetragBrutto(new BigDecimal("238.00"));
        });

        assertThat(datenZu(belegId).getBetragBrutto()).isEqualByComparingTo("-238.00");
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("-100.00");
    }

    @Test
    void artwechselInBeideRichtungenDrehtDasVorzeichen() {
        Long belegId = inDerKette("RECHNUNG", null);

        assertThat(aendern(belegId, r -> r.setDokumentTyp("GUTSCHRIFT")).getUebernahme()).isEqualTo("OFFENE_POSTEN");
        assertThat(datenZu(belegId).getBetragNetto()).isEqualByComparingTo("-100.00");
        assertThat(datenZu(belegId).getBetragBrutto()).isEqualByComparingTo("-119.00");

        aendern(belegId, r -> r.setDokumentTyp("RECHNUNG"));
        assertThat(datenZu(belegId).getBetragNetto()).isEqualByComparingTo("100.00");
        assertThat(datenZu(belegId).getBetragBrutto()).isEqualByComparingTo("119.00");
    }

    /** Bezahlt und geprüft: Die Art läuft trotzdem mit, also auch das Vorzeichen. Abweichend ist danach nichts. */
    @Test
    void artwechselAnBezahlterRechnung_drehtDasVorzeichen_undIstKeineAbweichung() {
        Long belegId = inDerKette("RECHNUNG", "Bar");

        var antwort = aendern(belegId, r -> r.setDokumentTyp("GUTSCHRIFT"));

        assertThat(antwort.getUebernahme()).isEqualTo("BESTELLUNGEN");
        assertThat(datenZu(belegId).getBetragBrutto()).isEqualByComparingTo("-119.00");
        assertThat(datenZu(belegId).getTatsaechlichGezahlt()).isNull();

        aendern(belegId, r -> r.setDokumentTyp("RECHNUNG"));
        assertThat(datenZu(belegId).getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(datenZu(belegId).getTatsaechlichGezahlt()).isEqualByComparingTo("119.00");
    }

    /** Ein am Dokument von Hand korrigierter Betrag bleibt beim Wechsel der Art, nur das Vorzeichen dreht sich. */
    @ParameterizedTest
    @ValueSource(strings = { "", "Bar" })
    void artwechsel_behaeltDenVonHandKorrigiertenBetrag(String zahlungsart) {
        Long belegId = inDerKette("RECHNUNG", zahlungsart);
        tx.executeWithoutResult(s -> {
            var daten = dokumentRepository.findByBelegId(belegId).orElseThrow().getGeschaeftsdaten();
            daten.setBetragNetto(new BigDecimal("126.05"));
            daten.setBetragBrutto(new BigDecimal("150.00"));
        });

        var gutschrift = aendern(belegId, r -> r.setDokumentTyp("GUTSCHRIFT"));
        assertThat(gutschrift.getUebernahme()).isNotEqualTo("UNVERAENDERT");
        assertThat(datenZu(belegId).getBetragNetto()).isEqualByComparingTo("-126.05");
        assertThat(datenZu(belegId).getBetragBrutto()).isEqualByComparingTo("-150.00");

        aendern(belegId, r -> r.setDokumentTyp("RECHNUNG"));
        assertThat(datenZu(belegId).getBetragNetto()).isEqualByComparingTo("126.05");
        assertThat(datenZu(belegId).getBetragBrutto()).isEqualByComparingTo("150.00");
    }

    /** Art und Betrag zusammen geändert: Dann gilt der neue Betrag vom Beleg. */
    @Test
    void artwechselMitNeuemBetrag_uebernimmtDenNeuenBetrag() {
        Long belegId = inDerKette("RECHNUNG", null);

        aendern(belegId, r -> {
            r.setDokumentTyp("GUTSCHRIFT");
            r.setBetragBrutto(new BigDecimal("238.00"));
        });

        assertThat(datenZu(belegId).getBetragBrutto()).isEqualByComparingTo("-238.00");
    }

    /** Ohne Wechsel der Art ist ein falsches Minus eine echte Korrektur. */
    @Test
    void falschesMinusAnDerRechnungKorrigiert_wirdUebernommen() {
        Long belegId = inDerKette("RECHNUNG", null);
        aendern(belegId, r -> r.setBetragBrutto(new BigDecimal("-119.00")));

        aendern(belegId, r -> r.setBetragBrutto(new BigDecimal("119.00")));

        assertThat(datenZu(belegId).getBetragBrutto()).isEqualByComparingTo("119.00");
    }

    /** Alte Gutschriften mit Plus schreibt niemand um, solange der Betrag nicht geändert wird. */
    @Test
    void alteGutschriftMitPlus_bleibtBeimSpeichernOhneBetragsaenderungStehen() {
        Long belegId = inDerKette("GUTSCHRIFT", null);
        tx.executeWithoutResult(s -> {
            var daten = dokumentRepository.findByBelegId(belegId).orElseThrow().getGeschaeftsdaten();
            daten.setBetragNetto(new BigDecimal("100.00"));
            daten.setBetragBrutto(new BigDecimal("119.00"));
        });

        aendern(belegId, r -> r.setBelegNummer("GU-2"));

        assertThat(datenZu(belegId).getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(datenZu(belegId).getDokumentNummer()).isEqualTo("GU-2");
    }

    @Test
    void nachlauf_gutschriftMitMinus() {
        Long lieferantId = lieferant("Muster GmbH");
        Long belegId = rechnungsBeleg(b -> {
            b.setStatus(BelegStatus.VALIDIERT);
            b.setDokumentTyp(LieferantDokumentTyp.GUTSCHRIFT);
            b.setKiAnalyseStatus(BelegKiAnalyseStatus.DONE);
            b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
        });

        nachlauf.laufe(nachlauf.hoechsteBelegId());

        assertThat(datenZu(belegId).getBetragBrutto()).isEqualByComparingTo("-119.00");
    }

    private Long inDerKette(String art, String zahlungsart) {
        Long belegId = rechnungsBeleg(b -> {
            b.setStatus(BelegStatus.VALIDIERT);
            b.setDokumentTyp(LieferantDokumentTyp.valueOf(art));
            b.setZahlungsart(zahlungsart);
        });
        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));
        return belegId;
    }
}
