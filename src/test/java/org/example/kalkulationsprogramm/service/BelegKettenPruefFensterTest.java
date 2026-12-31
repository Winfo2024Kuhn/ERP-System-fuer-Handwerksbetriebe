package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Speichern im Prüf-Fenster gegen eine echte Datenbank: Ein Beleg mit Lieferant steht danach als
 * Lieferanten-Dokument in der Kette, Korrekturen laufen weiter, und beim Entfernen des Lieferanten
 * verschwindet es wieder. Nur Dummy-Daten.
 */
class BelegKettenPruefFensterTest extends BelegKettenTestBasis {

    // ---------- Anlegen ----------

    @ParameterizedTest
    @CsvSource(nullValues = "leer", value = {"leer, RECHNUNG", "SONSTIG, RECHNUNG",
            "RECHNUNG, RECHNUNG", "GUTSCHRIFT, GUTSCHRIFT", "LIEFERSCHEIN, LIEFERSCHEIN", "ANGEBOT, ANGEBOT",
            "AUFTRAGSBESTAETIGUNG, AUFTRAGSBESTAETIGUNG", "WERKSTOFFZEUGNIS, WERKSTOFFZEUGNIS"})
    void lieferantGesetzt_dokumentEntstehtMitDerPassendenArt(LieferantDokumentTyp erkannt, LieferantDokumentTyp erwartet) {
        Long belegId = rechnungsBeleg(b -> b.setDokumentTyp(erkannt));

        BelegDto.Response antwort = aendern(belegId, r -> r.setLieferantId(lieferant("Muster Tankstelle")));

        boolean zahlbar = erwartet == LieferantDokumentTyp.RECHNUNG || erwartet == LieferantDokumentTyp.GUTSCHRIFT;
        assertThat(antwort.getUebernahme()).isEqualTo(zahlbar ? "OFFENE_POSTEN" : "BESTELLUNGEN");
        dokument(belegId, d -> {
            assertThat(d.getTyp()).isEqualTo(erwartet);
            assertThat(d.getGeschaeftsdaten().getBezahlt()).isFalse();
            // Eine Gutschrift mindert die Kosten, wie beim E-Mail-Weg.
            assertThat(d.getGeschaeftsdaten().getBetragBrutto()).isEqualByComparingTo(
                    erwartet == LieferantDokumentTyp.GUTSCHRIFT ? "-119.00" : "119.00");
            assertThat(d.getGeschaeftsdaten().getMwstSatz()).isEqualByComparingTo("0.19");
        });
    }

    @Test
    void kassenbonMitLieferant_wirdNieZumDokument() {
        Long belegId = rechnungsBeleg(b -> b.setDokumentTyp(LieferantDokumentTyp.BELEG));

        BelegDto.Response antwort = aendern(belegId, r -> {
            r.setLieferantId(lieferant("Muster Tankstelle"));
            r.setZahlungsart("EC-Karte");
        });

        assertThat(antwort.getUebernahme()).isNull();
        assertThat(antwort.getPlatz()).hasToString("KASSENBONS");
        assertThat(dokumentRepository.count()).isZero();
    }

    @ParameterizedTest
    @EnumSource(value = LieferantDokumentTyp.class,
            names = {"LIEFERSCHEIN", "ANGEBOT", "AUFTRAGSBESTAETIGUNG", "WERKSTOFFZEUGNIS"})
    void nichtBezahlbareArt_istNieBezahlt(LieferantDokumentTyp typ) {
        Long belegId = rechnungsBeleg(b -> {
            b.setDokumentTyp(typ);
            b.setKiZahlungsart("BAR");
            b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
        });

        aendern(belegId, r -> {
            r.setLieferantId(lieferant("Muster GmbH"));
            r.setZahlungsstatus("BEZAHLT");
        });

        dokument(belegId, d -> assertThat(d.getGeschaeftsdaten().getBezahlt()).isFalse());
        assertThat(offenePosten()).isEmpty();
    }

