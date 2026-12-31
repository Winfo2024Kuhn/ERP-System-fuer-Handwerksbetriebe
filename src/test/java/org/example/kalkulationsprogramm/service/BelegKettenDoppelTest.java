package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.beleg.BelegKettenNachlauf;
import org.example.kalkulationsprogramm.service.fassung.FassungsVergleich;
import org.example.kalkulationsprogramm.service.fassung.NummernPruefung;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.server.ResponseStatusException;

/**
 * Wann ein Scan dasselbe Dokument ist wie ein schon vorhandenes, und dass seine Kosten dann genau einmal zählen.
 */
@ExtendWith(OutputCaptureExtension.class)
@Import(NummernPruefung.class)
class BelegKettenDoppelTest extends BelegKettenTestBasis {

    private static final LocalDate TAG = LocalDate.of(2026, 6, 10);

    @Autowired private BelegKettenNachlauf nachlauf;
    @Autowired private NummernPruefung nummernPruefung;

    // ---------- Kosten zählen einmal ----------

    @Test
    void doppel_vorhandenesSchonZugeordnet_kostenAmBelegFallenWeg() {
        Long lieferantId = lieferant("Muster GmbH");
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long ausDerMail = dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", TAG, "100.00", "119.00");
        ordneDokumentZu(ausDerMail, fuhrpark, 100, null);
        Long belegId = geprueftMitKostenstelle(fuhrpark);

        var antwort = aendern(belegId, r -> r.setLieferantId(lieferantId));

        assertThat(antwort.getUebernahme()).isEqualTo("SCHON_VORHANDEN");
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
        assertThat(anzahl(fuhrpark)).isEqualTo(1);
        verify(auditService).protokolliereAenderung(any(), any(), contains("Zuordnung am Beleg entfernt"), any());
    }

    @Test
    void doppel_vorhandenesOhneZuordnung_bekommtDieKostenDesBelegs() {
        Long lieferantId = lieferant("Muster GmbH");
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long werkstatt = kostenstelle("Werkstatt");
        Long ausDerMail = dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", TAG, "100.00", "119.00");
        Long belegId = geprueftMitKostenstelle(werkstatt);
        tx.executeWithoutResult(s -> em.persist(
                anteil(belegRepository.findById(belegId).orElseThrow(), fuhrpark, 60, null, 1)));

        aendern(belegId, r -> r.setLieferantId(lieferantId));

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("60.00");
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("40.00");
        tx.executeWithoutResult(s -> {
            assertThat(dokumentRepository.findById(ausDerMail).orElseThrow().getProjektAnteile()).hasSize(2);
            assertThat(belegRepository.findById(belegId).orElseThrow().getKostenstelle()).isNull();
        });
        verify(auditService).protokolliereAenderung(any(), any(),
                contains("Zuordnung der Kosten an das schon vorhandene Lieferanten-Dokument übergeben"), any());
    }

    /** Eine Lagerbestellung ist ebenfalls eine Zuordnung: Kosten vom Beleg dürfen nicht dazukommen. */
    @Test
    void doppel_vorhandenesIstLagerbestellung_kostenAmBelegFallenWeg() {
        Long lieferantId = lieferant("Muster GmbH");
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long ausDerMail = dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", TAG, "100.00", "119.00");
        tx.executeWithoutResult(s -> geschaeftsdokumentRepository.findById(ausDerMail).orElseThrow()
                .setLagerbestellung(true));

        aendern(geprueftMitKostenstelle(fuhrpark), r -> r.setLieferantId(lieferantId));

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("0");
    }

