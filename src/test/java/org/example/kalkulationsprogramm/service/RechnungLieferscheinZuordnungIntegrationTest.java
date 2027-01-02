package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.LieferantDokumentAbgleichBackfillRunner;
import org.example.kalkulationsprogramm.controller.BestellungsUebersichtController;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Bestellung.Verbindung;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.bestelluebersicht.PositionenZaehler;
import org.example.kalkulationsprogramm.service.bestelluebersicht.VergangeneBestellungenService;
import org.example.kalkulationsprogramm.service.dokumentanalyse.AnalyseBausteine;
import org.example.kalkulationsprogramm.service.dokumentanalyse.BelegVerknuepfung;
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentVorschau;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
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
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import jakarta.persistence.EntityManager;

/**
 * Integrationstest gegen eine echte (H2-)Datenbank: Rechnungen finden ihre
 * Lieferscheine und Auftragsbestätigungen – beim Neu-Verknüpfen, in der
 * Bestellübersicht, beim Verknüpfen/Abhängen von Hand und über den Belegscanner.
 *
 * <p>Nur die KI (Gemini-Aufruf) und Nachbardienste ohne Bezug zur Zuordnung sind
 * gemockt. Alle Nummern sind erfunden, der Lieferant ist ein Dummy.
 */
@DataJpaTest
@Import({ AnalyseBausteine.class, LieferantDokumentAbgleich.class, GespeichertePositionen.class,
        org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich.class,
        org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern.class, RechnungsVorschlagService.class, KettenVorschlagService.class,
        BelegZuordnungService.class, BelegKiAnalyseService.class, SystemSettingsService.class,
        org.example.kalkulationsprogramm.service.beleg.BelegKette.class,
        org.example.kalkulationsprogramm.service.beleg.ScanDokumentAnlage.class,
        org.example.kalkulationsprogramm.service.beleg.ScanZahlstand.class,
        org.example.kalkulationsprogramm.service.beleg.ScanDokumentEntfernung.class,
        org.example.kalkulationsprogramm.service.beleg.ScanDokumentSperren.class,
        org.example.kalkulationsprogramm.service.beleg.DoppelSuche.class,
        org.example.kalkulationsprogramm.service.beleg.DoppelZahlung.class,
        org.example.kalkulationsprogramm.service.beleg.BelegKostenUmzug.class,
        org.example.kalkulationsprogramm.service.beleg.KostenstellenVorschlag.class,
        LieferantDokumentPositionNachtrag.class,
        org.example.kalkulationsprogramm.service.wareneingang.WareneingangEinstellung.class,
        org.example.kalkulationsprogramm.service.wareneingang.LieferungsstandKennzeichen.class,
        org.example.kalkulationsprogramm.service.wareneingang.WareneingangSchutz.class,
        org.example.kalkulationsprogramm.service.wareneingang.WareneingangVerlaufBuch.class,
        org.example.kalkulationsprogramm.service.wareneingang.LieferscheinPositionen.class,
        org.example.kalkulationsprogramm.service.wareneingang.LieferscheinNachlesen.class,
        org.example.kalkulationsprogramm.service.wareneingang.LaufendesNachlesen.class,
        LieferantVorauskasseAutoAssigner.class,
        BelegPositionenLeser.class, org.example.kalkulationsprogramm.service.scan.ScanAnnahme.class,
        org.example.kalkulationsprogramm.service.scan.LieferantVorschlaege.class,
        org.example.kalkulationsprogramm.service.scan.ScanZugriff.class,
        BestellungsUebersichtController.class, BestellungsUebersichtService.class,
        VergangeneBestellungenService.class, PositionenZaehler.class, BestellAblaufTestBasis.Vorschlaege.class,
        LieferantDokumentPositionService.class, AufteilungsUebernahme.class, LieferantDokumentPositionLeser.class,
        LieferantDokumentZuordnungService.class, LieferantDokumentDateiService.class,
        RechnungLieferscheinZuordnungIntegrationTest.Konfiguration.class })
