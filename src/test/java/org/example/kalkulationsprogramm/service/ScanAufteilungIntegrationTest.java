package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;

import java.math.BigDecimal;
import java.util.List;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.service.scan.ScanStand;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** „Nur Teile für die Firma“ mit echter Berechnung: Welcher Betrag zählt, bevor jemand etwas angehakt hat? */
class ScanAufteilungIntegrationTest extends ScanAblaufTestBasis {

    private static final BigDecimal VOLL = new BigDecimal("119.00");

    @Autowired private BelegPositionRepository positionen;
    @Autowired private BelegKostenstellenAnteilRepository anteile;

    @BeforeEach
    void echteAufteilung() {
        BelegSplitService echt = new BelegSplitService(belegRepository, positionen, new MwstRechnerService(), anteile,
                schreibschutz);
        doAnswer(i -> {
            echt.recomputeFirmaSummen(i.<Beleg>getArgument(0));
            return null;
        }).when(belegSplitService).recomputeFirmaSummen(any());
        doAnswer(i -> {
            echt.speicherePositionen(i.getArgument(0), i.getArgument(1));
            return null;
        }).when(belegSplitService).speicherePositionen(any(), any());
        doAnswer(i -> echt.aktualisiereAuswahl(i.getArgument(0), i.getArgument(1)))
                .when(belegSplitService).aktualisiereAuswahl(any(), any());
        darfScannen(true, LieferantDokumentTyp.BELEG);
    }

    @AfterEach
    void positionenEntfernen() {
        tx.executeWithoutResult(s -> positionen.deleteAll());
    }

    @Test
    void nurTeile_ohneKiBleibtDerScanBearbeitbar_undDerVolleBetragZaehlt() throws Exception {
        lieferant("Stahlhandel Muster");
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, "Stahlhandel Muster");
        kiLiestPositionen(null);

        scanBearbeitung.aendern(max, id, wahl(id, "RECHNUNG", lieferantVon(id), "TEILWEISE"));
        betraegeVoll(id, false);
        hintergrund();

        assertThat(abfrage.scan(max, id)).returns(ScanStand.POSITIONEN_OFFEN, ScanDto.Scan::stand)
                .returns(true, ScanDto.Scan::aenderbar).returns(false, ScanDto.Scan::positionenGelesen);
        betraegeVoll(id, false);

        BelegDto.UpdateRequest geprueft = new BelegDto.UpdateRequest();
        geprueft.setStatus("VALIDIERT");
        bearbeitung.aendern(id, geprueft, null);
        betraegeVoll(id, true);
    }

    @Test
    void gelesenAberNochNichtsAngehakt_zaehltVoll_bewussteLeereAuswahlNull() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.BELEG, null);
        kiLiestPositionen("{\"positionen\":[{\"beschreibung\":\"Schrauben\",\"betragBrutto\":5}]}");
        scanBearbeitung.aendern(max, id, wahl(id, "BELEG", null, "TEILWEISE"));
        hintergrund();

        assertThat(abfrage.scan(max, id).positionenGelesen()).isTrue();
        assertThat(abfrage.liste(max, 0, 25).eintraege()).singleElement()
                .returns(true, ScanDto.Scan::positionenGelesen);
        assertThat(gespeichert(id).getBuchungsbetragBrutto()).isEqualByComparingTo(VOLL);

        Long position = positionen.findByBelegIdOrderBySortierungAsc(id).getFirst().getId();
        bearbeitung.setzePositionsAuswahl(id, List.of(position));
        assertThat(gespeichert(id).getBuchungsbetragBrutto()).isEqualByComparingTo("5.00");
        bearbeitung.setzePositionsAuswahl(id, List.of());
        assertThat(gespeichert(id).getBuchungsbetragBrutto()).isEqualByComparingTo("0.00");
    }

    /** Ist die Auswahl am Handy nicht zu sehen, schickt es die gespeicherte Aufteilung unverändert mit. */
    @Test
    void unveraenderteAufteilungBrauchtKeinRecht_undEinLieferscheinIstImmerGanz() throws Exception {
        Long id = gelesen(LieferantDokumentTyp.RECHNUNG, null);
        kiLiestPositionen(null);
        scanBearbeitung.aendern(max, id, wahl(id, "RECHNUNG", null, "TEILWEISE"));
        hintergrund();
        darfScannen(false, LieferantDokumentTyp.LIEFERSCHEIN, LieferantDokumentTyp.RECHNUNG);

        assertThat(scanBearbeitung.aendern(max, id, wahl(id, "RECHNUNG", null, "TEILWEISE")).aufteilung().name())
                .isEqualTo("TEILWEISE");
        assertThat(scanBearbeitung.aendern(max, id, wahl(id, "LIEFERSCHEIN", null, "TEILWEISE")).aufteilung().name())
                .isEqualTo("VOLLSTAENDIG");
    }

    private void kiLiestPositionen(String json) {
        doReturn(json).when(kiAufrufSpy).rufKiMitPrompt(any(), anyString(), anyString());
    }

    private Long lieferantVon(Long id) {
        return abfrage.scan(max, id).lieferantId();
    }

    private Beleg gespeichert(Long id) {
        return belegRepository.findById(id).orElseThrow();
    }

    /** Beleg (Kasse, DATEV) und Dokument beim Lieferanten (KettenStand) rechnen mit dem ganzen Papier. */
    private void betraegeVoll(Long id, boolean geprueft) {
        Beleg beleg = gespeichert(id);
        assertThat(beleg.getBetragFirmaBrutto()).isNull();
        assertThat(beleg.getBetragFirmaNetto()).isNull();
        assertThat(beleg.getBetragFirmaMwst()).isNull();
        assertThat(beleg.getBuchungsbetragBrutto()).isEqualByComparingTo(VOLL);
        if (!geprueft) {
            assertThat(dokumentRepository.findByBelegId(id)).isEmpty();
            return;
        }
        tx.executeWithoutResult(s -> {
            LieferantGeschaeftsdokument daten = dokumentRepository.findByBelegId(id).orElseThrow().getGeschaeftsdaten();
            assertThat(daten.getBetragBrutto()).isEqualByComparingTo(VOLL);
            assertThat(daten.getBetragNetto()).isEqualByComparingTo("100.00");
        });
    }
}
