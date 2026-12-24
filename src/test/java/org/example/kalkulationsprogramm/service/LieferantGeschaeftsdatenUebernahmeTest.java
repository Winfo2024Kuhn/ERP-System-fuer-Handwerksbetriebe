package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.LieferantGeschaeftsdatenAenderung;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LieferantGeschaeftsdatenUebernahmeTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 2);

    private static LieferantGeschaeftsdatenAenderung aenderung(Consumer<LieferantGeschaeftsdatenAenderung> setzen) {
        var req = new LieferantGeschaeftsdatenAenderung();
        setzen.accept(req);
        return req;
    }

    private static void uebernimm(LieferantGeschaeftsdatenAenderung req, LieferantGeschaeftsdokument gd) {
        LieferantGeschaeftsdatenUebernahme.uebernimm(req, gd, HEUTE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"dokumentDatum", "liefertermin", "zahlungsziel", "bezahltAm"})
    void ungueltigesDatumGibt400MitVerstaendlicherMeldung(String feld) {
        var req = aenderung(r -> {
            switch (feld) {
                case "dokumentDatum" -> r.dokumentDatum = "kaputt";
                case "liefertermin" -> r.liefertermin = "kaputt";
                case "zahlungsziel" -> r.zahlungsziel = "kaputt";
                default -> r.bezahltAm = "kaputt";
            }
        });
        var gd = new LieferantGeschaeftsdokument();

        assertThatThrownBy(() -> uebernimm(req, gd))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessageContaining("kein gültiges Datum")
                .hasMessageNotContaining("kaputt");
    }

    @ParameterizedTest
    @ValueSource(strings = {"dokumentNummer", "referenzNummer", "bestellnummer", "zahlungsart"})
    void zuLangerTextGibt400(String feld) {
        String lang = "x".repeat(51);
        var req = aenderung(r -> {
            switch (feld) {
                case "dokumentNummer" -> r.dokumentNummer = lang;
                case "referenzNummer" -> r.referenzNummer = lang;
                case "bestellnummer" -> r.bestellnummer = lang;
                default -> r.zahlungsart = lang;
            }
        });

        assertThatThrownBy(() -> uebernimm(req, new LieferantGeschaeftsdokument()))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessageContaining("höchstens 50 Zeichen");
    }

    @Test
    void fehlerAendertNichtsTeilweise() {
        var gd = new LieferantGeschaeftsdokument();
        gd.setDokumentNummer("RE-1");
        var req = aenderung(r -> {
            r.dokumentNummer = "RE-2";
            r.zahlungsziel = "kaputt";
        });

        assertThatThrownBy(() -> uebernimm(req, gd)).isInstanceOf(UngueltigeEingabeException.class);
        assertThat(gd.getDokumentNummer()).isEqualTo("RE-1");
    }

    @ParameterizedTest
    @ValueSource(doubles = {19, 0.19})
    void mwstSatzWirdAlsAnteilGespeichert(double gesendet) {
        var gd = new LieferantGeschaeftsdokument();

        uebernimm(aenderung(r -> r.mwstSatz = gesendet), gd);

        assertThat(gd.getMwstSatz()).isEqualByComparingTo("0.19");
    }

    @Test
    void ohneVollstaendigBleibtNullUnveraendert() {
        var gd = new LieferantGeschaeftsdokument();
        gd.setMwstSatz(new BigDecimal("0.19"));
        gd.setZahlungsziel(LocalDate.of(2026, 12, 24));

        uebernimm(aenderung(r -> r.dokumentNummer = "RE-1"), gd);

        assertThat(gd.getMwstSatz()).isEqualByComparingTo("0.19");
        assertThat(gd.getZahlungsziel()).isEqualTo(LocalDate.of(2026, 12, 24));
        assertThat(gd.getDokumentNummer()).isEqualTo("RE-1");
    }

    @Test
    void vonHandGespeicherteZahlungsangabenBrauchenKeineBestaetigungMehr() {
        var gd = new LieferantGeschaeftsdokument();
        gd.setGezahltBestaetigen(true);

        uebernimm(aenderung(r -> r.dokumentNummer = "RE-1"), gd);
        assertThat(gd.getGezahltBestaetigen()).isTrue();

        uebernimm(aenderung(r -> {
            r.zahlungsangabenVollstaendig = true;
            r.tatsaechlichGezahlt = 1166.20;
        }), gd);
        assertThat(gd.getGezahltBestaetigen()).isFalse();
    }

    @Test
    void vollstaendigLeertFelder() {
        var gd = new LieferantGeschaeftsdokument();
        gd.setMwstSatz(new BigDecimal("0.19"));
        gd.setZahlungsart("UEBERWEISUNG");
        gd.setMitSkonto(true);

        uebernimm(aenderung(r -> {
            r.zahlungsangabenVollstaendig = true;
            r.zahlungsart = " ";
        }), gd);

        assertThat(gd.getMwstSatz()).isNull();
        assertThat(gd.getZahlungsart()).isNull();
        assertThat(gd.getMitSkonto()).isFalse();
    }

    @Test
    void bezahltOhneDatumNimmtHeuteUndHakenRausSetztHinweisZurueck() {
        var gd = new LieferantGeschaeftsdokument();
        uebernimm(aenderung(r -> r.bezahlt = true), gd);
        assertThat(gd.getBezahltAm()).isEqualTo(HEUTE);

        gd.markiereAutomatischBezahlt(HEUTE);
        uebernimm(aenderung(r -> r.bezahlt = false), gd);
        assertThat(gd.getBezahlt()).isFalse();
        assertThat(gd.getBereitsGezahlt()).isFalse();
    }

    @Test
    void grunddatenUndBetraegeWerdenUebernommen() {
        var gd = new LieferantGeschaeftsdokument();

        uebernimm(aenderung(r -> {
            r.dokumentDatum = "2026-11-24";
            r.liefertermin = "2026-11-30";
            r.betragNetto = 100.0;
            r.betragBrutto = 119.0;
            r.referenzNummer = "AB-1";
            r.bestellnummer = "B-1";
        }), gd);

        assertThat(gd.getDokumentDatum()).isEqualTo(LocalDate.of(2026, 11, 24));
        assertThat(gd.getLiefertermin()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(gd.getBetragNetto()).isEqualByComparingTo("100");
        assertThat(gd.getBetragBrutto()).isEqualByComparingTo("119");
        assertThat(gd.getReferenzNummer()).isEqualTo("AB-1");
        assertThat(gd.getBestellnummer()).isEqualTo("B-1");
    }

    @Test
    void speichernVonHandNimmtDieMarkierungUnsichererWerteWeg() {
        var gd = new LieferantGeschaeftsdokument();
        gd.setManuellePruefungErforderlich(true);

        uebernimm(aenderung(r -> r.dokumentNummer = "MM-2026-0001"), gd);

        assertThat(gd.getManuellePruefungErforderlich()).isFalse();
    }

    @Test
    void ungueltigeEingabeLaesstDieMarkierungStehen() {
        var gd = new LieferantGeschaeftsdokument();
        gd.setManuellePruefungErforderlich(true);

        assertThatThrownBy(() -> uebernimm(aenderung(r -> r.dokumentDatum = "kaputt"), gd))
                .isInstanceOf(UngueltigeEingabeException.class);
        assertThat(gd.getManuellePruefungErforderlich()).isTrue();
    }
}
