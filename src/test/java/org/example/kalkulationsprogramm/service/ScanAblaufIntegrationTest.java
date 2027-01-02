package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.scan.ScanStand;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Der Weg eines Handy-Scans (Issue #627): hochladen, lesen, berichtigen, aufteilen, auflisten. */
class ScanAblaufIntegrationTest extends ScanAblaufTestBasis {

    // ===================== Hochladen und Lesen =====================

    @Test
    void lieferscheinWirdImHintergrundGelesenUndAbgelegt() throws Exception {
        Long stahlhandel = lieferant("Stahlhandel Muster");
        kiLiest(LieferantDokumentTyp.LIEFERSCHEIN, "Stahlhandel Muster");

        ScanDto.Scan gleich = upload.hochladen(max, foto("a"), null, null);
        assertThat(gleich.stand()).isEqualTo(ScanStand.WIRD_GELESEN);
        assertThat(gleich.aenderbar()).isFalse();
        assertThat(gleich.hatVorschau()).isTrue();

        hintergrund();
        ScanDto.Scan fertig = abfrage.scan(max, gleich.id());
        assertThat(fertig.stand()).isEqualTo(ScanStand.FERTIG);
        assertThat(fertig.art()).isEqualTo(LieferantDokumentTyp.LIEFERSCHEIN);
        assertThat(fertig.artName()).isEqualTo("Lieferschein");
        assertThat(fertig.nummer()).isEqualTo("LS-1");
        assertThat(fertig.lieferantId()).isEqualTo(stahlhandel);
        assertThat(fertig.betragBrutto()).as("ohne Recht „Belege sehen“").isNull();
        assertThat(fertig.meldung()).isNull();
        assertThat(dokumentRepository.findByBelegId(gleich.id())).isPresent();
    }

    @Test
    void betragNurMitRechtBelegeSehen() throws Exception {
        darfScannen(true, LieferantDokumentTyp.LIEFERSCHEIN);
        Long id = gelesen(LieferantDokumentTyp.LIEFERSCHEIN, "Unbekannt");
        assertThat(abfrage.scan(max, id).betragBrutto()).isEqualByComparingTo("119.00");
    }

    @Test
    void aehnlicherLieferantIstNurEinVorschlag() throws Exception {
        Long gmbh = lieferant("Stadtwerke Muster GmbH");
        Long inaktiv = lieferant("Stadtwerke-Muster");
        tx.executeWithoutResult(s -> lieferantenRepository.findById(inaktiv).orElseThrow().setIstAktiv(false));
        tx.executeWithoutResult(s -> lieferantenRepository.findById(gmbh).orElseThrow().setIstAktiv(true));

        Long id = gelesen(LieferantDokumentTyp.LIEFERSCHEIN, "STADTWERKE MUSTER");

        ScanDto.Scan scan = abfrage.scan(max, id);
        assertThat(scan.stand()).isEqualTo(ScanStand.LIEFERANT_OFFEN);
        assertThat(scan.lieferantId()).isNull();
        assertThat(scan.gelesenerLieferant()).isEqualTo("STADTWERKE MUSTER");
        assertThat(scan.lieferantVorschlaege()).containsExactly(new ScanDto.Lieferant(gmbh, "Stadtwerke Muster GmbH"));
        assertThat(dokumentRepository.count()).isZero();
        assertThat(abfrage.liste(max, 0, 25).eintraege()).containsExactly(scan);
    }

    @Test
    void artAusserhalbDerRechteWirdSchonBeimHochladenAbgewiesen() {
        erwarte(HttpStatus.FORBIDDEN, () -> upload.hochladen(max, foto("a"), null, "RECHNUNG"));
        assertThatThrownBy(() -> upload.hochladen(max, foto("a"), null, "' OR 1=1 --"))
                .isInstanceOf(UngueltigeEingabeException.class);
        assertThat(belegRepository.count()).isZero();
    }

    @Test
    void mitgeschickteAngabenGeltenAuchOhneKi() throws Exception {
        Long lieferant = lieferant("Stahlhandel Muster");
        doReturn(null).when(vorschauSpy).analyzeFile(any(), anyString());

        Long id = upload.hochladen(max, foto("a"), lieferant, "LIEFERSCHEIN").id();
        hintergrund();

        assertThat(abfrage.scan(max, id).stand()).isEqualTo(ScanStand.FERTIG);
        assertThat(dokumentRepository.findByBelegId(id)).isPresent();
    }

    @Test
    void unbekannterLieferantBeimHochladenWirdIgnoriert() throws Exception {
        assertThat(upload.hochladen(max, foto("a"), 999_999L, null).lieferantId()).isNull();
    }

    @Test
    void ohneKiUndMitMehrerenArtenBleibtDieArtOffen() throws Exception {
        darfScannen(false, LieferantDokumentTyp.LIEFERSCHEIN, LieferantDokumentTyp.RECHNUNG);
        doReturn(null).when(vorschauSpy).analyzeFile(any(), anyString());
        Long id = upload.hochladen(max, foto("a"), null, null).id();
        hintergrund();
        assertThat(abfrage.scan(max, id).stand()).isEqualTo(ScanStand.ART_OFFEN);
    }

    // ===================== Doppelt hochgeladen =====================

    @Test
    void wiederholterUploadErzeugtKeinenZweitenBeleg() throws Exception {
        kiLiest(LieferantDokumentTyp.LIEFERSCHEIN, null);
        Long id = upload.hochladen(max, foto("a"), null, null).id();
        hintergrund();

        assertThat(upload.hochladen(max, foto("a"), null, null).id()).isEqualTo(id);
        assertThat(WARTEND).isEmpty();
        assertThat(upload.hochladen(max, foto("b"), null, null).id()).isNotEqualTo(id);
        assertThat(upload.hochladen(erika, foto("a"), null, null).id()).as("anderer Mitarbeiter").isNotEqualTo(id);
        assertThat(belegRepository.count()).isEqualTo(3);
    }

    @Test
    void nichtAngenommenerZaehltMit_vomBueroVerworfenerNicht() throws Exception {
        Long abgelehnt = gelesen(LieferantDokumentTyp.RECHNUNG, null);
        assertThat(upload.hochladen(max, foto("a"), null, null))
                .returns(abgelehnt, ScanDto.Scan::id).returns(ScanStand.NICHT_ERLAUBT, ScanDto.Scan::stand);

        aendere(abgelehnt, b -> b.setScanAblehnung(null));
        assertThat(upload.hochladen(max, foto("a"), null, null).id()).isNotEqualTo(abgelehnt);
    }

    @Test
    void gleichzeitigeUploadsErgebenEinenBeleg() throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        List<CompletableFuture<Long>> laeufe = java.util.stream.Stream.of(1, 2)
                .map(i -> CompletableFuture.supplyAsync(() -> {
                    try {
                        start.await(5, TimeUnit.SECONDS);
                        return upload.hochladen(max, foto("a"), null, null).id();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                })).toList();

        assertThat(laeufe.get(0).get(20, TimeUnit.SECONDS)).isEqualTo(laeufe.get(1).get(20, TimeUnit.SECONDS));
        assertThat(belegRepository.count()).isEqualTo(1);
    }

    // ===================== Berichtigen =====================

    @Test
    void lieferantNachtragenLegtDasDokumentAn_undEntfernenNimmtEsZurueck() throws Exception {
        Long lieferant = lieferant("Stahlhandel Muster");
        Long id = gelesen(LieferantDokumentTyp.LIEFERSCHEIN, "Unleserlich");

        assertThat(scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", lieferant, "VOLLSTAENDIG")).stand())
                .isEqualTo(ScanStand.FERTIG);
        assertThat(dokumentRepository.findByBelegId(id)).isPresent();

        assertThat(scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", null, "VOLLSTAENDIG")).stand())
                .isEqualTo(ScanStand.LIEFERANT_OFFEN);
        assertThat(dokumentRepository.findByBelegId(id)).isEmpty();
    }

    @Test
    void waehrendDieKiLiestIstNichtsAenderbar() throws Exception {
        kiLiest(LieferantDokumentTyp.LIEFERSCHEIN, null);
        Long id = upload.hochladen(max, foto("a"), null, null).id();

        erwarte(HttpStatus.CONFLICT, () -> scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", null, "VOLLSTAENDIG")));

        hintergrund();
        assertThat(abfrage.scan(max, id).nummer()).isEqualTo("LS-1");
    }

    /** Nach einem Neustart liest niemand mehr; der Scan darf nicht für immer gesperrt sein. */
    @Test
    void haengengebliebenesLesenLaesstSichVonHandAusfuellen() throws Exception {
        Long id = upload.hochladen(max, foto("a"), null, null).id();
        aendere(id, b -> b.setUploadDatum(LocalDateTime.now().minusMinutes(16)));

        assertThat(abfrage.scan(max, id)).returns(ScanStand.ART_OFFEN, ScanDto.Scan::stand)
                .returns(true, ScanDto.Scan::aenderbar);
        assertThat(scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", null, "VOLLSTAENDIG")).stand())
                .isEqualTo(ScanStand.LIEFERANT_OFFEN);
        assertThat(belegRepository.findById(id).orElseThrow().getKiAnalyseStatus())
                .isEqualTo(BelegKiAnalyseStatus.FAILED);
    }

    @Test
    void geprueftFestgeschriebenOderStorniertIstNichtMehrAenderbar() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.LIEFERSCHEIN, null);
        for (Consumer<Beleg> zustand : List.<Consumer<Beleg>>of(b -> b.setStatus(BelegStatus.VALIDIERT),
                b -> b.setFestgeschrieben(true), b -> b.setStorniertDurchBelegId(77L))) {
            aendere(id, zustand);
            assertThat(abfrage.scan(max, id).aenderbar()).isFalse();
            erwarte(HttpStatus.CONFLICT,
                    () -> scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", null, "VOLLSTAENDIG")));
            aendere(id, b -> {
                b.setStatus(BelegStatus.NEU);
                b.setFestgeschrieben(false);
                b.setStorniertDurchBelegId(null);
            });
        }
    }

    @Test
    void ungueltigeEingabenUndFehlendeRechte() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.LIEFERSCHEIN, null);

        erwarte(HttpStatus.FORBIDDEN, () -> scanBearbeitung.aendern(max, id, wahl(id, "RECHNUNG", null, "VOLLSTAENDIG")));
        erwarteEingabefehler(id, wahl(id, null, null, "VOLLSTAENDIG"));
        erwarteEingabefehler(id, wahl(id, "<script>alert(1)</script>", null, "VOLLSTAENDIG"));
        erwarteEingabefehler(id, wahl(id, "LIEFERSCHEIN", null, "HALB"));
        erwarteEingabefehler(id, wahl(id, "LIEFERSCHEIN", null, null));
        erwarteEingabefehler(id, wahl(id, "LIEFERSCHEIN", 0L, "VOLLSTAENDIG"));
        assertThatThrownBy(() -> scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", 999_999L, "VOLLSTAENDIG")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ohneBelegRechtKeinDokumentEinerAnderenArt() throws Exception {
        darfScannen(true, LieferantDokumentTyp.BELEG);
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, null);
        darfScannen(true, LieferantDokumentTyp.LIEFERSCHEIN);

        assertThat(abfrage.scan(max, id).aenderbar()).isFalse();
        erwarte(HttpStatus.FORBIDDEN,
                () -> scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", null, "VOLLSTAENDIG")));
    }

    @Test
    void ohneScanrechtIstAllesGesperrtAusserDieRechteAbfrage() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, null);
        darfScannen(false);

        assertThat(abfrage.rechte(max)).isEqualTo(new ScanDto.Rechte(false, List.of(), false, 0));
        erwarte(HttpStatus.FORBIDDEN, () -> upload.hochladen(max, foto("b"), null, null));
        erwarte(HttpStatus.FORBIDDEN, () -> abfrage.liste(max, 0, 25));
        erwarte(HttpStatus.FORBIDDEN, () -> abfrage.scan(max, id));
        erwarte(HttpStatus.FORBIDDEN, () -> scanBearbeitung.gesehen(max, id));
        erwarte(HttpStatus.FORBIDDEN,
                () -> scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", null, "VOLLSTAENDIG")));
    }

    @Test
    void fremdeUndVomBueroVerworfeneGibtEsNicht() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.LIEFERSCHEIN, null);
        erwarteNichtGefunden(erika, id);
        erwarteNichtGefunden(max, 999_999L);

        aendere(id, b -> b.setStatus(BelegStatus.VERWORFEN));
        erwarteNichtGefunden(max, id);
        assertThat(abfrage.liste(max, 0, 25).eintraege()).isEmpty();
    }

    /** Das Handy hat den Scan geladen, danach hat das Büro ihn zugeordnet. */
    @Test
    void veralteterStandVomHandyUeberschreibtDasBueroNicht() throws Exception {
        Long lieferant = lieferant("Stahlhandel Muster");
        Long id = gelesen(LieferantDokumentTyp.LIEFERSCHEIN, "Unleserlich");
        ScanDto.Aendern alt = new ScanDto.Aendern("LIEFERSCHEIN", null, "VOLLSTAENDIG", abfrage.scan(max, id).version());
        BelegDto.UpdateRequest buero = new BelegDto.UpdateRequest();
        buero.setLieferantId(lieferant);
        bearbeitung.aendern(id, buero, null);

        assertThatThrownBy(() -> scanBearbeitung.aendern(max, id, alt))
                .isInstanceOfSatisfying(ResponseStatusException.class, f -> {
                    assertThat(f.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(f.getReason()).isEqualTo(
                            "Der Eintrag wurde inzwischen geändert. Bitte sieh ihn dir noch einmal an.");
                });
        assertThat(abfrage.scan(max, id).lieferantId()).isEqualTo(lieferant);
        erwarteEingabefehler(id, new ScanDto.Aendern("LIEFERSCHEIN", null, "VOLLSTAENDIG", null));
    }

    @Test
    void antwortTraegtDieNeueVersion_soGehtDieNaechsteAenderungDurch() throws Exception {
        Long lieferant = lieferant("Stahlhandel Muster");
        Long id = gelesen(LieferantDokumentTyp.LIEFERSCHEIN, "Unleserlich");

        ScanDto.Scan erste = scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", lieferant, "VOLLSTAENDIG"));

        assertThat(erste.version()).isEqualTo(abfrage.scan(max, id).version());
        scanBearbeitung.aendern(max, id, new ScanDto.Aendern("LIEFERSCHEIN", null, "VOLLSTAENDIG", erste.version()));
        assertThat(abfrage.scan(max, id).lieferantId()).isNull();
    }

    // ===================== Nur Teile für die Firma =====================

    @Test
    void nurTeile_liestPositionenImHintergrundNach() throws Exception {
        darfScannen(true, LieferantDokumentTyp.BELEG);
        Long id = gelesen(LieferantDokumentTyp.BELEG, null);
        doReturn("{\"positionen\":[{\"beschreibung\":\"Schrauben\",\"betragBrutto\":5}]}").when(kiAufrufSpy)
                .rufKiMitPrompt(any(), anyString(), anyString());

        ScanDto.Scan scan = scanBearbeitung.aendern(max, id, wahl(id, "BELEG", null, "TEILWEISE"));
        assertThat(scan.stand()).isEqualTo(ScanStand.WIRD_GELESEN);
        erwarte(HttpStatus.CONFLICT, () -> scanBearbeitung.aendern(max, id, wahl(id, "BELEG", null, "VOLLSTAENDIG")));

        hintergrund();
        assertThat(abfrage.scan(max, id).stand()).isEqualTo(ScanStand.POSITIONEN_OFFEN);
        verify(belegSplitService).speicherePositionen(any(), argThat(p -> p.size() == 1));
        assertThat(belegRepository.findById(id).orElseThrow().getKiAnalyseStatus()).isEqualTo(BelegKiAnalyseStatus.DONE);

        // Nur ein Wechsel startet das Lesen; andere Angaben am selben Scan nicht.
        scanBearbeitung.aendern(max, id, wahl(id, "RECHNUNG", null, "TEILWEISE"));
        assertThat(WARTEND).isEmpty();
    }

    /** Das Büro hat den Beleg geprüft, während die KI noch las: Ihr spätes Ergebnis ändert nichts mehr. */
    @Test
    void nurTeile_spaetesErgebnisUeberschreibtNichts() throws Exception {
        darfScannen(true, LieferantDokumentTyp.BELEG);
        Long id = gelesen(LieferantDokumentTyp.BELEG, null);
        org.mockito.Mockito.doAnswer(aufruf -> {
            aendere(id, b -> b.setStatus(BelegStatus.VALIDIERT));
            return "{\"positionen\":[{\"betragBrutto\":5}]}";
        }).when(kiAufrufSpy).rufKiMitPrompt(any(), anyString(), anyString());
        scanBearbeitung.aendern(max, id, wahl(id, "BELEG", null, "TEILWEISE"));
        hintergrund();

        verify(belegSplitService, never()).speicherePositionen(any(), any());
        assertThat(abfrage.scan(max, id).stand()).isEqualTo(ScanStand.GEPRUEFT);
    }

    /** Geprüft, bevor das Lesen überhaupt anfing: Der Scan darf nicht auf „wird gelesen“ hängen bleiben. */
    @Test
    void nurTeile_vorDemLesenGeprueftFragtDieKiNicht() throws Exception {
        darfScannen(true, LieferantDokumentTyp.BELEG);
        Long id = gelesen(LieferantDokumentTyp.BELEG, null);
        scanBearbeitung.aendern(max, id, wahl(id, "BELEG", null, "TEILWEISE"));
        aendere(id, b -> b.setStatus(BelegStatus.VALIDIERT));
        hintergrund();

        verify(kiAufrufSpy, never()).rufKiMitPrompt(any(), anyString(), anyString());
        assertThat(abfrage.scan(max, id).stand()).isEqualTo(ScanStand.GEPRUEFT);
    }

    @Test
    void nurTeile_nichtFuerLieferscheineUndNurMitBelegRecht() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.LIEFERSCHEIN, null);
        erwarteEingabefehler(id, wahl(id, "LIEFERSCHEIN", null, "TEILWEISE"));

        darfScannen(false, LieferantDokumentTyp.LIEFERSCHEIN, LieferantDokumentTyp.RECHNUNG);
        erwarte(HttpStatus.FORBIDDEN, () -> scanBearbeitung.aendern(max, id, wahl(id, "RECHNUNG", null, "TEILWEISE")));
        verifyNoInteractions(belegSplitService);
    }

    // ===================== Liste =====================

    @Test
    void listeIstSeitenweiseUndNeuesteZuerst() throws Exception {
        LocalDateTime zeit = LocalDateTime.of(2026, 9, 1, 8, 0);
        List<Long> ids = new java.util.ArrayList<>();
        for (String inhalt : List.of("a", "b", "c")) {
            Long id = upload.hochladen(max, foto(inhalt), null, null).id();
            aendere(id, b -> b.setUploadDatum(zeit));
            ids.add(id);
        }
        upload.hochladen(erika, foto("x"), null, null);

        ScanDto.Liste erste = abfrage.liste(max, 0, 2);
        assertThat(erste.eintraege()).extracting(ScanDto.Scan::id).containsExactly(ids.get(2), ids.get(1));
        assertThat(erste.hatMehr()).isTrue();
        ScanDto.Liste zweite = abfrage.liste(max, 1, 2);
        assertThat(zweite.eintraege()).extracting(ScanDto.Scan::id).containsExactly(ids.get(0));
        assertThat(zweite.hatMehr()).isFalse();
        assertThat(abfrage.liste(max, -5, 100_000).eintraege()).hasSize(3);
    }

    @Test
    @DisplayName("Lieferantenvorschläge laden die Stammdaten einmal je Antwort")
    void vorschlaegeInEinemRutsch() throws Exception {
        Long l = lieferant("Stadtwerke Muster GmbH");
        tx.executeWithoutResult(s -> lieferantenRepository.findById(l).orElseThrow().setIstAktiv(true));
        for (String inhalt : List.of("a", "b", "c")) {
            kiLiest(LieferantDokumentTyp.LIEFERSCHEIN, "Stadtwerke Muster");
            upload.hochladen(max, foto(inhalt), null, null);
        }
        hintergrund();
        var statistik = em.getEntityManagerFactory().unwrap(org.hibernate.SessionFactory.class).getStatistics();
        statistik.setStatisticsEnabled(true);
        statistik.clear();

        assertThat(abfrage.liste(max, 0, 25).eintraege()).hasSize(3)
                .allSatisfy(s -> assertThat(s.lieferantVorschlaege()).hasSize(1));

        // Belege, Lieferanten und der Schalter der Wareneingangskontrolle, unabhängig von der Zahl der Scans
        assertThat(statistik.getPrepareStatementCount()).isLessThanOrEqualTo(3);
    }
}