class RechnungLieferscheinZuordnungIntegrationTest {

    @TestConfiguration
    static class Konfiguration {
        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builderWithJackson2Defaults()
                    .findAndAddModules()
                    .build();
        }

        /** Hintergrundaufgaben laufen im Test sofort. */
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

    @Autowired private BelegVerknuepfung verknuepfung;
    @Autowired private RechnungsVorschlagService vorschlagService;
    @Autowired private BelegKiAnalyseService belegKiAnalyseService;
    @Autowired private org.example.kalkulationsprogramm.service.beleg.BelegKette belegKette;
    @Autowired private BestellungsUebersichtService uebersichtService;
    @Autowired private VergangeneBestellungenService vergangeneService;
    @Autowired private SystemSettingsService systemSettingsService;
    @Autowired private BestellungsUebersichtController uebersichtController;
    @Autowired private LieferantDokumentRepository dokumentRepository;
    @Autowired private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Autowired private LieferantDokumentVerknuepfungSperreRepository sperreRepository;
    @Autowired private LieferantenRepository lieferantenRepository;
    @Autowired private BelegRepository belegRepository;
    @Autowired private EntityManager entityManager;

    // Externes: KI-Aufruf (über Spy) und Dienste ohne Bezug zur Zuordnung
    @MockitoSpyBean private DokumentVorschau vorschauSpy;
    @MockitoSpyBean private BelegVerknuepfung verknuepfungSpy;
    @MockitoBean private ZugferdExtractorService zugferdExtractorService;
    @MockitoBean private org.example.kalkulationsprogramm.service.ki.KiDienst kiDienst;
    @MockitoBean private BelegKiKostenkontoService kostenkontoService;
    @MockitoBean private BelegSplitService belegSplitService;
    @MockitoBean private BelegAuditService belegAuditService;
    @MockitoBean private org.example.kalkulationsprogramm.service.beleg.BelegZugriff belegZugriff;
    @MockitoBean private LieferantDokumentZugriffService zugriffService;
    @MockitoBean private LieferantDokumentService lieferantDokumentService;

    private Lieferanten lieferant;

