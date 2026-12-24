package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import tools.jackson.databind.json.JsonMapper;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.ObjectMapper;

/**
 * Belegscanner gegen eine echte (H2-)Datenbank. Das Einordnen in die Kette läuft
 * erst nach dem Commit in eigener Transaktion – deshalb ohne Test-Transaktion;
 * der Test räumt die Datenbank selbst auf.
 *
 * <p>Nur der KI-Aufruf ist ersetzt. Nur Dummy-Daten, alle Nummern erfunden.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({ org.example.kalkulationsprogramm.service.beleg.BelegBearbeitung.class,
        org.example.kalkulationsprogramm.service.beleg.BelegKostenstellenAufteilung.class,
        org.example.kalkulationsprogramm.service.beleg.BelegAbfrage.class,
        org.example.kalkulationsprogramm.service.beleg.BelegZugriff.class,
        org.example.kalkulationsprogramm.mapper.BelegMapper.class, BelegKiAnalyseService.class, BelegZuordnungService.class,
        DokumentAnalyseService.class, LieferantDokumentAbgleich.class,
        org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich.class, SystemSettingsService.class,
        LieferantDokumentPositionService.class, LieferantDokumentPositionLeser.class,
        LieferantDokumentDateiService.class, BelegscannerZuordnungIntegrationTest.Konfiguration.class })
class BelegscannerZuordnungIntegrationTest {

    @TestConfiguration
    static class Konfiguration {
        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builderWithJackson2Defaults()
                    .findAndAddModules()
                    .build();
        }

        @Bean(name = "taskExecutor")
        TaskExecutor taskExecutor() {
            return new SyncTaskExecutor();
        }

        /** Für den Bankverbindungs-Abgleich beim Einlesen (echte Bean, echte Repositories). */
        @Bean
        java.time.Clock clock() {
            return java.time.Clock.systemDefaultZone();
        }
    }

    @Autowired private org.example.kalkulationsprogramm.service.beleg.BelegBearbeitung bearbeitung;
    @Autowired private BelegKiAnalyseService belegKiAnalyseService;
    @Autowired private BelegRepository belegRepository;
    @Autowired private LieferantDokumentRepository dokumentRepository;
    @Autowired private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Autowired private LieferantDokumentVerknuepfungSperreRepository sperreRepository;
    @Autowired private LieferantenRepository lieferantenRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    // Externes (KI über Spy) und Nachbardienste ohne Bezug zur Zuordnung
    @MockitoSpyBean private DokumentAnalyseService analyseSpy;
    @MockitoBean private ZugferdExtractorService zugferdExtractorService;
    @MockitoBean private org.example.kalkulationsprogramm.service.ki.KiDienst kiDienst;
    @MockitoBean private BelegKiKostenkontoService kostenkontoService;
    @MockitoBean private BelegSplitService belegSplitService;
    @MockitoBean private KasseSaldoService kasseSaldoService;
    @MockitoBean private org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @MockitoBean private BelegAuditService auditService;
    @MockitoBean private KassenbuchSchreibschutz schreibschutz;
    @MockitoBean private BelegVorschlagService vorschlagService;

    private TransactionTemplate tx;

    @BeforeEach
    void vorbereiten() {
        tx = new TransactionTemplate(transactionManager);
        org.mockito.Mockito.when(vorschlagService.ermittle(any()))
                .thenReturn(new BelegVorschlagService.Vorschlaege(null, null));
    }

    @AfterEach
    void raeumeAuf() {
        tx.executeWithoutResult(status -> {
            sperreRepository.deleteAll();
            dokumentRepository.findAll().forEach(d -> {
                d.getVerknuepfteDokumente().clear();
                dokumentRepository.save(d);
            });
            dokumentRepository.flush();
            dokumentRepository.deleteAll();
            belegRepository.deleteAll();
            lieferantenRepository.deleteAll();
        });
    }

    /** Lieferant „Muster GmbH“ mit Lieferschein LS-31000555; liefert [lieferantId, lieferscheinId]. */
    private Long[] lieferantMitLieferschein() {
        return tx.execute(status -> {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Muster GmbH");
            lieferant = lieferantenRepository.saveAndFlush(lieferant);
            LieferantDokument ls = new LieferantDokument();
            ls.setLieferant(lieferant);
            ls.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
            ls.setUploadDatum(LocalDateTime.of(2026, 6, 2, 8, 0));
            ls = dokumentRepository.saveAndFlush(ls);
            LieferantGeschaeftsdokument lsDaten = new LieferantGeschaeftsdokument();
            lsDaten.setDokument(ls);
            lsDaten.setDokumentNummer("LS-31000555");
            lsDaten.setDokumentDatum(LocalDate.of(2026, 6, 2));
            geschaeftsdokumentRepository.saveAndFlush(lsDaten);
            return new Long[] { lieferant.getId(), ls.getId() };
        });
    }

    private Long beleg(Long lieferantId) {
        return tx.execute(status -> {
            Beleg b = new Beleg();
            if (lieferantId != null) {
                b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
            }
            b.setOriginalDateiname("scan.jpg");
            b.setGespeicherterDateiname("muster-scan.jpg");
            b.setMimeType("image/jpeg");
            b.setUploadDatum(LocalDateTime.of(2026, 6, 12, 9, 0));
            return belegRepository.saveAndFlush(b).getId();
        });
    }

    private LieferantDokumentDto.AnalyzeResponse kiRechnung() {
        return LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(LieferantDokumentTyp.RECHNUNG)
                .dokumentNummer("RE-33000777")
                .dokumentDatum(LocalDate.of(2026, 6, 10))
                .betragNetto(new BigDecimal("100.00"))
                .betragBrutto(new BigDecimal("119.00"))
                .referenzNummer("LS-31000555")
                .build();
    }

    @Test
    void mitLieferantEntstehtLieferantenDokumentAmLieferschein() {
        Long[] ids = lieferantMitLieferschein();
        Long belegId = beleg(ids[0]);
        doReturn(kiRechnung()).when(analyseSpy).analyzeFile(any(), anyString());

        belegKiAnalyseService.analysiereBelegAsync(belegId);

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
        doReturn(kiRechnung()).when(analyseSpy).analyzeFile(any(), anyString());
        doThrow(new IllegalStateException("Abgleich kaputt")).when(analyseSpy).performRelink(any());

        belegKiAnalyseService.analysiereBelegAsync(belegId);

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
        doReturn(ki).when(analyseSpy).analyzeFile(any(), anyString());
        belegKiAnalyseService.analysiereBelegAsync(ohneLieferant);

        BelegDto.UpdateRequest satz = new BelegDto.UpdateRequest();
        satz.setMwstSatz(new BigDecimal("19"));
        bearbeitung.aendern(ohneLieferant, satz, null);
        BelegDto.UpdateRequest lieferant = new BelegDto.UpdateRequest();
        lieferant.setLieferantId(ids[0]);
        bearbeitung.aendern(ohneLieferant, lieferant, null);

        tx.executeWithoutResult(status -> {
            assertThat(belegRepository.findById(ohneLieferant).orElseThrow().getMwstSatz()).isEqualByComparingTo("19");
            // Vor der Umrechnung sprengte 19 die Spalte numeric(5,4), und die Rechnung fehlte still.
            LieferantDokument neu = dokumentRepository.findByBelegId(ohneLieferant).orElseThrow();
            assertThat(neu.getGeschaeftsdaten().getMwstSatz()).isEqualByComparingTo("0.19");
        });
    }
}
