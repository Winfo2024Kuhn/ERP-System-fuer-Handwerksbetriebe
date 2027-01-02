package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ScanAblehnung;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegKette;
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentVorschau;
import org.example.kalkulationsprogramm.service.scan.LieferantVorschlaege;
import org.example.kalkulationsprogramm.service.scan.ScanAnnahme;
import org.example.kalkulationsprogramm.service.scan.ScanRechte;
import org.example.kalkulationsprogramm.service.scan.ScanZugriff;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Auslesen eines Handy-Scans: Rechte vor Kontierung und Ablage, und was ohne KI passiert (Issue #627). */
class BelegKiAnalyseScanTest {

    private static final String NICHT_AUSGELESEN =
            "Der Beleg ließ sich nicht automatisch auslesen. Bitte trage die Angaben von Hand ein.";

    private final BelegRepository belege = mock(BelegRepository.class);
    private final LieferantenRepository lieferanten = mock(LieferantenRepository.class);
    private final DokumentVorschau ki = mock(DokumentVorschau.class);
    private final BelegKette kette = mock(BelegKette.class);
    private final BelegKiKostenkontoService kontierung = mock(BelegKiKostenkontoService.class);
    private final BelegAuditService protokoll = mock(BelegAuditService.class);
    private final ScanZugriff zugriff = mock(ScanZugriff.class);
    private final PlatformTransactionManager transaktionen = mock(PlatformTransactionManager.class);
    private final BelegKiAnalyseService service = new BelegKiAnalyseService(belege, lieferanten, ki, kette, kontierung,
            mock(BelegSplitService.class), protokoll, JsonMapper.builderWithJackson2Defaults().build(),
            mock(BelegPositionenLeser.class), new ScanAnnahme(zugriff, new LieferantVorschlaege(lieferanten)),
            new TransactionTemplate(transaktionen));
    private final Beleg beleg = new Beleg();

    @BeforeEach
    void vorbereiten() {
        ReflectionTestUtils.setField(service, "uploadPath", "uploads");
        Mitarbeiter max = new Mitarbeiter();
        max.setId(7L);
        beleg.setId(40L);
        beleg.setUploadedBy(max);
        beleg.setGespeicherterDateiname("uuid_scan.jpg");
        beleg.setOriginalDateiname("scan.jpg");
        when(belege.findById(40L)).thenReturn(Optional.of(beleg));
        when(lieferanten.findByLieferantennameIgnoreCase(anyString())).thenReturn(Optional.empty());
        darfScannen(LieferantDokumentTyp.LIEFERSCHEIN);
    }

    @Test
    void nichtErlaubteArt_wirdVerworfenOhneKontierungUndOhneDokument() {
        kiLiest(LieferantDokumentTyp.RECHNUNG);

        service.analysiereBelegAsync(40L);

        assertThat(beleg.getStatus()).isEqualTo(BelegStatus.VERWORFEN);
        assertThat(beleg.getScanAblehnung()).isEqualTo(ScanAblehnung.OFFEN);
        assertThat(beleg.getKiAnalyseStatus()).isEqualTo(BelegKiAnalyseStatus.DONE);
        assertThat(beleg.getGespeicherterDateiname()).isEqualTo("uuid_scan.jpg");
        verify(protokoll).protokolliereVerwerfen(same(beleg), any(), argThat(g -> g.contains("Rechnungen")), isNull());
        verifyNoInteractions(kontierung, kette);
    }

    @Test
    void erlaubteArtGehtInDieKette() {
        kiLiest(LieferantDokumentTyp.LIEFERSCHEIN);

        service.analysiereBelegAsync(40L);

        assertThat(beleg.getStatus()).isEqualTo(BelegStatus.NEU);
        assertThat(beleg.getScanAblehnung()).isNull();
        verify(belege).findByIdZumAendern(40L);
        verify(kette).nachAuslesung(same(beleg), any());
    }

    @Test
    void mitgeschickteArtSchlaegtDieLesung() {
        beleg.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        kiLiest(LieferantDokumentTyp.RECHNUNG);

        service.analysiereBelegAsync(40L);

        assertThat(beleg.getDokumentTyp()).isEqualTo(LieferantDokumentTyp.LIEFERSCHEIN);
        assertThat(beleg.getStatus()).isEqualTo(BelegStatus.NEU);
    }

    /** Sonst entstünde aus einem unscharfen Bild eine Rechnung beim Lieferanten. */
    @Test
    void unklareArtLegtNichtsAb() {
        beleg.setLieferant(new Lieferanten());
        kiLiest(LieferantDokumentTyp.SONSTIG);

        service.analysiereBelegAsync(40L);

        assertThat(beleg.getStatus()).isEqualTo(BelegStatus.NEU);
        assertThat(beleg.getDokumentTyp()).isNull();
        verifyNoInteractions(kette, kontierung);
    }

    @Test
    void ohneKiGiltDieEinzigeArt_undDerLieferantBleibtOffen() {
        service.analysiereBelegAsync(40L);

        assertThat(beleg.getKiAnalyseStatus()).isEqualTo(BelegKiAnalyseStatus.FAILED);
        assertThat(beleg.getKiFehlerText()).isEqualTo(NICHT_AUSGELESEN);
        assertThat(beleg.getDokumentTyp()).isEqualTo(LieferantDokumentTyp.LIEFERSCHEIN);
        assertThat(beleg.getStatus()).isEqualTo(BelegStatus.NEU);
        assertThat(beleg.getLieferant()).isNull();
    }

    @Test
    void ohneKiMitArtUndLieferantWirdTrotzdemAbgelegt() {
        beleg.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        beleg.setLieferant(new Lieferanten());
        when(ki.analyzeFile(any(), anyString())).thenThrow(new IllegalStateException("Zeitüberschreitung"));

        service.analysiereBelegAsync(40L);

        // Die technische Meldung ist nichts für die Oberfläche.
        assertThat(beleg.getKiFehlerText()).isEqualTo(NICHT_AUSGELESEN);
        verify(kette).nachAuslesung(same(beleg), isNull());
    }

    /** Unverändert für Uploads der Buchhaltung: ohne KI bleibt der Beleg einfach liegen. */
    @Test
    void ohneKiMitBelegRechtPassiertNichts() {
        darfScannen(LieferantDokumentTyp.BELEG);
        beleg.setLieferant(new Lieferanten());

        service.analysiereBelegAsync(40L);

        assertThat(beleg.getDokumentTyp()).isNull();
        verifyNoInteractions(kette);
        verify(protokoll, never()).protokolliereAenderung(any(), any(), any(), any());
    }

    /** Schon geprüft, verworfen oder zu Ende gelesen: Ein verspäteter Start überschreibt nichts. */
    @ParameterizedTest
    @CsvSource({"VALIDIERT, PENDING, DONE", "VERWORFEN, PENDING, DONE", "NEU, DONE, DONE", "NEU, FAILED, FAILED"})
    void liestNurOffeneUngepruefteBelege(BelegStatus status, BelegKiAnalyseStatus vorher, BelegKiAnalyseStatus danach) {
        kiLiest(LieferantDokumentTyp.LIEFERSCHEIN);
        beleg.setStatus(status);
        beleg.setKiAnalyseStatus(vorher);
        beleg.setBetragBrutto(new BigDecimal("191.00"));

        service.analysiereBelegAsync(40L);

        verifyNoInteractions(ki, kette, protokoll);
        assertThat(beleg.getKiAnalyseStatus()).isEqualTo(danach);
        assertThat(beleg.getStatus()).isEqualTo(status);
        assertThat(beleg.getBetragBrutto()).isEqualByComparingTo("191.00");
    }

    /** Ein Mensch hat während des Lesens gespeichert: frisch laden, nur das Lesen beenden, die KI nicht noch einmal. */
    @Test
    void konfliktBeimSpeichern_beendetNurDasLesenAmFrischenBeleg() {
        kiLiest(LieferantDokumentTyp.LIEFERSCHEIN);
        doThrow(new UnexpectedRollbackException("Konflikt")).doNothing().when(transaktionen).commit(any());
        Beleg frisch = frisch(BelegKiAnalyseStatus.PENDING);

        service.analysiereBelegAsync(40L);

        assertThat(frisch.getKiAnalyseStatus()).isEqualTo(BelegKiAnalyseStatus.FAILED);
        assertThat(frisch.getKiFehlerText()).contains("gleichzeitig geändert");
        assertThat(frisch.getBelegNummer()).isEqualTo("BUERO-7");
        assertThat(frisch.getBetragBrutto()).isNull();
        verify(ki, times(1)).analyzeFile(any(), anyString());
        verify(belege, never()).beendeOffenesLesen(any(), any());
    }

    @Test
    void konfliktMittendrin_protokolliertNichts() {
        kiLiest(LieferantDokumentTyp.LIEFERSCHEIN);
        when(belege.save(any())).thenAnswer(a -> a.getArgument(0))
                .thenThrow(new OptimisticLockingFailureException("Konflikt")).thenAnswer(a -> a.getArgument(0));
        Beleg frisch = frisch(BelegKiAnalyseStatus.PENDING);

        service.analysiereBelegAsync(40L);

        assertThat(frisch.getKiAnalyseStatus()).isEqualTo(BelegKiAnalyseStatus.FAILED);
        verifyNoInteractions(protokoll, kette);
    }

    @Test
    void auchDerZweiteVersuchScheitert_derStatusWirdTrotzdemGesetzt() {
        kiLiest(LieferantDokumentTyp.LIEFERSCHEIN);
        doThrow(new UnexpectedRollbackException("Konflikt")).doThrow(new OptimisticLockingFailureException("Konflikt"))
                .doNothing().when(transaktionen).commit(any());
        frisch(BelegKiAnalyseStatus.PENDING);

        service.analysiereBelegAsync(40L);

        verify(belege, times(1)).beendeOffenesLesen(eq(40L), anyString());
        verify(transaktionen, times(3)).commit(any());
        verify(ki, times(1)).analyzeFile(any(), anyString());
    }

    @Test
    void inzwischenBeendetesLesenBleibtStehen() {
        kiLiest(LieferantDokumentTyp.LIEFERSCHEIN);
        doThrow(new UnexpectedRollbackException("Konflikt")).doNothing().when(transaktionen).commit(any());
        Beleg frisch = frisch(BelegKiAnalyseStatus.DONE);

        service.analysiereBelegAsync(40L);

        assertThat(frisch.getKiAnalyseStatus()).isEqualTo(BelegKiAnalyseStatus.DONE);
        assertThat(frisch.getKiFehlerText()).isNull();
    }

    /** Der Beleg, wie ihn eine neue Transaktion nach dem Speichern des Büros lädt. */
    private Beleg frisch(BelegKiAnalyseStatus status) {
        Beleg frisch = new Beleg();
        frisch.setId(40L);
        frisch.setBelegNummer("BUERO-7");
        frisch.setKiAnalyseStatus(status);
        when(belege.findByIdZumAendern(40L)).thenReturn(Optional.of(frisch));
        return frisch;
    }

    private void darfScannen(LieferantDokumentTyp typ) {
        when(zugriff.rechte(7L)).thenReturn(new ScanRechte(Set.of(typ), false));
    }

    private void kiLiest(LieferantDokumentTyp typ) {
        when(ki.analyzeFile(any(), anyString())).thenReturn(LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(typ).dokumentNummer("LS-1").betragBrutto(new BigDecimal("119.00"))
                .lieferantName("Stahlhandel Muster").build());
    }
}