    @BeforeEach
    void legeLieferantAn() {
        lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster GmbH");
        lieferant = lieferantenRepository.saveAndFlush(lieferant);
        // Angemeldeter Nutzer mit Zugriff auf alle Dokumenttypen (z. B. Admin)
        doReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)))
                .when(zugriffService).sichtbareTypen(any(), any());
    }

    private LieferantDokument dokument(LieferantDokumentTyp typ, String nummer, LocalDate datum) {
        LieferantDokument d = new LieferantDokument();
        d.setLieferant(lieferant);
        d.setTyp(typ);
        d.setUploadDatum(LocalDateTime.of(2026, 9, 1, 8, 0));
        d = dokumentRepository.saveAndFlush(d);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setDokument(d);
        gd.setDokumentNummer(nummer);
        gd.setDokumentDatum(datum);
        geschaeftsdokumentRepository.saveAndFlush(gd);
        d.setGeschaeftsdaten(gd);
        return d;
    }

    private LieferantGeschaeftsdokument daten(LieferantDokument d) {
        return d.getGeschaeftsdaten();
    }

    /** Speichert alles und liest beim nächsten Zugriff frisch aus der Datenbank. */
    private void speichern() {
        entityManager.flush();
        entityManager.clear();
    }

    private LieferantDokument neuGeladen(LieferantDokument d) {
        return dokumentRepository.findById(d.getId()).orElseThrow();
    }

    private List<Long> vorgaengerIds(LieferantDokument d) {
        return neuGeladen(d).getVerknuepfteDokumente().stream().map(LieferantDokument::getId).toList();
    }

    // ---------------------------------------------------------------- NeuVerknuepfen

    @Test
    void muster1_vierTeillieferungenEineRechnung() {
        List<LieferantDokument> lieferscheine = new java.util.ArrayList<>();
        for (int tag : new int[] { 2, 4, 6, 9 }) {
            LieferantDokument ls = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-7000" + tag, LocalDate.of(2026, 3, tag));
            daten(ls).setBestellnummer("47711111");
            daten(ls).setReferenzNummer("2299000001");
            lieferscheine.add(ls);
        }
        LieferantDokument rechnung = dokument(LieferantDokumentTyp.RECHNUNG, "RE-5550001", LocalDate.of(2026, 3, 31));
        daten(rechnung).setBestellnummer("47711111");
        daten(rechnung).setReferenzNummer("2299000001");
        speichern();

        verknuepfung.relinkAlleDokumente();
        speichern();

        assertThat(vorgaengerIds(rechnung))
                .containsExactlyInAnyOrderElementsOf(lieferscheine.stream().map(LieferantDokument::getId).toList());
    }

    @Test
    void muster2_abLieferscheinUndZweiTeilrechnungen() {
        LieferantDokument ab = dokument(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "RL 12 - 98700001/1", LocalDate.of(2026, 8, 1));
        daten(ab).setBestellnummer("telef. vom 30.07.2026");
        LieferantDokument ls = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "RL 12 - 98700001/01", LocalDate.of(2026, 8, 10));
        LieferantDokument teil1 = dokument(LieferantDokumentTyp.RECHNUNG, "RE-1001", LocalDate.of(2026, 8, 15));
        daten(teil1).setReferenzNummer("98700001");
        daten(teil1).setBestellnummer("telef. vom 30.07.2026");
        LieferantDokument teil2 = dokument(LieferantDokumentTyp.RECHNUNG, "RE-1002", LocalDate.of(2026, 9, 20));
        daten(teil2).setReferenzNummer("98700001");
        speichern();

        verknuepfung.relinkAlleDokumente();
        speichern();

        assertThat(vorgaengerIds(teil1)).containsExactlyInAnyOrder(ab.getId(), ls.getId());
        assertThat(vorgaengerIds(teil2)).containsExactlyInAnyOrder(ab.getId(), ls.getId());
    }

    @Test
    void kundennummerUeberMonateVerknuepftNichts() {
        for (int monat : new int[] { 1, 3, 5, 7 }) {
            LieferantDokument ls = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-60" + monat, LocalDate.of(2026, monat, 12));
            daten(ls).setReferenzNummer("9900123");
        }
        LieferantDokument rechnung = dokument(LieferantDokumentTyp.RECHNUNG, "RE-80001", LocalDate.of(2026, 7, 28));
        daten(rechnung).setReferenzNummer("Kd-Nr. 9900123");
        speichern();

        assertThat(verknuepfung.relinkAlleDokumente()).isZero();
        speichern();

        assertThat(vorgaengerIds(rechnung)).isEmpty();
    }

    @Test
    void zweiBestellungenMitGleicherKundennummer_keineKreuzverknuepfung() {
        // Junger Lieferant: Die Kundennummer steht erst auf zwei Lieferscheinen in 30 Tagen.
        LieferantDokument lsA = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-A1", LocalDate.of(2026, 3, 1));
        daten(lsA).setReferenzNummer("Kd 9900123");
        daten(lsA).setBestellnummer("BE 55500011");
        LieferantDokument lsB = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-B1", LocalDate.of(2026, 3, 31));
        daten(lsB).setReferenzNummer("Kd 9900123");
        daten(lsB).setBestellnummer("BE 55500022");
        LieferantDokument rechnungA = dokument(LieferantDokumentTyp.RECHNUNG, "RE-A1", LocalDate.of(2026, 4, 10));
        daten(rechnungA).setReferenzNummer("Kd 9900123");
        daten(rechnungA).setBestellnummer("55500011");
        LieferantDokument rechnungB = dokument(LieferantDokumentTyp.RECHNUNG, "RE-B1", LocalDate.of(2026, 4, 30));
        daten(rechnungB).setReferenzNummer("Kd 9900123");
        daten(rechnungB).setBestellnummer("55500022");
        speichern();

        verknuepfung.relinkAlleDokumente();
        speichern();

        assertThat(vorgaengerIds(rechnungA)).containsExactly(lsA.getId());
        assertThat(vorgaengerIds(rechnungB)).containsExactly(lsB.getId());
    }

    @Test
    void ausgeblendeteRechnungWirdTrotzdemVerknuepft() {
        LieferantDokument ls = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "AU-990017", LocalDate.of(2026, 7, 20));
        LieferantDokument rechnung = dokument(LieferantDokumentTyp.RECHNUNG, "RE-80002", LocalDate.of(2026, 7, 28));
        daten(rechnung).setReferenzNummer("AU-990017");
        rechnung.setAusgeblendet(true);
        speichern();

        verknuepfung.relinkAlleDokumente();
        speichern();

        assertThat(vorgaengerIds(rechnung)).containsExactly(ls.getId());
    }

    @Test
    void runnerLaeuftJeVersionNurEinmal() {
        LieferantDokument ls = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "AU-990018", LocalDate.of(2026, 7, 20));
        LieferantDokument rechnung = dokument(LieferantDokumentTyp.RECHNUNG, "RE-80003", LocalDate.of(2026, 7, 28));
        daten(rechnung).setReferenzNummer("AU-990018");
        speichern();
        var runner = new LieferantDokumentAbgleichBackfillRunner(verknuepfung, systemSettingsService, Runnable::run);

        assertThat(runner.verknuepfeFallsNoetig()).isTrue();
        speichern();
        assertThat(vorgaengerIds(rechnung)).containsExactly(ls.getId());
        assertThat(systemSettingsService.get("lieferant.abgleich.version", null))
                .isEqualTo(String.valueOf(LieferantDokumentAbgleichBackfillRunner.ABGLEICH_VERSION));

        // Zweiter Start: Marke steht in der Datenbank -> nichts mehr zu tun
        assertThat(runner.verknuepfeFallsNoetig()).isFalse();
        org.mockito.Mockito.verify(verknuepfungSpy, org.mockito.Mockito.times(1)).relinkAlleDokumenteOhneTextsuche();
    }

    // ---------------------------------------------------------------- Uebersicht

    @Test
    void ausgeblendeteRechnungMachtLieferscheinErledigt() {
        LieferantDokument ls = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-81551", LocalDate.of(2026, 6, 2));
        LieferantDokument rechnung = dokument(LieferantDokumentTyp.RECHNUNG, "RE-81552", LocalDate.of(2026, 6, 20));
        rechnung.getVerknuepfteDokumente().add(ls);
        rechnung.setAusgeblendet(true);
        speichern();

        var dto = uebersichtController.getUebersicht(null, org.example.kalkulationsprogramm.controller.BestellungsUebersichtController.ANZAHL_MAX, null, null).getBody();

        assertThat(dto).isNotNull();
        assertThat(dto.laufendeBestellungen()).isEmpty();
        var vergangen = vergangeneService.lade(EnumSet.allOf(LieferantDokumentTyp.class),
                VergangeneBestellungenService.Filter.OHNE, SeitenAnfrage.von(0, 25, 100, null));
        assertThat(vergangen.gesamt()).isEqualTo(1);
        var kette = vergangen.eintraege().getFirst();
        assertThat(kette.dokumente()).extracting(d -> d.id).containsExactlyInAnyOrder(ls.getId(), rechnung.getId());
        assertThat(kette.verbindungen())
                .containsExactly(new Verbindung(rechnung.getId(), ls.getId()));
    }

    @Test
    void eingeblendeteUnzugeordneteRechnungHatVorrang() {
        LieferantDokument ab = dokument(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-3001", LocalDate.of(2026, 6, 1));
        LieferantDokument bezahlt = dokument(LieferantDokumentTyp.RECHNUNG, "RE-3002", LocalDate.of(2026, 6, 10));
        bezahlt.getVerknuepfteDokumente().add(ab);
        bezahlt.setAusgeblendet(true);
        LieferantDokument offen = dokument(LieferantDokumentTyp.RECHNUNG, "RE-3003", LocalDate.of(2026, 7, 10));
        offen.getVerknuepfteDokumente().add(ab);
        speichern();

        var dto = uebersichtController.getUebersicht(null, org.example.kalkulationsprogramm.controller.BestellungsUebersichtController.ANZAHL_MAX, null, null).getBody();

        assertThat(dto).isNotNull();
        assertThat(dto.abgeschlossen()).hasSize(1);
        assertThat(vergangeneService.lade(EnumSet.allOf(LieferantDokumentTyp.class),
                VergangeneBestellungenService.Filter.OHNE, SeitenAnfrage.von(0, 25, 100, null)).gesamt()).isZero();
        assertThat(dto.abgeschlossen().get(0).verbindungen()).containsExactlyInAnyOrder(
                new Verbindung(bezahlt.getId(), ab.getId()),
                new Verbindung(offen.getId(), ab.getId()));
    }

    // ---------------------------------------------------------------- VerknuepfenUndAbhaengen

    @Test
    void schonVerknuepfteRechnungAnZweitenLieferscheinVerschmilztKetten() {
        LieferantDokument ls1 = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", LocalDate.of(2026, 5, 2));
        LieferantDokument ls2 = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-2", LocalDate.of(2026, 5, 9));
        LieferantDokument rechnung = dokument(LieferantDokumentTyp.RECHNUNG, "RE-1", LocalDate.of(2026, 5, 31));
        rechnung.getVerknuepfteDokumente().add(ls1);
        speichern();
        assertThat(uebersichtController.getUebersicht(null, org.example.kalkulationsprogramm.controller.BestellungsUebersichtController.ANZAHL_MAX, null, null).getBody().laufendeBestellungen()).hasSize(1);
        speichern();

        vorschlagService.verknuepfe(ls2.getId(), rechnung.getId(), null);
        speichern();

        var dto = uebersichtController.getUebersicht(null, org.example.kalkulationsprogramm.controller.BestellungsUebersichtController.ANZAHL_MAX, null, null).getBody();
        assertThat(dto.laufendeBestellungen()).isEmpty();
        assertThat(dto.abgeschlossen()).hasSize(1);
        assertThat(dto.abgeschlossen().get(0).dokumente()).hasSize(3);
        assertThat(dto.abgeschlossen().get(0).verbindungen()).hasSize(2);
    }

    @Test
    void abhaengenSperrtGegenBackfillUndVerknuepfenHebtDieSperreAuf() {
        LieferantDokument ls = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "AU-220001", LocalDate.of(2026, 5, 2));
        LieferantDokument rechnung = dokument(LieferantDokumentTyp.RECHNUNG, "RE-220002", LocalDate.of(2026, 5, 20));
        daten(rechnung).setReferenzNummer("AU-220001");
        LieferantDokument gutschrift = dokument(LieferantDokumentTyp.GUTSCHRIFT, "GS-220003", LocalDate.of(2026, 5, 25));
        daten(gutschrift).setReferenzNummer("RE-220002");
        speichern();
        verknuepfung.relinkAlleDokumente();
        speichern();
        assertThat(vorgaengerIds(rechnung)).containsExactly(ls.getId());
        assertThat(vorgaengerIds(gutschrift)).containsExactly(rechnung.getId());

        int geloest = vorschlagService.haengeAb(rechnung.getId(), null);
        speichern();

        assertThat(geloest).isEqualTo(2);
        assertThat(vorgaengerIds(rechnung)).isEmpty();
        assertThat(vorgaengerIds(gutschrift)).isEmpty();
        assertThat(sperreRepository.findAll()).hasSize(2);

        // Neu-Verknüpfen (z. B. nach dem nächsten Start) holt das Paar NICHT zurück
        verknuepfung.relinkAlleDokumente();
        speichern();
        assertThat(vorgaengerIds(rechnung)).isEmpty();
        assertThat(vorgaengerIds(gutschrift)).isEmpty();

        // Von Hand wieder verknüpft: Sperre weg, Verknüpfung da
        vorschlagService.verknuepfe(ls.getId(), rechnung.getId(), null);
        speichern();
        assertThat(vorgaengerIds(rechnung)).containsExactly(ls.getId());
        assertThat(sperreRepository.findAll())
                .extracting(s -> s.getDokumentId(), s -> s.getVerknuepftId())
                .containsExactly(org.assertj.core.groups.Tuple.tuple(gutschrift.getId(), rechnung.getId()));
    }

    // ---------------------------------------------------------------- Belegscanner

    private Beleg beleg(Lieferanten belegLieferant) {
        Beleg b = new Beleg();
        b.setLieferant(belegLieferant);
        b.setOriginalDateiname("scan.jpg");
        b.setGespeicherterDateiname("muster-scan.jpg");
        b.setMimeType("image/jpeg");
        b.setUploadDatum(LocalDateTime.of(2026, 6, 12, 9, 0));
        return belegRepository.saveAndFlush(b);
    }

    private LieferantDokumentDto.AnalyzeResponse kiRechnung(String lieferantName) {
        return LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(LieferantDokumentTyp.RECHNUNG)
                .dokumentNummer("RE-33000777")
                .dokumentDatum(LocalDate.of(2026, 6, 10))
                .betragNetto(new BigDecimal("100.00"))
                .betragBrutto(new BigDecimal("119.00"))
                .referenzNummer("LS-31000555")
                .lieferantName(lieferantName)
                .build();
    }

    @Test
    void ohneLieferantEntstehtNichts() {
        dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-31000555", LocalDate.of(2026, 6, 2));
        Beleg beleg = beleg(null);
        // Die KI nennt einen Namen, den es in den Stammdaten nicht gibt
        doReturn(kiRechnung("Unbekannte Erika Musterfrau KG")).when(vorschauSpy).analyzeFile(any(), anyString());
        speichern();

        belegKiAnalyseService.analysiereBelegAsync(beleg.getId());
        speichern();

        assertThat(dokumentRepository.findByBelegId(beleg.getId())).isEmpty();
        assertThat(dokumentRepository.findAll()).hasSize(1);
    }

    @Test
    void scansMitLieferantStehenInDerBestelluebersicht_jeNachArt() {
        Beleg rechnung = beleg(lieferant);
        doReturn(kiRechnung("Muster GmbH")).when(vorschauSpy).analyzeFile(any(), anyString());
        belegKiAnalyseService.analysiereBelegAsync(rechnung.getId());
        // Eine Rechnung kommt erst nach dem Prüfen in die Kette.
        rechnung.setStatus(org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT);
        belegRepository.saveAndFlush(rechnung);
        belegKette.nachAuslesung(rechnung, kiRechnung("Muster GmbH"));
        Beleg angebot = beleg(lieferant);
        LieferantDokumentDto.AnalyzeResponse kiAngebot = kiRechnung("Muster GmbH");
        kiAngebot.setDokumentTyp(LieferantDokumentTyp.ANGEBOT);
        kiAngebot.setDokumentNummer("AN-44000888");
        kiAngebot.setReferenzNummer(null);
        doReturn(kiAngebot).when(vorschauSpy).analyzeFile(any(), anyString());
        belegKiAnalyseService.analysiereBelegAsync(angebot.getId());
        speichern();

        var uebersicht = uebersichtService.ladeUebersicht(EnumSet.allOf(LieferantDokumentTyp.class));

        assertThat(uebersicht.offeneAnfragen()).flatExtracting(k -> k.dokumente()).extracting("dokumentNummer")
                .containsExactly("AN-44000888");
        assertThat(uebersicht.abgeschlossen()).flatExtracting(k -> k.dokumente()).extracting("dokumentNummer")
                .containsExactly("RE-33000777");
    }
}
