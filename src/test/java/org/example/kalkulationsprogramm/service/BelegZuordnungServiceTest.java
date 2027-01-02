package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.service.dokumentanalyse.BelegVerknuepfung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;


@ExtendWith(MockitoExtension.class)
class BelegZuordnungServiceTest {

    @Mock private DokumentAnalyseService analyseService;
    @Mock private BelegVerknuepfung verknuepfung;
    @Mock private LieferantDokumentRepository dokumentRepository;

    private BelegZuordnungService service;
    private Lieferanten lieferant;

    @BeforeEach
    void setUp() {
        // Ohne laufende Transaktion führt der Service "nach dem Commit" sofort aus.
        service = new BelegZuordnungService(analyseService, verknuepfung, dokumentRepository,
                mock(PlatformTransactionManager.class), Runnable::run);
        lieferant = new Lieferanten();
        lieferant.setId(4L);
        lieferant.setLieferantenname("Muster GmbH");
    }

    @Test
    void ordneEinVerknuepftNurMitLieferantUndGeschaeftsdaten() {
        LieferantDokument ohneDaten = new LieferantDokument();
        ohneDaten.setLieferant(lieferant);
        LieferantDokument ohneLieferant = new LieferantDokument();
        ohneLieferant.setGeschaeftsdaten(new LieferantGeschaeftsdokument());
        LieferantDokument vollstaendig = new LieferantDokument();
        vollstaendig.setId(3L);
        vollstaendig.setLieferant(lieferant);
        vollstaendig.setGeschaeftsdaten(new LieferantGeschaeftsdokument());
        when(dokumentRepository.findById(3L)).thenReturn(Optional.of(vollstaendig));

        service.ordneEin(null);
        service.ordneEin(ohneDaten);
        service.ordneEin(ohneLieferant);
        service.ordneEin(vollstaendig);

        verify(verknuepfung).performRelink(vollstaendig);
        verify(verknuepfung, never()).performRelink(ohneDaten);
        verify(verknuepfung, never()).performRelink(ohneLieferant);
    }

    @Test
    void fehlerBeimEinordnenWirdNurProtokolliert() {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(3L);
        dokument.setLieferant(lieferant);
        dokument.setGeschaeftsdaten(new LieferantGeschaeftsdokument());
        when(dokumentRepository.findById(3L)).thenReturn(Optional.of(dokument));
        doThrow(new IllegalStateException("kaputt")).when(verknuepfung).performRelink(dokument);

        service.ordneEin(dokument);

        verify(verknuepfung).performRelink(dokument);
    }

    @Test
    void mitLaufenderTransaktionErstNachDemCommit() {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(3L);
        dokument.setLieferant(lieferant);
        dokument.setGeschaeftsdaten(new LieferantGeschaeftsdokument());
        when(dokumentRepository.findById(3L)).thenReturn(Optional.of(dokument));
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.ordneEin(dokument);
            // Während der Transaktion des Aufrufers passiert nichts – sie kann nicht rollback-only werden
            verify(verknuepfung, never()).performRelink(any());

            org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()
                    .forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
            verify(verknuepfung).performRelink(dokument);
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void analyseNachDemHochladen() {
        service.analysiereUndOrdneEinNachCommit(55L);
        service.analysiereUndOrdneEinNachCommit(null);

        ArgumentCaptor<LieferantDokument> verweis = ArgumentCaptor.forClass(LieferantDokument.class);
        verify(analyseService).analysiereDokument(verweis.capture());
        assertThat(verweis.getValue().getId()).isEqualTo(55L);
    }
}
