package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.function.Consumer;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.service.scan.ScanStand;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Das Büro speichert, während die KI das Bild liest (Issue #627): Der Mensch gewinnt, und der Scan hängt nicht. */
class ScanKonfliktIntegrationTest extends ScanAblaufTestBasis {

    @Test
    void aenderungDesBuerosBleibtUndDerScanIstSofortAusfuellbar() throws Exception {
        Long lieferant = lieferant("Stahlhandel Muster");
        darfScannen(true, LieferantDokumentTyp.LIEFERSCHEIN);

        Long id = gelesenWaehrendDasBueroSpeichert(req -> {
            req.setBelegNummer("BUERO-7");
            req.setBetragBrutto(new BigDecimal("50.00"));
            req.setNotiz("Eilig");
        });

        ScanDto.Scan scan = abfrage.scan(max, id);
        assertThat(scan.stand()).isEqualTo(ScanStand.ART_OFFEN);
        assertThat(scan.aenderbar()).isTrue();
        assertThat(gespeicherterBeleg(id)).returns("BUERO-7", Beleg::getBelegNummer).returns("Eilig", Beleg::getNotiz)
                .returns(null, Beleg::getBetragNetto)
                .satisfies(b -> assertThat(b.getBetragBrutto()).isEqualByComparingTo("50.00"));
        verify(vorschauSpy, times(1)).analyzeFile(any(), anyString());

        assertThat(scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", lieferant, "VOLLSTAENDIG")).stand())
                .isEqualTo(ScanStand.FERTIG);
        assertThat(dokumentRepository.findByBelegId(id)).isPresent();
    }

    @Test
    void vomBueroAbgelegterBelegBehaeltSeinDokument() throws Exception {
        Long lieferant = lieferant("Stahlhandel Muster");
        lieferant("Holzhandel Muster");

        Long id = gelesenWaehrendDasBueroSpeichert(req -> {
            req.setLieferantId(lieferant);
            req.setDokumentTyp("LIEFERSCHEIN");
            req.setBelegNummer("LS-BUERO");
        });

        assertThat(abfrage.scan(max, id)).returns(ScanStand.FERTIG, ScanDto.Scan::stand)
                .returns(lieferant, ScanDto.Scan::lieferantId);
        assertThat(datenZu(id).getDokumentNummer()).isEqualTo("LS-BUERO");
        assertThat(dokumentRepository.count()).isEqualTo(1);
    }

    @Test
    void geprueftBleibtGeprueft() throws Exception {
        Long id = gelesenWaehrendDasBueroSpeichert(req -> {
            req.setBelegNummer("BUERO-7");
            req.setStatus("VALIDIERT");
        });

        assertThat(abfrage.scan(max, id).stand()).isEqualTo(ScanStand.GEPRUEFT);
        assertThat(gespeicherterBeleg(id)).returns("BUERO-7", Beleg::getBelegNummer)
                .returns(BelegStatus.VALIDIERT, Beleg::getStatus);
    }

    /** Das Büro hat gespeichert, also wartet niemand mehr auf die KI: kein Fehlertext, nichts Gelesenes. */
    @Test
    void speichernWaehrendDesLesensBeendetEsOhneFehlertext() throws Exception {
        Long id = gelesenWaehrendDasBueroSpeichert(req -> req.setBetragBrutto(new BigDecimal("191.00")));

        assertThat(gespeicherterBeleg(id)).returns(BelegKiAnalyseStatus.DONE, Beleg::getKiAnalyseStatus)
                .returns(null, Beleg::getKiFehlerText).returns(null, Beleg::getBelegNummer)
                .satisfies(b -> assertThat(b.getBetragBrutto()).isEqualByComparingTo("191.00"));
    }

    @Test
    void speichernVorDemLesen_dieKiLiestNichtMehr() throws Exception {
        Long id = upload.hochladen(max, foto("vorher"), null, null).id();
        speichern(id, req -> req.setBetragBrutto(new BigDecimal("191.00")));
        assertThat(gespeicherterBeleg(id).getKiAnalyseStatus()).isEqualTo(BelegKiAnalyseStatus.DONE);

        hintergrund();

        verify(vorschauSpy, never()).analyzeFile(any(), anyString());
        assertThat(gespeicherterBeleg(id)).returns(BelegKiAnalyseStatus.DONE, Beleg::getKiAnalyseStatus)
                .returns(null, Beleg::getKiFehlerText)
                .satisfies(b -> assertThat(b.getBetragBrutto()).isEqualByComparingTo("191.00"));
    }

    @Test
    void verworfenVorDemLesen_bleibtUngelesen() throws Exception {
        Long id = upload.hochladen(max, foto("verworfen"), null, null).id();
        bearbeitung.verwerfen(id, "Fehlscan", null);

        hintergrund();

        verify(vorschauSpy, never()).analyzeFile(any(), anyString());
        assertThat(gespeicherterBeleg(id)).returns(BelegKiAnalyseStatus.DONE, Beleg::getKiAnalyseStatus)
                .returns(BelegStatus.VERWORFEN, Beleg::getStatus);
    }

    @Test
    void letzterAuswegSetztNurOffenesLesenUndLaesstDenVersionszaehlerStehen() throws Exception {
        Long id = upload.hochladen(max, foto("offen"), null, null).id();
        Long version = gespeicherterBeleg(id).getVersion();

        assertThat(tx.<Integer>execute(s -> belegRepository.beendeOffenesLesen(id, "Grund"))).isEqualTo(1);
        assertThat(tx.<Integer>execute(s -> belegRepository.beendeOffenesLesen(id, "Noch einer"))).isZero();

        assertThat(gespeicherterBeleg(id)).returns(version, Beleg::getVersion).returns("Grund", Beleg::getKiFehlerText);
        assertThat(abfrage.scan(max, id).stand()).isEqualTo(ScanStand.ART_OFFEN);
    }

    /** Die KI liest im selben Thread; das Büro speichert deshalb ausdrücklich in einer eigenen Transaktion. */
    private Long gelesenWaehrendDasBueroSpeichert(Consumer<BelegDto.UpdateRequest> felder) throws Exception {
        TransactionTemplate buero = new TransactionTemplate(tx.getTransactionManager());
        buero.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Long[] id = new Long[1];
        doAnswer(aufruf -> {
            buero.executeWithoutResult(s -> speichern(id[0], felder));
            return LieferantDokumentDto.AnalyzeResponse.builder().dokumentTyp(LieferantDokumentTyp.RECHNUNG)
                    .dokumentNummer("KI-1").betragNetto(new BigDecimal("100.00")).betragBrutto(new BigDecimal("119.00"))
                    .lieferantName("Holzhandel Muster").build();
        }).when(vorschauSpy).analyzeFile(any(), anyString());
        id[0] = upload.hochladen(max, foto("konflikt"), null, null).id();
        hintergrund();
        return id[0];
    }

    private Beleg gespeicherterBeleg(Long id) {
        return belegRepository.findById(id).orElseThrow();
    }
}