    @Test
    void auswahlImFensterSchlaegtDieKi_inBeideRichtungen() {
        Long bar = rechnungsBeleg(b -> b.setKiZahlungsart("BAR"));
        Long offen = rechnungsBeleg(b -> b.setBelegNummer("RE-2"));
        Long lieferantId = lieferant("Muster GmbH");

        BelegDto.Response a = aendern(bar, r -> {
            r.setLieferantId(lieferantId);
            r.setZahlungsstatus("OFFEN");
        });
        BelegDto.Response b = aendern(offen, r -> {
            r.setLieferantId(lieferantId);
            r.setZahlungsstatus("BEZAHLT");
            r.setBezahltAm(LocalDate.of(2026, 6, 11));
        });

        assertThat(a.getUebernahme()).isEqualTo("OFFENE_POSTEN");
        assertThat(b.getUebernahme()).isEqualTo("BESTELLUNGEN");
        assertThat(offenePosten()).containsExactly("RE-1");
        dokument(offen, d -> assertThat(d.getGeschaeftsdaten().getBezahltAm()).isEqualTo(LocalDate.of(2026, 6, 11)));
    }

    @Test
    void ohneAuswahl_ausDerKasseGiltAlsBezahlt_undGeaenderteZahlungsartSchlaegtDieKi() {
        Long kasse = rechnungsBeleg(b -> b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE));
        Long aufRechnung = rechnungsBeleg(b -> {
            b.setBelegNummer("RE-2");
            b.setKiZahlungsart("BAR");
            b.setZahlungsart("Bar");
        });
        Long lieferantId = lieferant("Muster GmbH");

        aendern(kasse, r -> r.setLieferantId(lieferantId));
        aendern(aufRechnung, r -> {
            r.setLieferantId(lieferantId);
            r.setZahlungsart("Rechnung");
        });

