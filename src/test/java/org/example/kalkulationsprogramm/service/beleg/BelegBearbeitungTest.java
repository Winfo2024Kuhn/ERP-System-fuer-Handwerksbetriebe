package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.BelegSplitService;
import org.example.kalkulationsprogramm.service.BelegZuordnungService;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.KassenbuchSchreibschutz;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Prüf-Dialog: Lieferant (erst damit entsteht das Lieferanten-Dokument zur Bestellkette) und MwSt-Satz. */
@ExtendWith(MockitoExtension.class)
class BelegBearbeitungTest {

    @Mock private BelegRepository belegRepository;
    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private SachkontoRepository sachkontoRepository;
    @Mock private KostenstelleRepository kostenstelleRepository;
    @Mock private LieferantDokumentRepository lieferantDokumentRepository;
    @Mock private BelegZuordnungService zuordnungService;
    @Mock private BelegSplitService belegSplitService;
    @Mock private KasseSaldoService kasseSaldoService;
    @Mock private BelegAuditService auditService;
    @Mock private KassenbuchSchreibschutz schreibschutz;
    @Mock private BelegKostenstellenAufteilung kostenstellenAufteilung;
    @Mock private BelegAbfrage abfrage;
    @Mock private BelegMapper mapper;

    @InjectMocks private BelegBearbeitung bearbeitung;

    @Test
    void lieferantSpaeterGesetzt_legtLieferantenDokumentNachDemSpeichernAn() {
        Beleg beleg = new Beleg();
        beleg.setId(11L);
        beleg.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(5L);
        lieferant.setLieferantenname("Muster GmbH");
        when(belegRepository.findById(11L)).thenReturn(Optional.of(beleg));
        when(lieferantenRepository.findById(5L)).thenReturn(Optional.of(lieferant));
        var req = new BelegDto.UpdateRequest();
        req.setLieferantId(5L);

        bearbeitung.aendern(11L, req, null);

        assertThat(beleg.getLieferant()).isSameAs(lieferant);
        verify(zuordnungService).uebernehmeScannerBelegNachCommit(11L);
    }

    @Test
    void lieferantGesetztAberKeinBestellbeleg_legtNichtsAn() {
        Beleg beleg = new Beleg();
        beleg.setId(12L);
        beleg.setDokumentTyp(LieferantDokumentTyp.SONSTIG);
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(5L);
        when(belegRepository.findById(12L)).thenReturn(Optional.of(beleg));
        when(lieferantenRepository.findById(5L)).thenReturn(Optional.of(lieferant));
        var req = new BelegDto.UpdateRequest();
        req.setLieferantId(5L);

        bearbeitung.aendern(12L, req, null);

        // Ohne erkannte Belegart oder ohne Lieferant: nichts anlegen
        beleg.setDokumentTyp(null);
        bearbeitung.aendern(12L, req, null);
        when(lieferantenRepository.findById(6L)).thenReturn(Optional.empty());
        beleg.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        req.setLieferantId(6L);
        bearbeitung.aendern(12L, req, null);
        verify(zuordnungService, never()).uebernehmeScannerBelegNachCommit(any());
    }

    @Test
    void alterDialogSchicktAnteil_stehtAlsProzentAmBelegUndImVerlauf() {
        Beleg beleg = belegMitSatz("7", false);

        bearbeitung.aendern(13L, satz("0.19"), null);

        assertThat(beleg.getMwstSatz()).isEqualByComparingTo("19");
        verify(auditService).protokolliereAenderung(eq(beleg), any(), eq("MwSt-Satz: 7 → 19.00"), any());
    }

    @Test
    void alterDialogSchicktDenselbenSatzAlsAnteil_istKeineAenderung() {
        Beleg beleg = belegMitSatz("19", false);

        bearbeitung.aendern(13L, satz("0.19"), null);

        assertThat(beleg.getMwstSatz()).isEqualByComparingTo("19");
        verify(auditService, never()).protokolliereAenderung(any(), any(), any(), any());
    }

    @Test
    void festgeschriebenerAltbelegBehaeltSeinenSatz() {
        Beleg beleg = belegMitSatz("0.19", true);

        bearbeitung.aendern(13L, satz("0.19"), null);

        assertThat(beleg.getMwstSatz()).isEqualByComparingTo("0.19");
        verify(auditService, never()).protokolliereAenderung(any(), any(), any(), any());
    }

    private Beleg belegMitSatz(String satz, boolean festgeschrieben) {
        Beleg beleg = new Beleg();
        beleg.setId(13L);
        beleg.setMwstSatz(new BigDecimal(satz));
        beleg.setFestgeschrieben(festgeschrieben);
        when(belegRepository.findById(13L)).thenReturn(Optional.of(beleg));
        return beleg;
    }

    private static BelegDto.UpdateRequest satz(String satz) {
        var req = new BelegDto.UpdateRequest();
        req.setMwstSatz(new BigDecimal(satz));
        return req;
    }
}
