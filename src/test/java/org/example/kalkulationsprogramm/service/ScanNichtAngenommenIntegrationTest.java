package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ScanAblehnung;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.service.scan.ScanStand;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Handy-Scans einer Art, die der Mitarbeiter nicht scannen darf (Issue #627): Meldung, „falsch erkannt“, wegtippen. */
class ScanNichtAngenommenIntegrationTest extends ScanAblaufTestBasis {

    @Test
    void nichtErlaubteArt_zeigtMeldungAberKeineInhalte() throws Exception {
        darfScannen(true, LieferantDokumentTyp.LIEFERSCHEIN);
        lieferant("Stahlhandel Muster");
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, "Stahlhandel Muster");

        ScanDto.Scan scan = abfrage.scan(max, id);
        assertThat(scan.stand()).isEqualTo(ScanStand.NICHT_ERLAUBT);
        assertThat(scan.meldung()).isEqualTo(
                "Das ist eine Rechnung. Rechnungen darfst du nicht scannen. Wende dich an deinen Administrator.");
        assertThat(scan.artName()).isEqualTo("Rechnung");
        assertThat(scan.aenderbar()).isTrue();
        assertThat(scan).extracting(ScanDto.Scan::nummer, ScanDto.Scan::datum, ScanDto.Scan::betragBrutto,
                ScanDto.Scan::lieferantId, ScanDto.Scan::lieferantName, ScanDto.Scan::gelesenerLieferant)
                .containsOnlyNulls();
        assertThat(scan.lieferantVorschlaege()).isEmpty();
        assertThat(dokumentRepository.count()).isZero();
        verify(kostenkontoService, never()).klassifiziereBeleg(any());
        assertThat(abfrage.rechte(max).nichtAngenommen()).isEqualTo(1);
    }

    @Test
    void falschErkannt_nimmtDenScanWiederAnUndLegtIhnAb() throws Exception {
        lieferant("Stahlhandel Muster");
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, "Stahlhandel Muster");

        ScanDto.Scan scan = scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", null, "VOLLSTAENDIG"));

        assertThat(scan.stand()).isEqualTo(ScanStand.FERTIG);
        assertThat(scan.lieferantName()).as("von der KI erkannt, am Handy vorher nicht sichtbar")
                .isEqualTo("Stahlhandel Muster");
        Beleg beleg = belegRepository.findById(id).orElseThrow();
        assertThat(beleg.getStatus()).isEqualTo(BelegStatus.NEU);
        assertThat(beleg.getScanAblehnung()).isNull();
        assertThat(dokumentRepository.findByBelegId(id)).get()
                .returns(LieferantDokumentTyp.LIEFERSCHEIN, org.example.kalkulationsprogramm.domain.LieferantDokument::getTyp);
        verify(auditService).protokolliereAenderung(any(), argThat(m -> m != null && max.equals(m.getId())),
                argThat(t -> t.contains("Status")), any());
        assertThat(abfrage.rechte(max).nichtAngenommen()).isZero();
    }

    /** Das Handy kennt den Lieferanten nicht und schickt keinen mit; das heißt hier nicht „kein Lieferant“. */
    @Test
    void falschErkannt_ordnetDenGelesenenLieferantenNeuZu() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, "Stahlhandel Muster");
        lieferant("Stahlhandel Muster");

        ScanDto.Scan scan = scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", null, "VOLLSTAENDIG"));

        assertThat(scan.stand()).as("inzwischen angelegt").isEqualTo(ScanStand.FERTIG);
        assertThat(scan.lieferantName()).isEqualTo("Stahlhandel Muster");
        assertThat(dokumentRepository.findByBelegId(id)).isPresent();
        assertThat(scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", null, "VOLLSTAENDIG")).stand())
                .as("angenommen heißt null wieder „kein Lieferant“").isEqualTo(ScanStand.LIEFERANT_OFFEN);
    }

    @Test
    void falschErkannt_ohneEindeutigenLieferantenMitVorschlaegen() throws Exception {
        Long aehnlich = lieferant("Stahlhandel Muster GmbH");
        tx.executeWithoutResult(s -> lieferantenRepository.findById(aehnlich).orElseThrow().setIstAktiv(true));
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, "Stahlhandel Muster");

        ScanDto.Scan scan = scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", null, "VOLLSTAENDIG"));

        assertThat(scan.stand()).isEqualTo(ScanStand.LIEFERANT_OFFEN);
        assertThat(scan.lieferantId()).isNull();
        assertThat(scan.gelesenerLieferant()).isEqualTo("Stahlhandel Muster");
        assertThat(scan.lieferantVorschlaege()).extracting(ScanDto.Lieferant::id).containsExactly(aehnlich);
        assertThat(dokumentRepository.findByBelegId(id)).isEmpty();
    }

    @Test
    void nachFreischaltungLaesstSichDerScanAnnehmen() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, "Stahlhandel Muster");
        assertThat(abfrage.scan(max, id).nachtraeglichErlaubt()).isFalse();

        darfScannen(false, LieferantDokumentTyp.LIEFERSCHEIN, LieferantDokumentTyp.RECHNUNG);

        assertThat(abfrage.scan(max, id)).returns(ScanStand.NICHT_ERLAUBT, ScanDto.Scan::stand)
                .returns(true, ScanDto.Scan::nachtraeglichErlaubt)
                .returns("Das ist eine Rechnung. Du darfst sie jetzt scannen.", ScanDto.Scan::meldung);
        ScanDto.Scan scan = scanBearbeitung.aendern(max, id, wahl(id, "RECHNUNG", null, "VOLLSTAENDIG"));
        assertThat(scan).returns(ScanStand.LIEFERANT_OFFEN, ScanDto.Scan::stand)
                .returns(false, ScanDto.Scan::nachtraeglichErlaubt);
    }

    /** Dieselbe Datei noch einmal, auch nach dem Wegtippen: Es zählen die Rechte von jetzt. */
    @Test
    void erneuterUploadNachFreischaltungNimmtDenScanAn() throws Exception {
        Long lieferant = lieferant("Stahlhandel Muster");
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, null);
        scanBearbeitung.gesehen(max, id);
        darfScannen(false, LieferantDokumentTyp.LIEFERSCHEIN, LieferantDokumentTyp.RECHNUNG);

        ScanDto.Scan scan = upload.hochladen(max, foto("a"), lieferant, null);

        assertThat(scan).returns(id, ScanDto.Scan::id).returns(ScanStand.FERTIG, ScanDto.Scan::stand)
                .returns(lieferant, ScanDto.Scan::lieferantId);
        assertThat(scan.version()).isEqualTo(abfrage.scan(max, id).version());
        // Zur Rechnung in den Bestellungen wird der Scan erst, wenn das Büro ihn geprüft hat.
        assertThat(dokumentRepository.findByBelegId(id)).isEmpty();
        verify(auditService).protokolliereAenderung(any(), argThat(m -> m != null && max.equals(m.getId())),
                argThat(t -> t.contains("Status")), any());
    }

    @Test
    void erneuterUploadMitErlaubterArtNimmtDenScanAn_unbekannterLieferantWirdIgnoriert() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, null);

        ScanDto.Scan scan = upload.hochladen(max, foto("a"), 999_999L, "LIEFERSCHEIN");

        assertThat(scan).returns(id, ScanDto.Scan::id).returns(LieferantDokumentTyp.LIEFERSCHEIN, ScanDto.Scan::art)
                .returns(ScanStand.LIEFERANT_OFFEN, ScanDto.Scan::stand);
    }

    @Test
    void erneuterUploadOhneRechtZeigtDieAblehnungWieder() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, null);
        scanBearbeitung.gesehen(max, id);

        assertThat(upload.hochladen(max, foto("a"), null, null)).returns(id, ScanDto.Scan::id)
                .returns(ScanStand.NICHT_ERLAUBT, ScanDto.Scan::stand);

        assertThat(belegRepository.findById(id).orElseThrow().getScanAblehnung()).isEqualTo(ScanAblehnung.OFFEN);
        assertThat(abfrage.liste(max, 0, 25).eintraege()).hasSize(1);
        assertThat(abfrage.rechte(max).nichtAngenommen()).isEqualTo(1);
    }

    @Test
    void weggetipptVerschwindetAusListeUndHinweis() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, null);

        scanBearbeitung.gesehen(max, id);
        scanBearbeitung.gesehen(max, id);

        assertThat(belegRepository.findById(id).orElseThrow().getScanAblehnung()).isEqualTo(ScanAblehnung.GESEHEN);
        assertThat(abfrage.liste(max, 0, 25).eintraege()).isEmpty();
        assertThat(abfrage.rechte(max).nichtAngenommen()).isZero();
    }

    @Test
    void gesehenNurBeiNichtErlaubt() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.LIEFERSCHEIN, null);
        erwarte(HttpStatus.CONFLICT, () -> scanBearbeitung.gesehen(max, id));
    }
}