    /** Lieferschein ohne Beträge: Der Anteil behält den Betrag vom Beleg, sonst verschwänden die Kosten. */
    @Test
    void doppel_vorhandenesOhneBetrag_kostenBleibenErhalten() {
        Long lieferantId = lieferant("Muster GmbH");
        Long fuhrpark = kostenstelle("Fuhrpark");
        dokument(lieferantId, LieferantDokumentTyp.LIEFERSCHEIN, "RE-1", TAG, null, null);
        Long belegId = geprueftMitKostenstelle(fuhrpark);

        var antwort = aendern(belegId, r -> {
            r.setDokumentTyp("LIEFERSCHEIN");
            r.setLieferantId(lieferantId);
        });

        assertThat(antwort.getUebernahme()).isEqualTo("SCHON_VORHANDEN");
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
    }

    // ---------- Erst der Kassenbon, dann dieselbe Rechnung per E-Mail oder Upload ----------

    /** Der Bon hat kein Lieferanten-Dokument; ohne diese Prüfung stünde die Rechnung noch einmal da, sogar als offen. */
    @ParameterizedTest(name = "{0} {1} über {2}: schon da = {3}")
    @CsvSource(nullValues = "-", value = {
            "RECHNUNG, RE-1, 119.00, true",
            "RECHNUNG, ' re-1 ', 119.00, true",
            "-, RE-1, 119.00, true",
            "RECHNUNG, RE-1, -, true",
            // Kassen vergeben Nummern neu: anderer Betrag oder andere Art ist ein anderes Papier.
            "RECHNUNG, RE-1, 50.00, false",
            "LIEFERSCHEIN, RE-1, 119.00, false",
            "RECHNUNG, RE-2, 119.00, false"})
    void kassenbonGeprueft_dieselbeRechnungIstSchonDa(LieferantDokumentTyp art, String nummer, String brutto,
                                                       boolean schonDa) {
        Long lieferantId = lieferant("Muster GmbH");
        kassenbon(lieferantId, b -> { });

        assertThat(dokumentRepository.count()).isZero();
        assertThat(schonDa(lieferantId, art, nummer, brutto)).isEqualTo(schonDa);
        assertThat(schonDa(lieferant("Beispiel AG"), art, nummer, brutto)).isFalse();
    }