        assertThat(offenePosten()).containsExactly("RE-2");
    }

    @Test
    void vorauskasseLieferant_wieBeiDerMailSchonBezahlt() {
        Long belegId = rechnungsBeleg(b -> { });
        Long lieferantId = lieferant("Muster GmbH");
        tx.executeWithoutResult(s -> lieferantenRepository.findById(lieferantId).orElseThrow().setVorauskasse(true));

        assertThat(aendern(belegId, r -> r.setLieferantId(lieferantId)).getUebernahme()).isEqualTo("BESTELLUNGEN");
    }

    @Test
    void mischbon_nurDerFirmenanteilStehtInDerKette_undDieAuswahlLaeuftNach() {
        Long belegId = rechnungsBeleg(b -> {
            b.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
            b.setBetragFirmaNetto(new BigDecimal("10.00"));
            b.setBetragFirmaBrutto(new BigDecimal("11.90"));
        });
        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));
        dokument(belegId, d -> assertThat(d.getGeschaeftsdaten().getBetragBrutto()).isEqualByComparingTo("11.90"));

        when(belegSplitService.aktualisiereAuswahl(eq(belegId), any())).thenAnswer(i -> {
            Beleg b = belegRepository.findById(belegId).orElseThrow();
            b.setBetragFirmaNetto(new BigDecimal("20.00"));
            b.setBetragFirmaBrutto(new BigDecimal("23.80"));
            return b;
        });
        bearbeitung.setzePositionsAuswahl(belegId, List.of(1L));

        dokument(belegId, d -> {
            assertThat(d.getGeschaeftsdaten().getBetragNetto()).isEqualByComparingTo("20.00");
            assertThat(d.getGeschaeftsdaten().getBetragBrutto()).isEqualByComparingTo("23.80");
        });
    }

    @Test
    void dieselbeNummerGibtEsSchon_nichtsZweites() {
        Long lieferantId = lieferant("Muster GmbH");
        Long erster = rechnungsBeleg(b -> { });
        Long zweiter = rechnungsBeleg(b -> b.setBelegNummer("re-1"));
        aendern(erster, r -> r.setLieferantId(lieferantId));

        assertThat(aendern(zweiter, r -> r.setLieferantId(lieferantId)).getUebernahme()).isEqualTo("SCHON_VORHANDEN");

        tx.executeWithoutResult(s -> assertThat(dokumentRepository.findAll()).hasSize(1));
    }

    @Test
    void privatesUndKasseneinnahmenKommenNichtInDieKette() {
        Long lieferantId = lieferant("Muster GmbH");
        for (BelegKategorie kategorie : List.of(BelegKategorie.KASSE_EINNAHME, BelegKategorie.PRIVATENTNAHME)) {
            Long belegId = rechnungsBeleg(b -> b.setBelegKategorie(kategorie));
            assertThat(aendern(belegId, r -> r.setLieferantId(lieferantId)).getUebernahme()).isNull();
        }
        tx.executeWithoutResult(s -> assertThat(dokumentRepository.findAll()).isEmpty());
    }

    @Test
    void sehrLangeNummerSprengtDieSpalteNicht() {
        Long belegId = rechnungsBeleg(b -> b.setBelegNummer("X".repeat(90)));

        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));

        dokument(belegId, d -> assertThat(d.getGeschaeftsdaten().getDokumentNummer()).hasSize(50));
    }

    // ---------- Eingaben ----------

    @Test
    void nochNichtBezahltOhneLieferant_wirdAbgelehnt() {
        Long ohne = rechnungsBeleg(b -> { });
        assertThatThrownBy(() -> aendern(ohne, r -> r.setZahlungsstatus("OFFEN")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Bitte wähle aus, von wem die Rechnung ist.");

        Long mit = rechnungsBeleg(b -> b.setBelegNummer("RE-2"));
        aendern(mit, r -> r.setLieferantId(lieferant("Muster GmbH")));
        assertThatThrownBy(() -> aendern(mit, r -> {
            r.setLieferantId(0L);
            r.setZahlungsstatus("OFFEN");
        })).isInstanceOf(IllegalArgumentException.class);
        assertThat(aendern(mit, r -> r.setZahlungsstatus("OFFEN")).getUebernahme()).isEqualTo("OFFENE_POSTEN");
    }

    @Test
    void unbekannterLieferantOderUnbekannteArt_wirdAbgelehntStattStillEntfernt() {
        Long belegId = rechnungsBeleg(b -> { });
        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));

        assertThatThrownBy(() -> aendern(belegId, r -> r.setLieferantId(Long.MAX_VALUE)))
                .isInstanceOf(IllegalArgumentException.class);
        for (String art : List.of("QUATSCH", "WERKSTOFFZEUGNIS", "' OR 1=1 --", "")) {
            assertThatThrownBy(() -> aendern(belegId, r -> r.setDokumentTyp(art)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        dokument(belegId, d -> assertThat(d.getLieferant()).isNotNull());
    }

    // ---------- Korrekturen ----------

    @Test
    void korrekturenLaufenWeiter_undVonHandGeaendertesBleibt() {
        Long belegId = rechnungsBeleg(b -> { });
        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));
        // Am Lieferanten-Dokument selbst korrigiert: Das darf ein Speichern am Beleg nicht zurückdrehen.
        tx.executeWithoutResult(s -> dokumentRepository.findByBelegId(belegId).orElseThrow()
                .getGeschaeftsdaten().setDokumentDatum(LocalDate.of(2026, 1, 1)));

        aendern(belegId, r -> {
            r.setBetragNetto(new BigDecimal("200"));
            r.setBetragBrutto(new BigDecimal("214"));
            r.setMwstSatz(new BigDecimal("7"));
            r.setBelegNummer("RE-NEU");
            r.setZahlungsart("Rechnung");
            r.setDokumentTyp("GUTSCHRIFT");
        });

        dokument(belegId, d -> {
            LieferantGeschaeftsdokument g = d.getGeschaeftsdaten();
            assertThat(d.getTyp()).isEqualTo(LieferantDokumentTyp.GUTSCHRIFT);
            assertThat(g.getBetragNetto()).isEqualByComparingTo("-200");
            assertThat(g.getBetragBrutto()).isEqualByComparingTo("-214");
            assertThat(g.getMwstSatz()).isEqualByComparingTo("0.07");
            assertThat(g.getDokumentNummer()).isEqualTo("RE-NEU");
            assertThat(g.getZahlungsart()).isEqualTo("Rechnung");
            assertThat(g.getDokumentDatum()).isEqualTo(LocalDate.of(2026, 1, 1));
        });
    }

    @Test
    void bezahlt_beiDerErstenPruefungZaehltDieKorrektur_danachNicht() {
        Long belegId = rechnungsBeleg(b -> b.setKiZahlungsart("BAR"));
        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));
        nochUngeprueft(belegId);

        BelegDto.Response erste = aendern(belegId, r -> {
            r.setStatus("VALIDIERT");
            r.setBetragBrutto(new BigDecimal("120.00"));
        });
        assertThat(erste.getUebernahme()).isEqualTo("BESTELLUNGEN");
        dokument(belegId, d -> {
            assertThat(d.getGeschaeftsdaten().getBetragBrutto()).isEqualByComparingTo("120.00");
            // Der gezahlte Betrag war der alte Bruttobetrag und zieht mit.
            assertThat(d.getGeschaeftsdaten().getTatsaechlichGezahlt()).isEqualByComparingTo("120.00");
        });

        assertThat(aendern(belegId, r -> r.setBetragBrutto(new BigDecimal("130.00"))).getUebernahme())
                .isEqualTo("UNVERAENDERT");
        dokument(belegId, d -> assertThat(d.getGeschaeftsdaten().getBetragBrutto()).isEqualByComparingTo("120.00"));
        // Nichts weicht ab: keine Warnung.
        assertThat(aendern(belegId, r -> r.setNotiz("ok")).getUebernahme()).isEqualTo("BESTELLUNGEN");
    }

    @Test
    void genehmigt_betragBleibt_lieferantUndArtSindGesperrt() {
        Long belegId = rechnungsBeleg(b -> { });
        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));
        tx.executeWithoutResult(s -> dokumentRepository.findByBelegId(belegId).orElseThrow()
                .getGeschaeftsdaten().setGenehmigt(true));
        Long anderer = lieferant("Beispiel GmbH");

        assertThat(aendern(belegId, r -> r.setBetragBrutto(new BigDecimal("500"))).getUebernahme())
                .isEqualTo("UNVERAENDERT");
        assertKonflikt(() -> aendern(belegId, r -> r.setLieferantId(anderer)));
        assertKonflikt(() -> aendern(belegId, r -> r.setLieferantId(0L)));
        assertKonflikt(() -> aendern(belegId, r -> r.setDokumentTyp("LIEFERSCHEIN")));
        dokument(belegId, d -> {
            assertThat(d.getGeschaeftsdaten().getBetragBrutto()).isEqualByComparingTo("119.00");
            assertThat(d.getLieferant().getLieferantenname()).isEqualTo("Muster GmbH");
        });
    }

    @Test
    void lieferantGewechselt_loestDieAlteKette() {
        Long[] ids = lieferantMitLieferschein();
        Long belegId = rechnungsBeleg(b -> { });
        aendern(belegId, r -> r.setLieferantId(ids[0]));
        tx.executeWithoutResult(s -> dokumentRepository.findByBelegId(belegId).orElseThrow()
                .getVerknuepfteDokumente().add(dokumentRepository.findById(ids[1]).orElseThrow()));
        Long anderer = lieferant("Beispiel GmbH");

        aendern(belegId, r -> r.setLieferantId(anderer));

        dokument(belegId, d -> {
            assertThat(d.getLieferant().getId()).isEqualTo(anderer);
            assertThat(d.getVerknuepfteDokumente()).isEmpty();
        });
    }

    // ---------- Lieferant entfernen, verwerfen ----------

    @Test
    void lieferantEntfernt_dokumentWeg_belegUndDateiBleiben() {
        Long[] ids = lieferantMitLieferschein();
        Long belegId = rechnungsBeleg(b -> { });
        aendern(belegId, r -> r.setLieferantId(ids[0]));
        tx.executeWithoutResult(s -> dokumentRepository.findByBelegId(belegId).orElseThrow()
                .getVerknuepfteDokumente().add(dokumentRepository.findById(ids[1]).orElseThrow()));

        BelegDto.Response antwort = aendern(belegId, r -> r.setLieferantId(0L));

        assertThat(antwort.getUebernahme()).isNull();
        assertThat(antwort.getLieferantId()).isNull();
        tx.executeWithoutResult(s -> {
            assertThat(dokumentRepository.findAll()).extracting(LieferantDokument::getId).containsExactly(ids[1]);
            assertThat(belegRepository.findById(belegId).orElseThrow().getGespeicherterDateiname())
                    .isEqualTo("muster-scan.jpg");
        });
    }

    @Test
    void verwerfenUndPrivatNehmenDasDokumentAusDerKette() {
        Long lieferantId = lieferant("Muster GmbH");
        Long verworfen = rechnungsBeleg(b -> { });
        Long privat = rechnungsBeleg(b -> b.setBelegNummer("RE-2"));
        aendern(verworfen, r -> r.setLieferantId(lieferantId));
        aendern(privat, r -> r.setLieferantId(lieferantId));

        bearbeitung.verwerfen(verworfen, "Doppelt gescannt", null);
        aendern(privat, r -> r.setBelegKategorie("PRIVATENTNAHME"));

        tx.executeWithoutResult(s -> assertThat(dokumentRepository.findAll()).isEmpty());
    }

    @Test
    void zugeordnetesDokument_lieferantUndBelegLassenSichNichtEntfernen() {
        Long belegId = rechnungsBeleg(b -> { });
        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));
        Long ks = kostenstelle("Fuhrpark");
        tx.executeWithoutResult(s -> {
            LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
            a.setDokument(dokumentRepository.findByBelegId(belegId).orElseThrow());
            a.setKostenstelle(em.find(Kostenstelle.class, ks));
            a.setProzent(100);
            em.persist(a);
        });

        assertKonflikt(() -> aendern(belegId, r -> r.setLieferantId(0L)));
        assertKonflikt(() -> bearbeitung.verwerfen(belegId, "weg", null));
        tx.executeWithoutResult(s -> {
            Beleg b = belegRepository.findById(belegId).orElseThrow();
            assertThat(b.getLieferant()).isNotNull();
            assertThat(b.getStatus()).isEqualTo(BelegStatus.VALIDIERT);
        });
        // Mit Zuordnung läuft eine Betragskorrektur weiter, der Prozentanteil rechnet neu.
        aendern(belegId, r -> r.setBetragNetto(new BigDecimal("50.00")));
        tx.executeWithoutResult(s -> assertThat(dokumentRepository.findByBelegId(belegId).orElseThrow()
                .getProjektAnteile()).singleElement()
                .satisfies(a -> assertThat(a.getBerechneterBetrag()).isEqualByComparingTo("50.00")));
    }

    // ---------- Kostenstellen ziehen um ----------

    @Test
    void anteileDesBelegsWandernMitAllenAngaben() {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long werkstatt = kostenstelle("Werkstatt");
        Long belegId = rechnungsBeleg(b -> { });
        tx.executeWithoutResult(s -> {
            Beleg b = belegRepository.findById(belegId).orElseThrow();
            em.persist(anteil(b, fuhrpark, 60, null, 4));
            em.persist(anteil(b, werkstatt, null, "25.00", 1));
        });

        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));

        tx.executeWithoutResult(s -> {
            assertThat(em.createQuery("SELECT a FROM BelegKostenstellenAnteil a").getResultList()).isEmpty();
            assertThat(dokumentRepository.findByBelegId(belegId).orElseThrow().getProjektAnteile()).hasSize(2)
                    .anySatisfy(a -> {
                        assertThat(a.getKostenstelle().getId()).isEqualTo(fuhrpark);
                        assertThat(a.getProzent()).isEqualTo(60);
                        assertThat(a.getBerechneterBetrag()).isEqualByComparingTo("60.00");
                        assertThat(a.getStreckungJahre()).isEqualTo(4);
                        assertThat(a.getStreckungStartJahr()).isEqualTo(2026);
                        assertThat(a.getBeschreibung()).isEqualTo("Prüfplakette");
                    })
                    .anySatisfy(a -> {
                        assertThat(a.getProzent()).isNull();
                        assertThat(a.getAbsoluterBetrag()).isEqualByComparingTo("25.00");
                    });
        });
    }

    @Test
    void alteDirekteKostenstelleWirdHundertProzentImBelegjahr() {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long belegId = rechnungsBeleg(b -> b.setKostenstelle(em.find(Kostenstelle.class, fuhrpark)));

        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));

        tx.executeWithoutResult(s -> {
            assertThat(belegRepository.findById(belegId).orElseThrow().getKostenstelle()).isNull();
            assertThat(dokumentRepository.findByBelegId(belegId).orElseThrow().getProjektAnteile()).singleElement()
                    .satisfies(a -> {
                        assertThat(a.getProzent()).isEqualTo(100);
                        assertThat(a.getBerechneterBetrag()).isEqualByComparingTo("100.00");
                        assertThat(a.getStreckungStartJahr()).isEqualTo(2026);
                    });
        });
    }

    // ---------- Hilfen ----------

    /** Geprüft wird in einer eigenen Transaktion, also der gespeicherte Stand. */
    private void dokument(Long belegId, Consumer<LieferantDokument> pruefung) {
        tx.executeWithoutResult(s -> pruefung.accept(dokumentRepository.findByBelegId(belegId).orElseThrow()));
    }

    private static void assertKonflikt(org.assertj.core.api.ThrowableAssert.ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(e.getReason()).isNotBlank();
        });
    }
}
