package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/** Belegscanner: Aus der KI-Auslesung bzw. dem Prüf-Fenster entsteht das Lieferanten-Dokument und findet seine Kette. */
class BelegscannerZuordnungIntegrationTest extends BelegKettenTestBasis {

    @Test
    void mitLieferantEntstehtLieferantenDokumentAmLieferschein() {
        Long[] ids = lieferantMitLieferschein();
        Long belegId = beleg(ids[0]);
        doReturn(kiRechnung()).when(vorschauSpy).analyzeFile(any(), anyString());

        belegKiAnalyseService.analysiereBelegAsync(belegId);
        assertThat(dokumentRepository.findByBelegId(belegId)).isEmpty();
        aendern(belegId, r -> { });

        tx.executeWithoutResult(status -> {
            assertThat(belegRepository.findById(belegId).orElseThrow().getKiAnalyseStatus())
                    .isEqualTo(BelegKiAnalyseStatus.DONE);
            LieferantDokument neu = dokumentRepository.findByBelegId(belegId).orElseThrow();
            assertThat(neu.getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            assertThat(neu.getVerknuepfteDokumente()).extracting(LieferantDokument::getId).containsExactly(ids[1]);
        });
    }

    @Test
    void fehlerBeimEinordnenVerwirftDieKiAuslesungNicht() {
        Long[] ids = lieferantMitLieferschein();
        Long belegId = beleg(ids[0]);
        doReturn(kiRechnung()).when(vorschauSpy).analyzeFile(any(), anyString());
        doThrow(new IllegalStateException("Abgleich kaputt")).when(verknuepfungSpy).performRelink(any());

        belegKiAnalyseService.analysiereBelegAsync(belegId);
        assertThat(dokumentRepository.findByBelegId(belegId)).isEmpty();
        aendern(belegId, r -> { });

        tx.executeWithoutResult(status -> {
            Beleg beleg = belegRepository.findById(belegId).orElseThrow();
            assertThat(beleg.getKiAnalyseStatus()).isEqualTo(BelegKiAnalyseStatus.DONE);
            assertThat(beleg.getBelegNummer()).isEqualTo("RE-33000777");
            // Das Lieferanten-Dokument ist gespeichert, nur noch nicht eingeordnet
            LieferantDokument neu = dokumentRepository.findByBelegId(belegId).orElseThrow();
            assertThat(neu.getVerknuepfteDokumente()).isEmpty();
        });
    }

    @Test
    void lieferantImPruefDialogGesetzt_lieferantenDokumentEntstehtUndFindetLieferschein() throws Exception {
        Long[] ids = lieferantMitLieferschein();
        // KI hat eine Rechnung erkannt, aber keinen Lieferanten gefunden
        String kiJson = JsonMapper.builderWithJackson2Defaults()
                .findAndAddModules()
                .build().writeValueAsString(kiRechnung());
        Long ohneLieferant = beleg(null);
        Long belegId = tx.execute(status -> {
            Beleg beleg = belegRepository.findById(ohneLieferant).orElseThrow();
            beleg.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
            beleg.setBelegNummer("RE-33000777");
            beleg.setBelegDatum(LocalDate.of(2026, 6, 10));
            beleg.setKiExtraktionJson(kiJson);
            return belegRepository.saveAndFlush(beleg).getId();
        });

        BelegDto.UpdateRequest req = new BelegDto.UpdateRequest();
        req.setStatus("VALIDIERT");
        req.setLieferantId(ids[0]);
        bearbeitung.aendern(belegId, req, null);

        tx.executeWithoutResult(status -> {
            LieferantDokument neu = dokumentRepository.findByBelegId(belegId).orElseThrow();
            assertThat(neu.getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            assertThat(neu.getLieferant().getId()).isEqualTo(ids[0]);
            assertThat(neu.getGeschaeftsdaten().getReferenzNummer()).isEqualTo("LS-31000555");
            assertThat(neu.getVerknuepfteDokumente()).extracting(LieferantDokument::getId).containsExactly(ids[1]);
        });

        // Erneutes Speichern im Dialog legt nichts doppelt an
        bearbeitung.aendern(belegId, req, null);
        tx.executeWithoutResult(status -> assertThat(dokumentRepository.findAll()).hasSize(2));
    }

    @Test
    void mwstSatzImPruefDialogKorrigiertUndDannLieferantGewaehlt_eingangsrechnungEntsteht() {
        Long[] ids = lieferantMitLieferschein();
        Long ohneLieferant = beleg(null);
        var ki = kiRechnung();
        ki.setMwstSatz(new BigDecimal("0.19"));
        doReturn(ki).when(vorschauSpy).analyzeFile(any(), anyString());
        belegKiAnalyseService.analysiereBelegAsync(ohneLieferant);

        BelegDto.UpdateRequest satz = new BelegDto.UpdateRequest();
        satz.setMwstSatz(new BigDecimal("19"));
        bearbeitung.aendern(ohneLieferant, satz, null);
        BelegDto.UpdateRequest lieferant = new BelegDto.UpdateRequest();
        lieferant.setStatus("VALIDIERT");
        lieferant.setLieferantId(ids[0]);
        bearbeitung.aendern(ohneLieferant, lieferant, null);

        tx.executeWithoutResult(status -> {
            assertThat(belegRepository.findById(ohneLieferant).orElseThrow().getMwstSatz()).isEqualByComparingTo("19");
            // Vor der Umrechnung sprengte 19 die Spalte numeric(5,4), und die Rechnung fehlte still.
            LieferantDokument neu = dokumentRepository.findByBelegId(ohneLieferant).orElseThrow();
            assertThat(neu.getGeschaeftsdaten().getMwstSatz()).isEqualByComparingTo("0.19");
        });
    }

    /** Der gemeldete Fehler: „noch nicht bezahlt“ ging verloren, wenn der Lieferant im selben Speichern kam. */
    @Test
    void lieferantUndNochNichtBezahltInEinemSpeichern_stehtInOffenePosten() {
        Long[] ids = lieferantMitLieferschein();
        Long belegId = beleg(null);
        var ki = kiRechnung();
        ki.setBereitsGezahlt(true); // die KI liegt falsch, die Auswahl im Prüf-Fenster zählt
        doReturn(ki).when(vorschauSpy).analyzeFile(any(), anyString());
        belegKiAnalyseService.analysiereBelegAsync(belegId);

        BelegDto.UpdateRequest req = new BelegDto.UpdateRequest();
        req.setStatus("VALIDIERT");
        req.setLieferantId(ids[0]);
        req.setZahlungsstatus("OFFEN");
        bearbeitung.aendern(belegId, req, null);

        tx.executeWithoutResult(status -> assertThat(geschaeftsdokumentRepository.findAllOffeneEingangsrechnungen())
                .extracting(LieferantGeschaeftsdokument::getDokumentNummer).containsExactly("RE-33000777"));
    }
}