    @Test
    void kassenbonZumTeilPrivat_erkenntVollenBetragUndFirmenanteil() {
        Long lieferantId = lieferant("Muster GmbH");
        kassenbon(lieferantId, b -> {
            b.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
            b.setBetragFirmaBrutto(new BigDecimal("40.00"));
            b.setBetragFirmaNetto(new BigDecimal("33.61"));
        });

        assertThat(schonDa(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", "119.00")).isTrue();
        assertThat(schonDa(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", "40.00")).isTrue();
        assertThat(schonDa(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", "79.00")).isFalse();
    }

    /** Vor dem Prüfen zählt die Mail: Beim Prüfen heißt es dann „schon vorhanden“. Storniertes zählt nie. */
    @Test
    void kassenbonUngeprueftOderStorniert_haeltDieRechnungNichtAuf() {
        Long lieferantId = lieferant("Muster GmbH");
        Long bon = kassenbon(lieferantId, b -> { });

        nochUngeprueft(bon);
        assertThat(schonDa(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", "119.00")).isFalse();
        dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", TAG, "100.00", "119.00");
        assertThat(aendern(bon, r -> { }).getUebernahme()).isEqualTo("SCHON_VORHANDEN");

        Long storniert = kassenbon(lieferantId, b -> b.setBelegNummer("RE-9"));
        tx.executeWithoutResult(s -> belegRepository.findById(storniert).orElseThrow().setStorniertDurchBelegId(1L));
        assertThat(schonDa(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-9", "119.00")).isFalse();
    }

    private Long kassenbon(Long lieferantId, Consumer<Beleg> anpassen) {
        Long id = rechnungsBeleg(b -> {
            b.setDokumentTyp(LieferantDokumentTyp.BELEG);
            b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
            anpassen.accept(b);
        });
        aendern(id, r -> { });
        return id;
    }

    private boolean schonDa(Long lieferantId, LieferantDokumentTyp art, String nummer, String brutto) {
        return tx.execute(s -> nummernPruefung.istVergeben(lieferantId, nummer, new FassungsVergleich.Stand(art, TAG,
                null, brutto == null ? null : new BigDecimal(brutto), null, null)));
    }

    // ---------- Was ein Doppel ist ----------

    /**
     * Speichern im Prüf-Fenster und „Kosten zuordnen“ müssen dieselbe Regel haben: Was dort als Doppel fehlt,
     * darf beim Speichern kein eigenes Dokument bekommen, und umgekehrt.
     */
    @ParameterizedTest(name = "{0}: vorhanden {1}/{2}/{3}/{4}, Beleg {5}/{6}/{7}/{8} -> Doppel {9}")
    @CsvSource({
            "gleich,                RECHNUNG,0815,2026-06-10,119.00,  RECHNUNG,0815,2026-06-10,119.00, true",
            "anderes Datum,         RECHNUNG,0815,2026-05-01,119.00,  RECHNUNG,0815,2026-06-10,119.00, true",
            "anderer Betrag,        RECHNUNG,0815,2026-06-10,50.00,   RECHNUNG,0815,2026-06-10,100.00, false",
            "andere Schreibweise,   RECHNUNG,re-7,2026-06-10,119.00,  RECHNUNG,RE-7,2026-06-10,119.00, true",
            "andere Nummer,         RECHNUNG,0815,2026-06-10,119.00,  RECHNUNG,0816,2026-06-10,119.00, false",
            "Vorzeichen egal,       GUTSCHRIFT,G1,2026-06-10,-119.00, GUTSCHRIFT,G1,2026-06-10,119.00, true",
            "Gutschrift/Rechnung,   GUTSCHRIFT,G1,2026-06-10,-119.00, RECHNUNG,G1,2026-06-10,119.00,   false",
            "Lieferschein/Rechnung, LIEFERSCHEIN,1,2026-06-10,119.00, RECHNUNG,1,2026-06-10,119.00,    false",
            "Angebot/AB,            ANGEBOT,1,2026-06-10,119.00,      AUFTRAGSBESTAETIGUNG,1,2026-06-10,119.00, false",
            "ohne Art ist Rechnung, RECHNUNG,1,2026-06-10,119.00,     ,1,2026-06-10,119.00,            true",
            "Sonstig ist Rechnung,  SONSTIG,1,2026-06-10,119.00,      RECHNUNG,1,2026-06-10,119.00,    true",
            "ohne Betrag Datum,     LIEFERSCHEIN,1,2026-06-10,,       LIEFERSCHEIN,1,2026-06-10,119.00, true",
            "beide ohne Betrag,     LIEFERSCHEIN,1,2026-06-10,,       LIEFERSCHEIN,1,2026-06-10,,      true",
            "ohne Betrag anders,    LIEFERSCHEIN,1,2026-06-10,,       LIEFERSCHEIN,1,2026-06-11,,      false",
            "ohne Betrag und Datum, LIEFERSCHEIN,1,,,                 LIEFERSCHEIN,1,,,                false",
    })
    void pruefFensterUndBelegkostenHabenDieselbeRegel(String fall, LieferantDokumentTyp dortArt, String dortNummer,
            LocalDate dortDatum, String dortBrutto, LieferantDokumentTyp art, String nummer, LocalDate datum,
            String brutto, boolean doppel) {
        Long lieferantId = lieferant("Muster GmbH");
        dokument(lieferantId, dortArt, dortNummer, dortDatum, null, dortBrutto);
        Long belegId = mitLieferant(lieferantId, nummer, datum, brutto, art);

        geprueft(belegId);
        assertThat(stehtUnterBelegkosten(belegId)).as("Kosten zuordnen").isEqualTo(!doppel);
        var antwort = aendern(belegId, r -> r.setNotiz("geprüft"));

        assertThat("SCHON_VORHANDEN".equals(antwort.getUebernahme())).as("Prüf-Fenster").isEqualTo(doppel);
        assertThat(dokumentRepository.findByBelegId(belegId).isPresent()).isEqualTo(!doppel);
    }

    /** Beim Mischbon zählt der Firmenanteil oder der volle Betrag: Per E-Mail steht das ganze Papier da. */
    @ParameterizedTest(name = "vorhanden {0}, Mischbon {1} davon Firma {2} -> Doppel {3}")
    @CsvSource({ "40.00,119.00,40.00,true", "119.00,119.00,40.00,true", "-119.00,119.00,40.00,true",
            "119.00,119.00,,true", "79.00,119.00,40.00,false", "40.00,,40.00,true", "119.00,,40.00,false" })
    void mischbon_vergleichtFirmenanteilUndVollenBetrag(String dortBrutto, String brutto, String firma,
                                                        boolean doppel) {
        Long lieferantId = lieferant("Muster GmbH");
        dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "0815", TAG, null, dortBrutto);
        Long belegId = mitLieferant(lieferantId, "0815", TAG, brutto, null);
        mischbon(belegId, firma);

        geprueft(belegId);
        assertThat(stehtUnterBelegkosten(belegId)).as("Kosten zuordnen").isEqualTo(!doppel);
        var antwort = aendern(belegId, r -> r.setNotiz("geprüft"));

        assertThat("SCHON_VORHANDEN".equals(antwort.getUebernahme())).as("Prüf-Fenster").isEqualTo(doppel);
    }

    /** Rechnung per E-Mail und derselbe Scan mit Firmenanteil: Die Kosten zählen nur einmal. */
    @Test
    void mischbonUndDieselbeRechnungPerMail_kostenZaehlenEinmal() {
        Long lieferantId = lieferant("Muster GmbH");
        Long fuhrpark = kostenstelle("Fuhrpark");
        ordneDokumentZu(dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", TAG, "100.00", "119.00"),
                fuhrpark, 100, null);
        Long belegId = geprueftMitKostenstelle(fuhrpark);
        mischbon(belegId, "59.50");

        assertThat(aendern(belegId, r -> r.setLieferantId(lieferantId)).getUebernahme()).isEqualTo("SCHON_VORHANDEN");

        assertThat(dokumentRepository.count()).isEqualTo(1);
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
    }

    /** Am Handy werden Positionen nachträglich privat: Der Scan bleibt dasselbe Papier. */
    @Test
    void firmenanteilAmHandyGeaendert_bleibtDoppel() {
        Long lieferantId = lieferant("Muster GmbH");
        dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", TAG, "100.00", "119.00");
        Long belegId = mitLieferant(lieferantId, "RE-1", TAG, "119.00", null);

        waehlePositionen(belegId, "119.00", "59.50");

        assertThat(dokumentRepository.count()).isEqualTo(1);
        assertThat(dokumentRepository.findByBelegId(belegId)).isEmpty();
    }

    /** Erst beim Aufteilen am Handy wird der volle Betrag bekannt: Das eigene Dokument weicht dem aus der E-Mail. */
    @Test
    void vollerBetragAmHandyKorrigiert_scanWirdZumDoppel() {
        Long lieferantId = lieferant("Muster GmbH");
        Long ausDerMail = dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", TAG, "100.00", "119.00");
        Long belegId = mitLieferant(lieferantId, "RE-1", TAG, "11.90", null);
        mischbon(belegId, "5.95");
        aendern(belegId, r -> r.setNotiz("gescannt"));
        assertThat(dokumentRepository.findByBelegId(belegId)).isPresent();

        waehlePositionen(belegId, "119.00", "5.95");

        assertThat(dokumentRepository.findByBelegId(belegId)).isEmpty();
        assertThat(dokumentRepository.existsById(ausDerMail)).isTrue();
        assertThat(dokumentRepository.count()).isEqualTo(1);
    }

    /** Ein zweites Dokument aus alter Zeit bleibt unberührt, solange sich nichts ändert, woran man Doppel erkennt. */
    @Test
    void notizAmMischbon_nimmtDasEigeneDokumentNichtHeraus() {
        Long lieferantId = lieferant("Muster GmbH");
        Long belegId = mitLieferant(lieferantId, "RE-1", TAG, "119.00", null);
        mischbon(belegId, "59.50");
        aendern(belegId, r -> r.setNotiz("gescannt"));
        dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", TAG, "100.00", "119.00");

        aendern(belegId, r -> r.setNotiz("andere Notiz"));

        assertThat(dokumentRepository.findByBelegId(belegId)).isPresent();
    }

    @Test
    void zweiBonsMitDerselbenNummerAberAnderemBetrag_ergebenZweiDokumente() {
        Long lieferantId = lieferant("Muster Tankstelle");
        Long erster = mitLieferant(null, "0815", TAG, "50.00", null);
        Long zweiter = mitLieferant(null, "0815", TAG, "100.00", null);

        aendern(erster, r -> r.setLieferantId(lieferantId));
        aendern(zweiter, r -> r.setLieferantId(lieferantId));

        assertThat(datenZu(erster).getBetragBrutto()).isEqualByComparingTo("50.00");
        assertThat(datenZu(zweiter).getBetragBrutto()).isEqualByComparingTo("100.00");
    }

    /** Erst die Korrektur des falsch gelesenen Betrags zeigt, dass die Rechnung schon per E-Mail da war. */
    @Test
    void betragskorrekturMachtDenScanZumDoppel() {
        Long lieferantId = lieferant("Muster GmbH");
        Long ausDerMail = dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", TAG, "100.00", "119.00");
        Long belegId = mitLieferant(lieferantId, "RE-1", TAG, "11.90", LieferantDokumentTyp.RECHNUNG);
        assertThat(aendern(belegId, r -> r.setNotiz("gescannt")).getUebernahme()).isEqualTo("OFFENE_POSTEN");

        var antwort = aendern(belegId, r -> r.setBetragBrutto(new BigDecimal("119.00")));

        assertThat(antwort.getUebernahme()).isEqualTo("SCHON_VORHANDEN");
        assertThat(dokumentRepository.findByBelegId(belegId)).isEmpty();
        assertThat(dokumentRepository.count()).isEqualTo(1);
        assertThat(dokumentRepository.existsById(ausDerMail)).isTrue();
    }

    @Test
    void nachlauf_zweiBetraegeZweiDokumente_undMeldetNurDieAnzahlDerDoppel(CapturedOutput ausgabe) {
        Long lieferantId = lieferant("Muster Tankstelle");
        mitLieferant(lieferantId, "0815", TAG, "50.00", null);
        mitLieferant(lieferantId, "0815", TAG, "100.00", null);
        mitLieferant(lieferantId, "0815", TAG, "100.00", null);
        tx.executeWithoutResult(s -> belegRepository.findAll().forEach(b -> b.setStatus(BelegStatus.VALIDIERT)));

        assertThat(nachlauf.laufe(nachlauf.hoechsteBelegId())).isTrue();

        assertThat(dokumentRepository.count()).isEqualTo(2);
        assertThat(ausgabe.getOut()).contains("2 alte Belege in die Bestellungen übernommen, 1 Doppel übersprungen, "
                + "0 gescheitert").doesNotContain("0815", "Muster Tankstelle");
    }

    // ---------- Feste Beträge der Aufteilung ----------

    @Test
    void neuerBetragKleinerAlsDieVerteiltenKosten_409() {
        Long belegId = inDerKette(lieferant("Muster GmbH"));
        ordneDokumentZu(datenZu(belegId).getId(), kostenstelle("Fuhrpark"), null, "80.00");

        assertThatThrownBy(() -> aendern(belegId, r -> {
            r.setBetragNetto(new BigDecimal("50.00"));
            r.setBetragBrutto(new BigDecimal("59.50"));
        })).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode().value()).isEqualTo(409);
            assertThat(e.getReason()).isEqualTo("Der neue Betrag ist kleiner als die verteilten Kosten. "
                    + "Pass zuerst die Zuordnung unter Bestellungen an.");
        });

        assertThat(datenZu(belegId).getBetragNetto()).isEqualByComparingTo("100.00");
        tx.executeWithoutResult(s -> assertThat(belegRepository.findById(belegId).orElseThrow().getBetragNetto())
                .isEqualByComparingTo("100.00"));
    }

    @Test
    void neuerBetragReichtFuerDieVerteiltenKosten_undProzenteRechnenMit() {
        Long belegId = inDerKette(lieferant("Muster GmbH"));
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long werkstatt = kostenstelle("Werkstatt");
        ordneDokumentZu(datenZu(belegId).getId(), fuhrpark, null, "50.00");
        ordneDokumentZu(datenZu(belegId).getId(), werkstatt, 10, null);

        aendern(belegId, r -> {
            r.setBetragNetto(new BigDecimal("50.00"));
            r.setBetragBrutto(new BigDecimal("59.50"));
        });

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("50.00");
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("5.00");
    }

    // ---------- Hilfen ----------

    private void mischbon(Long belegId, String firmaBrutto) {
        tx.executeWithoutResult(s -> teileAuf(belegId, firmaBrutto));
    }

    private Beleg teileAuf(Long belegId, String firmaBrutto) {
        Beleg b = belegRepository.findById(belegId).orElseThrow();
        b.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
        b.setBetragFirmaBrutto(firmaBrutto == null ? null : new BigDecimal(firmaBrutto));
        return b;
    }

    /** Auswahl der Firmen-Positionen am Handy; das Ausrechnen selbst ist hier ersetzt. */
    private void waehlePositionen(Long belegId, String brutto, String firmaBrutto) {
        when(belegSplitService.aktualisiereAuswahl(eq(belegId), any())).thenAnswer(i -> {
            Beleg b = teileAuf(belegId, firmaBrutto);
            b.setBetragBrutto(new BigDecimal(brutto));
            return b;
        });
        bearbeitung.setzePositionsAuswahl(belegId, List.of(1L));
    }

    /** Nur geprüfte Rechnungen stehen unter „Kosten zuordnen“. */
    private void geprueft(Long belegId) {
        tx.executeWithoutResult(s -> belegRepository.findById(belegId).orElseThrow().setStatus(BelegStatus.VALIDIERT));
    }

    private boolean stehtUnterBelegkosten(Long belegId) {
        return tx.execute(s -> belegRepository.findeOhneKostenzuordnung(null, PageRequest.of(0, 100)).stream()
                .anyMatch(b -> b.getId().equals(belegId)));
    }

    private Long inDerKette(Long lieferantId) {
        Long belegId = rechnungsBeleg(b -> { });
        aendern(belegId, r -> r.setLieferantId(lieferantId));
        return belegId;
    }

    private Long geprueftMitKostenstelle(Long kostenstelleId) {
        return rechnungsBeleg(b -> {
            b.setStatus(BelegStatus.VALIDIERT);
            b.setKostenstelle(em.find(Kostenstelle.class, kostenstelleId));
        });
    }

    private Long mitLieferant(Long lieferantId, String nummer, LocalDate datum, String brutto,
                              LieferantDokumentTyp art) {
        return rechnungsBeleg(b -> {
            b.setKiAnalyseStatus(BelegKiAnalyseStatus.DONE);
            b.setBelegNummer(nummer);
            b.setBelegDatum(datum);
            b.setBetragNetto(null);
            b.setBetragBrutto(brutto == null ? null : new BigDecimal(brutto));
            b.setDokumentTyp(art);
            if (lieferantId != null) {
                b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
            }
        });
    }
}
