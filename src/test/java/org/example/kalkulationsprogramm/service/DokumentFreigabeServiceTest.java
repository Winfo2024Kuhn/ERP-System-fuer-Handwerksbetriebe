package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.dto.Freigabe.FreigabePositionDto;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.FreigabeQuellTyp;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.DokumentFreigabeRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.steuer.DokumentSteuer;
import org.example.kalkulationsprogramm.util.EmailHtmlSanitizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DokumentFreigabeServiceTest {

    @Mock
    private DokumentFreigabeRepository repository;
    @Mock
    private AnfrageDokumentRepository anfrageDokumentRepository;
    @Mock
    private ProjektDokumentRepository projektDokumentRepository;
    @Mock
    private AusgangsGeschaeftsDokumentRepository ausgangsGeschaeftsDokumentRepository;
    @Mock
    private AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService;
    @Mock
    private AusgangsGeschaeftsDokumentAuditService ausgangsGeschaeftsDokumentAuditService;
    @Mock
    private WebPushService webPushService;
    @Mock
    private AutoAuftragsbestaetigungVersandService autoAuftragsbestaetigungVersandService;
    @Mock
    private ProjektManagementService projektManagementService;
    @Mock
    private AnfrageRepository anfrageRepository;
    @Mock
    private org.springframework.core.task.TaskExecutor taskExecutor;
    @Mock
    private FreigabeCodeService freigabeCodeService;
    @Mock
    private org.example.kalkulationsprogramm.service.nummern.AuftragsNummern auftragsNummern;

    @InjectMocks
    private DokumentFreigabeService service;

    @BeforeEach
    void setUp() {
        // @Value-injiziert und ohne Default → für Tests via Reflection setzen.
        ReflectionTestUtils.setField(service, "publicBaseUrl", "https://freigabe.musterbetrieb.example/");
    }

    // ============== Öffentliche Adresse der Freigabe-Seite ==============

    @Test
    void buildPublicUrl_setztAdresseOhneDoppeltenSchraegstrichZusammen() {
        DokumentFreigabe freigabe = new DokumentFreigabe();
        freigabe.setUuid("abc-123");

        assertThat(service.buildPublicUrl(freigabe))
                .isEqualTo("https://freigabe.musterbetrieb.example/freigabe/abc-123");
    }

    @Test
    void ohneOeffentlicheAdresse_kommtKeinFreigabeBlockUndKeinToken() {
        ReflectionTestUtils.setField(service, "publicBaseUrl", "  ");
        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(43L);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angebot.setDokumentNummer("ANG-2026/06/00003");
        when(ausgangsGeschaeftsDokumentRepository.findById(43L)).thenReturn(Optional.of(angebot));

        Optional<String> block = service.erstelleFreigabeBlockFuerDokument(
                43L, false, "max@mustermann.example", "angebot.pdf");

        assertThat(service.istOeffentlicheAdresseGesetzt()).isFalse();
        assertThat(block).isEmpty();
        // Die Prüfung kommt vor dem Widerruf alter Links: sonst wären die alten
        // Links zurückgezogen, ohne dass ein neuer verschickt wird.
        verify(repository, org.mockito.Mockito.never()).findByQuelle(any(), any());
        verify(repository, org.mockito.Mockito.never()).save(any(DokumentFreigabe.class));
    }

    @Test
    void ohneOeffentlicheAdresse_kommtBeiBereitsAngenommenemAngebotWeiterDerHinweis() {
        ReflectionTestUtils.setField(service, "publicBaseUrl", "");
        AusgangsGeschaeftsDokument angenommen = new AusgangsGeschaeftsDokument();
        angenommen.setId(57L);
        angenommen.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angenommen.setDokumentNummer("ANG-2026/06/00004");
        angenommen.setDigitalAngenommen(true);
        when(ausgangsGeschaeftsDokumentRepository.findById(57L)).thenReturn(Optional.of(angenommen));
        when(repository.findByQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, List.of(57L))).thenReturn(List.of());

        Optional<String> block = service.erstelleFreigabeBlockFuerDokument(
                57L, false, "max@mustermann.example", "angebot.pdf");

        assertThat(block).isPresent();
        assertThat(block.get()).contains("bereits angenommen").doesNotContain("/freigabe/");
    }

    @Test
    void ohneOeffentlicheAdresse_wirdKeinLinkGebaut() {
        ReflectionTestUtils.setField(service, "publicBaseUrl", null);

        assertThatThrownBy(() -> service.buildPublicUrl(new DokumentFreigabe()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("freigabe.public-base-url");
    }

    /**
     * Regression: Filter "Angebot angenommen" zeigte 0 Treffer, weil der Service
     * nur Freigaben mit QuellTyp ANFRAGE (altes System) berücksichtigte. Neue
     * Angebote werden im AusgangsGeschaeftsDokument-System geführt und tragen
     * QuellTyp AUSGANGS_DOKUMENT.
     */
    @Test
    void findJuengsteProAnfrage_findetAcceptedAuchFuerAusgangsGeschaeftsDokumente() {
        Long anfrageId = 42L;
        Long ausgangsDokId = 700L;

        when(anfrageDokumentRepository.findGeschaeftsdokumentIdMappingByAnfrageIds(List.of(anfrageId)))
                .thenReturn(List.of());
        List<Object[]> mappingNeu = List.<Object[]>of(new Object[] { ausgangsDokId, anfrageId });
        when(ausgangsGeschaeftsDokumentRepository.findIdAnfrageIdMappingByAnfrageIds(List.of(anfrageId)))
                .thenReturn(mappingNeu);

        DokumentFreigabe freigabe = new DokumentFreigabe();
        freigabe.setQuellTyp(FreigabeQuellTyp.AUSGANGS_DOKUMENT);
        freigabe.setQuellDokumentId(ausgangsDokId);
        freigabe.setStatus(FreigabeStatus.ACCEPTED);
        freigabe.setErstelltAm(LocalDateTime.now().minusDays(1));
        freigabe.setAkzeptiertAm(LocalDateTime.now());
        when(repository.findByQuelle(eq(FreigabeQuellTyp.AUSGANGS_DOKUMENT), eq(List.of(ausgangsDokId))))
                .thenReturn(List.of(freigabe));

        Map<Long, DokumentFreigabe> result = service.findJuengsteProAnfrage(List.of(anfrageId));

        assertThat(result).containsKey(anfrageId);
        assertThat(result.get(anfrageId).getStatus()).isEqualTo(FreigabeStatus.ACCEPTED);
    }

    @Test
    void findJuengsteProAnfrage_leereListeLiefertLeereMap() {
        assertThat(service.findJuengsteProAnfrage(List.of())).isEmpty();
    }

    // ============== Beweissicherung: Vor- und Nachname bei Annahme ==============

    @Test
    void akzeptiere_ohneVorname_wirftIllegalArgumentException() {
        // Service-Check: Auch wenn die Bean-Validation umgangen wird (z.B. interner
        // Direktaufruf), darf eine Annahme nicht ohne Namen durchlaufen.
        DokumentFreigabe pending = pendingFreigabe("uuid-1");
        when(repository.findByUuid("uuid-1")).thenReturn(Optional.of(pending));

        assertThatThrownBy(() ->
                service.akzeptiere("uuid-1", "1.2.3.4", "UA", "max@mustermann.de",
                        "   ", "Mustermann", "Mustermann"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Vor- und Nachname");
    }

    @Test
    void akzeptiere_ohneNachname_wirftIllegalArgumentException() {
        DokumentFreigabe pending = pendingFreigabe("uuid-2");
        when(repository.findByUuid("uuid-2")).thenReturn(Optional.of(pending));

        assertThatThrownBy(() ->
                service.akzeptiere("uuid-2", "1.2.3.4", "UA", null,
                        "Max", "", "Max"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Vor- und Nachname");
    }

    @Test
    void akzeptiere_speichertNormalisiertenVorUndNachnameSowieZusammengesetztenAnzeigeName() {
        DokumentFreigabe pending = pendingFreigabe("uuid-3");
        when(repository.findByUuid("uuid-3")).thenReturn(Optional.of(pending));
        when(repository.save(any(DokumentFreigabe.class))).thenAnswer(inv -> inv.getArgument(0));
        // Auto-AB-Pfad inaktiv lassen: kein AusgangsGeschaeftsDokument finden.
        when(ausgangsGeschaeftsDokumentRepository.findById(any())).thenReturn(Optional.empty());

        DokumentFreigabe result = service.akzeptiere(
                "uuid-3", "1.2.3.4", "UA", "max@mustermann.de",
                "  Max   ", "  Mustermann\t", "");

        assertThat(result.getStatus()).isEqualTo(FreigabeStatus.ACCEPTED);
        assertThat(result.getUnterzeichnerVorname()).isEqualTo("Max");
        assertThat(result.getUnterzeichnerNachname()).isEqualTo("Mustermann");
        assertThat(result.getUnterzeichnerName()).isEqualTo("Max Mustermann");
        assertThat(result.getAkzeptiertAm()).isNotNull();
        assertThat(result.getHashAcceptance()).isNotBlank();
    }

    @Test
    void akzeptiere_idempotent_doppelteAnnahmeAendertNamensfelderNicht() {
        // Erster Klick hat bereits ACCEPTED inkl. Namen, Hash und Zeitstempel.
        DokumentFreigabe bereits = new DokumentFreigabe();
        bereits.setUuid("uuid-4");
        bereits.setStatus(FreigabeStatus.ACCEPTED);
        bereits.setUnterzeichnerVorname("Max");
        bereits.setUnterzeichnerNachname("Mustermann");
        bereits.setUnterzeichnerName("Max Mustermann");
        bereits.setAkzeptiertAm(LocalDateTime.now().minusMinutes(10));
        bereits.setAkzeptiertIp("1.1.1.1");
        bereits.setHashAcceptance("hash-vom-ersten-klick");
        when(repository.findByUuid("uuid-4")).thenReturn(Optional.of(bereits));

        DokumentFreigabe result = service.akzeptiere(
                "uuid-4", "9.9.9.9", "neuer UA", "anders@mustermann.de",
                "Erika", "Musterfrau", "Erika Musterfrau");

        // Felder bleiben unverändert — der erste Klick ist der Beweis.
        assertThat(result.getUnterzeichnerVorname()).isEqualTo("Max");
        assertThat(result.getUnterzeichnerNachname()).isEqualTo("Mustermann");
        assertThat(result.getUnterzeichnerName()).isEqualTo("Max Mustermann");
        assertThat(result.getAkzeptiertIp()).isEqualTo("1.1.1.1");
        assertThat(result.getHashAcceptance()).isEqualTo("hash-vom-ersten-klick");
    }

    // ============== Mitbeauftragte Alternativpositionen ==============

    @Test
    void akzeptiere_mitAlternativen_speichertAuswahlBetragUndErzeugtAbMitMergePositionen() {
        DokumentFreigabe pending = pendingFreigabe("uuid-alt");
        when(repository.findByUuid("uuid-alt")).thenReturn(Optional.of(pending));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        String positionenJson = "{\"blocks\":[]}";
        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(123L);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angebot.setPositionenJson(positionenJson);
        angebot.setBetragNetto(new BigDecimal("1000.00"));
        angebot.setMwstSatz(new BigDecimal("0.19"));
        when(ausgangsGeschaeftsDokumentRepository.findById(123L)).thenReturn(Optional.of(angebot));
        when(ausgangsGeschaeftsDokumentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Nur diese beiden IDs sind im Dokument tatsächlich optional.
        when(ausgangsGeschaeftsDokumentService.sammleOptionaleAlternativIds(positionenJson))
                .thenReturn(Set.of("alt-1", "alt-2"));
        when(ausgangsGeschaeftsDokumentService.summeAusgewaehlterAlternativenNetto(eq(positionenJson), any()))
                .thenReturn(new BigDecimal("200.00"));
        when(ausgangsGeschaeftsDokumentService.bereitePositionenFuerTypwechsel(positionenJson))
                .thenReturn(positionenJson);
        when(ausgangsGeschaeftsDokumentService.markiereAlternativenAlsBeauftragt(eq(positionenJson), any()))
                .thenReturn("{\"merged\":true}");
        when(ausgangsGeschaeftsDokumentService.erstelleZuAngenommenemPreis(any(), any())).thenReturn(null);

        // "fremd-999" ist nicht optional → muss verworfen werden (Tamper-Schutz).
        DokumentFreigabe result = service.akzeptiere(
                "uuid-alt", "1.2.3.4", "UA", "max@mustermann.de",
                "Max", "Mustermann", "Max Mustermann",
                List.of("alt-2", "alt-1", "fremd-999"));

        // Auswahl persistiert: nur gültige IDs, sortiert, als JSON.
        assertThat(result.getAkzeptierteAlternativen()).isEqualTo("[\"alt-1\",\"alt-2\"]");
        // Verbindlicher Betrag = (1000 + 200) * 1,19 = 1428,00.
        assertThat(result.getAkzeptierterBetrag()).isEqualByComparingTo("1428.00");

        // AB wurde mit den zusammengeführten Positionen und neuem Netto (1200) erzeugt.
        ArgumentCaptor<AusgangsGeschaeftsDokumentErstellenDto> captor =
                ArgumentCaptor.forClass(AusgangsGeschaeftsDokumentErstellenDto.class);
        verify(ausgangsGeschaeftsDokumentService).erstelleZuAngenommenemPreis(captor.capture(), any());
        assertThat(captor.getValue().getPositionenJson()).isEqualTo("{\"merged\":true}");
        assertThat(captor.getValue().getBetragNetto()).isEqualByComparingTo("1200.00");
        assertThat(captor.getValue().getTyp()).isEqualTo(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
    }

    @Test
    void akzeptiere_nurUngueltigeAlternativIds_speichertKeineAuswahlUndKeinenBetrag() {
        DokumentFreigabe pending = pendingFreigabe("uuid-fremd");
        when(repository.findByUuid("uuid-fremd")).thenReturn(Optional.of(pending));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        String positionenJson = "{\"blocks\":[]}";
        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(123L);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angebot.setPositionenJson(positionenJson);
        when(ausgangsGeschaeftsDokumentRepository.findById(123L)).thenReturn(Optional.of(angebot));
        when(ausgangsGeschaeftsDokumentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(ausgangsGeschaeftsDokumentService.sammleOptionaleAlternativIds(positionenJson))
                .thenReturn(Set.of("alt-1"));
        when(ausgangsGeschaeftsDokumentService.bereitePositionenFuerTypwechsel(positionenJson))
                .thenReturn(positionenJson);
        when(ausgangsGeschaeftsDokumentService.markiereAlternativenAlsBeauftragt(eq(positionenJson), any()))
                .thenReturn("{\"bereinigt\":true}");
        when(ausgangsGeschaeftsDokumentService.summeAusgewaehlterAlternativenNetto(eq(positionenJson), any()))
                .thenReturn(BigDecimal.ZERO);
        when(ausgangsGeschaeftsDokumentService.erstelleZuAngenommenemPreis(any(), any())).thenReturn(null);

        DokumentFreigabe result = service.akzeptiere(
                "uuid-fremd", "1.2.3.4", "UA", "max@mustermann.de",
                "Max", "Mustermann", "Max Mustermann",
                List.of("fremd-1", "fremd-2"));

        assertThat(result.getStatus()).isEqualTo(FreigabeStatus.ACCEPTED);
        assertThat(result.getAkzeptierteAlternativen()).isNull();
        assertThat(result.getAkzeptierterBetrag()).isNull();

        // Seit 2026-08: Auch ohne gueltige Auswahl wird das positionenJson aufbereitet —
        // sonst blieben die abgelehnten Zusatzpositionen in der verbindlichen AB stehen.
        ArgumentCaptor<AusgangsGeschaeftsDokumentErstellenDto> captor =
                ArgumentCaptor.forClass(AusgangsGeschaeftsDokumentErstellenDto.class);
        verify(ausgangsGeschaeftsDokumentService).erstelleZuAngenommenemPreis(captor.capture(), any());
        assertThat(captor.getValue().getPositionenJson()).isEqualTo("{\"bereinigt\":true}");
    }

    @Test
    void akzeptiere_mitSnapshot_rechnetGegenSnapshotNichtGegenGeaendertesLiveDokument() {
        // GoBD/Tamper: Snapshot vom Versand-Zeitpunkt ist maßgeblich, auch wenn das
        // Live-Dokument danach bearbeitet wurde.
        DokumentFreigabe pending = pendingFreigabe("uuid-snap");
        String snapshotJson = "{\"snapshot\":true}";
        pending.setPositionenSnapshot(snapshotJson);
        pending.setBasisNetto(new BigDecimal("1000.00"));
        pending.setMwstSatz(new BigDecimal("0.19"));
        when(repository.findByUuid("uuid-snap")).thenReturn(Optional.of(pending));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Live-Dokument wurde NACH Versand geändert (andere Positionen + völlig anderer Betrag).
        AusgangsGeschaeftsDokument liveGeaendert = new AusgangsGeschaeftsDokument();
        liveGeaendert.setId(123L);
        liveGeaendert.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        liveGeaendert.setPositionenJson("{\"live\":\"changed\"}");
        liveGeaendert.setBetragNetto(new BigDecimal("9999.00"));
        liveGeaendert.setMwstSatz(new BigDecimal("0.19"));
        when(ausgangsGeschaeftsDokumentRepository.findById(123L)).thenReturn(Optional.of(liveGeaendert));
        when(ausgangsGeschaeftsDokumentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Alle Helfer arbeiten auf dem SNAPSHOT-JSON, nie auf dem Live-JSON.
        when(ausgangsGeschaeftsDokumentService.sammleOptionaleAlternativIds(snapshotJson))
                .thenReturn(Set.of("alt-1"));
        when(ausgangsGeschaeftsDokumentService.summeAusgewaehlterAlternativenNetto(eq(snapshotJson), any()))
                .thenReturn(new BigDecimal("200.00"));
        when(ausgangsGeschaeftsDokumentService.bereitePositionenFuerTypwechsel(snapshotJson))
                .thenReturn(snapshotJson);
        when(ausgangsGeschaeftsDokumentService.markiereAlternativenAlsBeauftragt(eq(snapshotJson), any()))
                .thenReturn("{\"merged\":true}");
        when(ausgangsGeschaeftsDokumentService.erstelleZuAngenommenemPreis(any(), any())).thenReturn(null);

        DokumentFreigabe result = service.akzeptiere(
                "uuid-snap", "1.2.3.4", "UA", "max@mustermann.de",
                "Max", "Mustermann", "Max Mustermann", List.of("alt-1"));

        // Betrag aus Snapshot-Basis (1000), NICHT aus Live (9999): (1000+200)*1,19 = 1428,00.
        assertThat(result.getAkzeptierterBetrag()).isEqualByComparingTo("1428.00");
        assertThat(result.getAkzeptierteAlternativen()).isEqualTo("[\"alt-1\"]");

        // AB-Positionen + Netto stammen aus dem Snapshot (1000 + 200), nicht aus 9999.
        ArgumentCaptor<AusgangsGeschaeftsDokumentErstellenDto> captor =
                ArgumentCaptor.forClass(AusgangsGeschaeftsDokumentErstellenDto.class);
        verify(ausgangsGeschaeftsDokumentService).erstelleZuAngenommenemPreis(captor.capture(), any());
        assertThat(captor.getValue().getPositionenJson()).isEqualTo("{\"merged\":true}");
        assertThat(captor.getValue().getBetragNetto()).isEqualByComparingTo("1200.00");
    }

    /**
     * Nachtragsangebote sind – wie Angebote – digital freigebbar. Vor dieser
     * Erweiterung lieferte der Service nur für ANGEBOT einen Freigabe-Block.
     */
    @Test
    void erstelleFreigabeBlock_fuerNachtragsangebot_liefertFreigabeBlock() {
        AusgangsGeschaeftsDokument nachtrag = new AusgangsGeschaeftsDokument();
        nachtrag.setId(42L);
        nachtrag.setTyp(AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT);
        nachtrag.setDokumentNummer("NA-2026/06/00001");
        when(ausgangsGeschaeftsDokumentRepository.findById(42L)).thenReturn(Optional.of(nachtrag));
        when(repository.findByQuelle(any(), any())).thenReturn(List.of());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Optional<String> block = service.erstelleFreigabeBlockFuerDokument(
                42L, false, "test@example.com", null);

        assertThat(block).isPresent();
        assertThat(block.get()).contains("Nachtragsangebot");
    }

    // ============== Kein zweiter Annahme-Link nach digitaler Annahme ==============

    /**
     * Regression: Ein bereits digital angenommenes Angebot liess sich ueber den
     * DocumentEditor erneut per Mail versenden — und bekam dabei einen frischen,
     * gueltigen Annahme-Link. Damit konnte derselbe Vorgang ein zweites Mal
     * angenommen werden (anderer Unterzeichner, andere IP, andere Alternativ-Auswahl),
     * waehrend die bereits erzeugte Auftragsbestaetigung unveraendert blieb.
     * Jetzt: kein neuer Link, sondern ein Hinweis auf die bestehende Annahme.
     */
    @Test
    void erstelleFreigabeBlock_fuerBereitsAngenommenesAngebot_liefertHinweisStattAnnahmeLink() {
        AusgangsGeschaeftsDokument angenommen = new AusgangsGeschaeftsDokument();
        angenommen.setId(55L);
        angenommen.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angenommen.setDokumentNummer("ANG-2026/06/00001");
        angenommen.setDigitalAngenommen(true);
        when(ausgangsGeschaeftsDokumentRepository.findById(55L)).thenReturn(Optional.of(angenommen));

        DokumentFreigabe bestehende = new DokumentFreigabe();
        bestehende.setQuellTyp(FreigabeQuellTyp.AUSGANGS_DOKUMENT);
        bestehende.setQuellDokumentId(55L);
        bestehende.setStatus(FreigabeStatus.ACCEPTED);
        bestehende.setDokumentArt("Angebot");
        bestehende.setErstelltAm(LocalDateTime.of(2026, 6, 1, 9, 0));
        bestehende.setAkzeptiertAm(LocalDateTime.of(2026, 6, 3, 14, 30));
        when(repository.findByQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, List.of(55L)))
                .thenReturn(List.of(bestehende));

        Optional<String> block = service.erstelleFreigabeBlockFuerDokument(
                55L, false, "max@mustermann.de", "angebot.pdf");

        assertThat(block).isPresent();
        assertThat(block.get()).contains("bereits angenommen");
        assertThat(block.get()).contains("03.06.2026");
        // Entscheidend: kein klickbarer Annahme-Link mehr in der Mail.
        assertThat(block.get()).doesNotContain("/freigabe/");
        assertThat(block.get()).doesNotContain("Jetzt ansehen und annehmen");
        // Und keine neue Freigabe in der Datenbank.
        verify(repository, org.mockito.Mockito.never()).save(any(DokumentFreigabe.class));
    }

    /**
     * Ein Alt-Link, der vor der Annahme verschickt wurde, steht sonst weiter auf
     * PENDING: Die oeffentliche Freigabe-Seite zeigt dem Kunden dann noch das
     * Annahme-Formular und wirft erst beim Absenden 410. Ausserdem bliebe die
     * zugehoerige PDF auf der Platte liegen.
     */
    @Test
    void erstelleFreigabeBlock_fuerBereitsAngenommenesAngebot_ziehtNochOffeneAltLinksZurueck() {
        AusgangsGeschaeftsDokument angenommen = new AusgangsGeschaeftsDokument();
        angenommen.setId(57L);
        angenommen.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angenommen.setDokumentNummer("ANG-2026/06/00003");
        angenommen.setDigitalAngenommen(true);
        when(ausgangsGeschaeftsDokumentRepository.findById(57L)).thenReturn(Optional.of(angenommen));

        DokumentFreigabe akzeptiert = new DokumentFreigabe();
        akzeptiert.setUuid("uuid-akzeptiert");
        akzeptiert.setQuellTyp(FreigabeQuellTyp.AUSGANGS_DOKUMENT);
        akzeptiert.setQuellDokumentId(57L);
        akzeptiert.setStatus(FreigabeStatus.ACCEPTED);
        akzeptiert.setErstelltAm(LocalDateTime.of(2026, 6, 1, 9, 0));
        akzeptiert.setAkzeptiertAm(LocalDateTime.of(2026, 6, 3, 14, 30));

        DokumentFreigabe nochOffen = new DokumentFreigabe();
        nochOffen.setUuid("uuid-alt-link");
        nochOffen.setQuellTyp(FreigabeQuellTyp.AUSGANGS_DOKUMENT);
        nochOffen.setQuellDokumentId(57L);
        nochOffen.setStatus(FreigabeStatus.PENDING);
        nochOffen.setErstelltAm(LocalDateTime.of(2026, 6, 2, 8, 0));
        nochOffen.setDokumentDatei("angebot-alt.pdf");

        when(repository.findByQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, List.of(57L)))
                .thenReturn(List.of(akzeptiert, nochOffen));

        service.erstelleFreigabeBlockFuerDokument(57L, false, "max@mustermann.de", null);

        assertThat(nochOffen.getStatus()).isEqualTo(FreigabeStatus.REVOKED);
        // Der alte Link liefert keine PDF mehr; die Datei selbst gehört zum Dokument und bleibt.
        assertThat(nochOffen.getDokumentDatei()).isNull();
        // Der Beweis der ersten Annahme bleibt unangetastet.
        assertThat(akzeptiert.getStatus()).isEqualTo(FreigabeStatus.ACCEPTED);
    }

    /**
     * Das alte Anfrage-/Projekt-Dokumentsystem kennt kein {@code digitalAngenommen}-Flag.
     * Dort schuetzt nur die Freigabe-Historie selbst: Existiert zu derselben Quelle
     * schon eine akzeptierte Freigabe, ist der Vorgang abgeschlossen.
     */
    @Test
    void akzeptiere_imAltsystem_mitBereitsAkzeptierterFreigabe_wirftIllegalStateException() {
        DokumentFreigabe zweiterLink = new DokumentFreigabe();
        zweiterLink.setUuid("uuid-projekt-zweit");
        zweiterLink.setQuellTyp(FreigabeQuellTyp.PROJEKT);
        zweiterLink.setQuellDokumentId(900L);
        zweiterLink.setDokumentArt("Angebot");
        zweiterLink.setStatus(FreigabeStatus.PENDING);
        zweiterLink.setErstelltAm(LocalDateTime.now().minusHours(1));
        zweiterLink.setAblaufDatum(LocalDateTime.now().plusDays(14));
        when(repository.findByUuid("uuid-projekt-zweit")).thenReturn(Optional.of(zweiterLink));

        DokumentFreigabe ersterAngenommen = new DokumentFreigabe();
        ersterAngenommen.setUuid("uuid-projekt-erst");
        ersterAngenommen.setQuellTyp(FreigabeQuellTyp.PROJEKT);
        ersterAngenommen.setQuellDokumentId(900L);
        ersterAngenommen.setStatus(FreigabeStatus.ACCEPTED);
        ersterAngenommen.setErstelltAm(LocalDateTime.now().minusDays(3));
        ersterAngenommen.setAkzeptiertAm(LocalDateTime.now().minusDays(2));
        when(repository.findByQuelle(FreigabeQuellTyp.PROJEKT, List.of(900L)))
                .thenReturn(List.of(ersterAngenommen, zweiterLink));

        assertThatThrownBy(() -> service.akzeptiere(
                "uuid-projekt-zweit", "1.2.3.4", "UA", "erika@musterfrau.de",
                "Erika", "Musterfrau", "Erika Musterfrau"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("bereits angenommen");

        assertThat(zweiterLink.getStatus()).isEqualTo(FreigabeStatus.PENDING);
        assertThat(zweiterLink.getHashAcceptance()).isNull();
    }

    /**
     * Zweite Verteidigungslinie: Auch ein direkter Service-Aufruf (an der
     * Mail-Vorlage vorbei) darf zu einem angenommenen Dokument keinen neuen
     * Token mehr ausstellen.
     */
    @Test
    void erstelleFuerAusgangsGeschaeftsDokument_beiDigitalAngenommen_wirftIllegalStateException() {
        AusgangsGeschaeftsDokument angenommen = new AusgangsGeschaeftsDokument();
        angenommen.setId(56L);
        angenommen.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angenommen.setDokumentNummer("ANG-2026/06/00002");
        angenommen.setDigitalAngenommen(true);

        assertThatThrownBy(() -> service.erstelleFuerAusgangsGeschaeftsDokument(
                angenommen, "max@mustermann.de", "angebot.pdf"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("bereits angenommen");

        verify(repository, org.mockito.Mockito.never()).save(any(DokumentFreigabe.class));
    }

    /**
     * Alt-Links, die vor dem Fix schon im Postfach des Kunden liegen, muessen
     * ebenfalls ins Leere laufen — sonst bliebe die Doppel-Annahme ueber genau
     * diese Mails weiter moeglich.
     */
    @Test
    void akzeptiere_wennQuelldokumentBereitsAngenommen_wirftIllegalStateException() {
        DokumentFreigabe zweiterLink = pendingFreigabe("uuid-zweiter-link");
        when(repository.findByUuid("uuid-zweiter-link")).thenReturn(Optional.of(zweiterLink));

        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(123L);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angebot.setDigitalAngenommen(true);
        when(ausgangsGeschaeftsDokumentRepository.findById(123L)).thenReturn(Optional.of(angebot));

        assertThatThrownBy(() -> service.akzeptiere(
                "uuid-zweiter-link", "1.2.3.4", "UA", "erika@musterfrau.de",
                "Erika", "Musterfrau", "Erika Musterfrau"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("bereits angenommen");

        // Die zweite Annahme darf nichts an der Beweislage aendern.
        assertThat(zweiterLink.getStatus()).isEqualTo(FreigabeStatus.PENDING);
        assertThat(zweiterLink.getHashAcceptance()).isNull();
    }

    /**
     * Regression fuer den async AB-Versand: Die Auto-AB-Mail darf erst NACH dem
     * Commit der Annahme-Transaktion (via afterCommit + TaskExecutor) rausgehen
     * — sonst blockiert SMTP-Latenz die Kundenantwort und ein Lock-Timeout der
     * Mail-Archivierung koennte die bereits gespeicherte Annahme kippen.
     */
    @Test
    void akzeptiere_verschicktAutoAbErstNachCommitUeberTaskExecutor() {
        DokumentFreigabe pending = pendingFreigabe("uuid-async-ab");
        pending.setKundeEmail("max@example.de");
        when(repository.findByUuid("uuid-async-ab")).thenReturn(Optional.of(pending));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(123L);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        when(ausgangsGeschaeftsDokumentRepository.findById(123L)).thenReturn(Optional.of(angebot));
        when(ausgangsGeschaeftsDokumentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
        ab.setId(777L);
        ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        when(ausgangsGeschaeftsDokumentService.erstelleZuAngenommenemPreis(any(), any())).thenReturn(ab);

        org.mockito.Mockito.doAnswer(inv -> { ((Runnable) inv.getArgument(0)).run(); return null; })
                .when(taskExecutor).execute(any());

        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.akzeptiere("uuid-async-ab", "1.2.3.4", "UA", "max@example.de",
                    "Max", "Mustermann", "Max Mustermann", null);

            // Vor dem Commit darf nichts rausgehen.
            verify(autoAuftragsbestaetigungVersandService, org.mockito.Mockito.never())
                    .versendeNachAnnahme(any(), any(), any());

            for (org.springframework.transaction.support.TransactionSynchronization sync
                    : org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
            }
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }

        verify(autoAuftragsbestaetigungVersandService).versendeNachAnnahme(
                eq(777L), eq("max@example.de"), eq("uuid-async-ab"));
    }

    /**
     * Regression (Produktivfall 19.08.2026): Anfrage/Projekt/Kunde hatten beim Versenden des
     * Angebots keine E-Mail hinterlegt, das "An:"-Feld im Versand-Dialog blieb leer und damit
     * auch freigabe.kundeEmail (siehe erstelleFreigabeBlockFuerDokument). Der Auto-AB-Versand
     * lief bisher lautlos ins Leere — kein Log, keine Mail. Die Kundentabelle liefert hier den
     * Fallback: jedes AusgangsGeschaeftsDokument hat einen Kunden (Rechnungsadresse).
     *
     * <p>Akzeptanz-E-Mail (vom Kunden im Freigabe-Formular eingetippt, client-geliefert) und
     * Kunden-Stammdaten-Adresse sind bewusst UNTERSCHIEDLICH: {@link #akzeptiere} darf niemals
     * die client-gelieferte Adresse als Versand-Empfänger nutzen (das wäre "beliebige Adresse
     * per Freigabe-Link"), sondern ausschließlich die serverseitige Kundentabelle.</p>
     */
    @Test
    void akzeptiere_ohneKundeEmailAnDerFreigabe_faelltAufKundentabelleZurueck() {
        DokumentFreigabe pending = pendingFreigabe("uuid-ohne-freigabe-email");
        pending.setKundeEmail(null); // Anfrage/Projekt/Kunde hatten beim Versand keine E-Mail
        when(repository.findByUuid("uuid-ohne-freigabe-email")).thenReturn(Optional.of(pending));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Kunde kunde = new Kunde();
        kunde.setId(9L);
        kunde.setKundenEmails(List.of("stammdaten@example.de"));

        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(123L);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angebot.setKunde(kunde);
        when(ausgangsGeschaeftsDokumentRepository.findById(123L)).thenReturn(Optional.of(angebot));
        when(ausgangsGeschaeftsDokumentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
        ab.setId(778L);
        ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        ab.setKunde(kunde);
        when(ausgangsGeschaeftsDokumentService.erstelleZuAngenommenemPreis(any(), any())).thenReturn(ab);

        org.mockito.Mockito.doAnswer(inv -> { ((Runnable) inv.getArgument(0)).run(); return null; })
                .when(taskExecutor).execute(any());

        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            // "klick@example.de" ist die vom Kunden im Freigabe-Formular eingetippte Adresse —
            // die darf NICHT im Versand landen, nur "stammdaten@example.de" aus der Kundentabelle.
            service.akzeptiere("uuid-ohne-freigabe-email", "1.2.3.4", "UA", "klick@example.de",
                    "Max", "Mustermann", "Max Mustermann", null);

            for (org.springframework.transaction.support.TransactionSynchronization sync
                    : org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
            }
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }

        verify(autoAuftragsbestaetigungVersandService).versendeNachAnnahme(
                eq(778L), eq("stammdaten@example.de"), eq("uuid-ohne-freigabe-email"));
    }

    /**
     * Gegenstück zum Fallback-Test oben: Liefert AUCH die Kundentabelle keine Adresse (kein
     * Kunde verknüpft oder Kunde ohne E-Mail), muss der Versand ausbleiben — aber sichtbar
     * (siehe log.warn in erzeugeAutoAuftragsbestaetigungWennAngebot), statt wie vor dem Fix
     * komplett unbemerkt zu verschwinden.
     */
    @Test
    void akzeptiere_ohneKundeEmailUndOhneKunde_versendetNichtUndWirftNicht() {
        DokumentFreigabe pending = pendingFreigabe("uuid-ganz-ohne-email");
        pending.setKundeEmail(null);
        when(repository.findByUuid("uuid-ganz-ohne-email")).thenReturn(Optional.of(pending));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(123L);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        // Kein Kunde verknuepft — Extremfall, den es laut Fachlichkeit eigentlich nicht geben
        // sollte (Kunde ist bei Anfrage/Projekt Pflicht), aber ermittleAutoVersandEmpfaenger
        // muss auch dann ohne NPE sauber "keine Adresse" liefern.
        when(ausgangsGeschaeftsDokumentRepository.findById(123L)).thenReturn(Optional.of(angebot));
        when(ausgangsGeschaeftsDokumentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
        ab.setId(779L);
        ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        ab.setDokumentNummer("AB-2026-0001");
        when(ausgangsGeschaeftsDokumentService.erstelleZuAngenommenemPreis(any(), any())).thenReturn(ab);

        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.akzeptiere("uuid-ganz-ohne-email", "1.2.3.4", "UA", "klick@example.de",
                    "Max", "Mustermann", "Max Mustermann", null);

            for (org.springframework.transaction.support.TransactionSynchronization sync
                    : org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
            }
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }

        verify(autoAuftragsbestaetigungVersandService, org.mockito.Mockito.never())
                .versendeNachAnnahme(any(), any(), any());
        verify(taskExecutor, org.mockito.Mockito.never()).execute(any());
    }

    /**
     * Unsere Mails haben keinen text/plain-Teil (SmtpHtmlMailSender und EmailService bauen
     * beide mixed → related → nur text/html). Wer HTML abschaltet, bekommt vom Mail-Programm
     * nur den gestrippten Text zu sehen — und darin überlebt ein href="" nicht. Die
     * Freigabe-Adresse muss deshalb zusätzlich als sichtbarer Klartext im Block stehen,
     * sonst kommt dieser Empfänger nicht mehr an sein Angebot.
     *
     * Gestrippt wird mit {@link EmailHtmlSanitizer#htmlToPlainText}, weil derselbe Weg auch
     * produktiv genutzt wird — ein handgerollter Tag-Regex im Test würde eine strengere
     * Bedingung prüfen als real gilt (er dekodiert keine HTML-Entities).
     */
    @Test
    void freigabeBlock_zeigtDieAdresseAuchOhneHtmlDarstellung() {
        String url = "https://example.test/freigabe/c97b2b03-ef93-49c1-80c4-4859b6e5d94e";

        String html = DokumentFreigabeService.buildFreigabeBlockHtml(
                url, "Angebot", 14, LocalDateTime.of(2026, 8, 20, 9, 33));

        // Button verlinkt korrekt …
        assertThat(html).contains("href=\"" + url + "\"");
        // … und die Adresse steht zusätzlich als sichtbarer Text im Block.
        String nurText = EmailHtmlSanitizer.htmlToPlainText(html);
        assertThat(nurText).contains(url);
        assertThat(nurText).contains("bis zum 20.08.2026");
    }

    /**
     * Eine URL mit Query-Parametern wird im href als {@code &amp;} escaped (HTML-konform),
     * muss beim Empfänger aber wieder als echtes {@code &} ankommen — sonst führt der
     * Klartext-Fallback ins Leere.
     */
    @Test
    void freigabeBlock_haeltEineUrlMitQueryParameternHeil() {
        String url = "https://example.test/freigabe/abc?quelle=mail&lang=de";

        String html = DokumentFreigabeService.buildFreigabeBlockHtml(url, "Angebot", 14, null);

        assertThat(html).contains("href=\"https://example.test/freigabe/abc?quelle=mail&amp;lang=de\"");
        assertThat(EmailHtmlSanitizer.htmlToPlainText(html)).contains(url);
    }

    /**
     * Ein Klick-Ziel reicht nicht: Der Button ist eine Tabellenzelle mit bgcolor,
     * weil Outlook Hintergrundfarben auf {@code <a>} ignoriert.
     */
    @Test
    void freigabeBlock_bautDenButtonAlsTabellenzelleMitBgcolor() {
        String html = DokumentFreigabeService.buildFreigabeBlockHtml(
                "https://example.test/freigabe/abc", "Auftragsbestätigung", 14, null);

        assertThat(html).contains("bgcolor=\"#500010\"");
        assertThat(html).contains("Auftragsbestätigung digital prüfen und annehmen");
    }

    /** Ohne Dokumentart bleibt der Text lesbar statt "null digital prüfen und annehmen". */
    @Test
    void freigabeBlock_faelltOhneDokumentartAufDokumentZurueck() {
        String html = DokumentFreigabeService.buildFreigabeBlockHtml(
                "https://example.test/freigabe/abc", "  ", 14, null);

        assertThat(html).contains("Dokument digital prüfen und annehmen");
        assertThat(html).doesNotContain("null");
    }

    /**
     * Tageszahl und Ablaufdatum im Mail-Text müssen zur gespeicherten Freigabe passen, auf allen
     * drei Wegen (neues Dokumentsystem, altes Anfrage- und altes Projekt-Dokument). Sonst stünde
     * "14 Tage" im Text, während das Datum 30 Tage in der Zukunft liegt. Werte außerhalb 1–365
     * fallen für beide Angaben auf 14 Tage zurück.
     */
    @ParameterizedTest
    @CsvSource({
            "AUSGANGS_DOKUMENT, 30, 30", "ANFRAGE, 30, 30", "PROJEKT, 30, 30",
            "AUSGANGS_DOKUMENT, 0, 14", "ANFRAGE, 366, 14", "PROJEKT, -1, 14" })
    void erstelleFreigabeBlock_nenntTageszahlUndAblaufdatumDerGespeichertenFreigabe(
            FreigabeQuellTyp quelle, int gewaehlt, int erwarteteTage) {
        switch (quelle) {
            case AUSGANGS_DOKUMENT -> {
                AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
                angebot.setId(44L);
                angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
                when(ausgangsGeschaeftsDokumentRepository.findById(44L)).thenReturn(Optional.of(angebot));
            }
            case ANFRAGE -> {
                AnfrageGeschaeftsdokument angebot = new AnfrageGeschaeftsdokument();
                angebot.setId(44L);
                angebot.setGeschaeftsdokumentart("Angebot");
                when(anfrageDokumentRepository.findById(44L)).thenReturn(Optional.of(angebot));
            }
            case PROJEKT -> {
                ProjektGeschaeftsdokument angebot = new ProjektGeschaeftsdokument();
                angebot.setId(44L);
                angebot.setGeschaeftsdokumentart("Angebot");
                when(projektDokumentRepository.findById(44L)).thenReturn(Optional.of(angebot));
            }
        }
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Optional<String> block = service.erstelleFreigabeBlockFuerDokument(
                44L, quelle == FreigabeQuellTyp.ANFRAGE, "max@mustermann.example", null, gewaehlt);

        ArgumentCaptor<DokumentFreigabe> gespeichert = ArgumentCaptor.forClass(DokumentFreigabe.class);
        verify(repository).save(gespeichert.capture());
        DokumentFreigabe freigabe = gespeichert.getValue();
        assertThat(freigabe.getQuellTyp()).isEqualTo(quelle);
        assertThat(ChronoUnit.DAYS.between(freigabe.getErstelltAm(), freigabe.getAblaufDatum())).isEqualTo(erwarteteTage);
        assertThat(block).isPresent();
        assertThat(block.get()).contains("Der Link ist " + erwarteteTage + " Tage gültig (bis zum "
                + freigabe.getAblaufDatum().format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) + ").");
    }

    /** Ein-Tages-Gültigkeit darf nicht "1 Tage" heißen. */
    @Test
    void freigabeBlock_formuliertEinenEinzelnenTagKorrekt() {
        String html = DokumentFreigabeService.buildFreigabeBlockHtml(
                "https://example.test/freigabe/abc", "Angebot", 1, null);

        assertThat(html).contains("1 Tag gültig");
        assertThat(html).doesNotContain("1 Tage");
    }

    /** Die Dokumentart kommt aus der DB und wird ungeprüft in die Mail gesetzt → escapen. */
    @Test
    void freigabeBlock_escaptDieDokumentart() {
        String html = DokumentFreigabeService.buildFreigabeBlockHtml(
                "https://example.test/freigabe/abc", "<script>alert(1)</script>", 14, null);

        assertThat(html).doesNotContain("<script>");
        assertThat(html).contains("&lt;script&gt;");
    }

    // ─── Pflichtwahl je Alternativgruppe ────────────────────────────────────
    // Der Kunde MUSS je Entweder-Oder-Gruppe genau eine Variante waehlen. Die
    // Website sperrt den CTA bereits clientseitig; diese Pruefung ist der
    // Backstop gegen einen manipulierten Client, der die teure Variante einfach
    // weglaesst.

    /** DSGVO: ausschliesslich Dummy-Daten. */
    private static final String GRUPPEN_SNAPSHOT = """
        [
          {"id":"a","type":"SERVICE","title":"Stahlkonstruktion","quantity":1,"price":6800},
          {"id":"b","type":"SERVICE","title":"Gelaender Edelstahl","quantity":1,"price":1240,
           "optional":true,"alternativGruppe":"Gelaender"},
          {"id":"c","type":"SERVICE","title":"Gelaender verzinkt","quantity":1,"price":890,
           "optional":true,"alternativGruppe":"Gelaender"}
        ]
        """;

    /** PENDING-Freigabe mit Snapshot, der genau eine Alternativgruppe fuehrt. */
    private DokumentFreigabe freigabeMitGruppe(String uuid) {
        DokumentFreigabe f = pendingFreigabe(uuid);
        f.setPositionenSnapshot(GRUPPEN_SNAPSHOT);
        f.setBasisNetto(new BigDecimal("6800.00"));
        f.setMwstSatz(new BigDecimal("0.19"));
        return f;
    }

    private DokumentFreigabe annehmen(String uuid, List<String> auswahl) {
        return service.akzeptiere(uuid, "192.0.2.1", "UA", "max@mustermann.de",
                "Max", "Mustermann", "Max Mustermann", auswahl);
    }

    @Test
    void akzeptiere_ohneWahl_wirdAbgelehntWennEineGruppeExistiert() {
        DokumentFreigabe f = freigabeMitGruppe("uuid-gruppe-leer");
        when(repository.findByUuid("uuid-gruppe-leer")).thenReturn(Optional.of(f));
        when(ausgangsGeschaeftsDokumentService.sammleOptionaleAlternativIds(GRUPPEN_SNAPSHOT))
                .thenReturn(Set.of("b", "c"));
        when(ausgangsGeschaeftsDokumentService.sammleAlternativGruppen(GRUPPEN_SNAPSHOT))
                .thenReturn(Map.of("Gelaender", Set.of("b", "c")));

        assertThatThrownBy(() -> annehmen("uuid-gruppe-leer", List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Gelaender");
    }

    @Test
    void akzeptiere_zweiVariantenDerselbenGruppe_wirdAbgelehnt() {
        DokumentFreigabe f = freigabeMitGruppe("uuid-gruppe-zwei");
        when(repository.findByUuid("uuid-gruppe-zwei")).thenReturn(Optional.of(f));
        when(ausgangsGeschaeftsDokumentService.sammleOptionaleAlternativIds(GRUPPEN_SNAPSHOT))
                .thenReturn(Set.of("b", "c"));
        when(ausgangsGeschaeftsDokumentService.sammleAlternativGruppen(GRUPPEN_SNAPSHOT))
                .thenReturn(Map.of("Gelaender", Set.of("b", "c")));

        assertThatThrownBy(() -> annehmen("uuid-gruppe-zwei", List.of("b", "c")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nur eine");
    }

    @Test
    void akzeptiere_genauEineVarianteJeGruppe_wirdAngenommen() {
        DokumentFreigabe f = freigabeMitGruppe("uuid-gruppe-ok");
        when(repository.findByUuid("uuid-gruppe-ok")).thenReturn(Optional.of(f));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(ausgangsGeschaeftsDokumentService.sammleOptionaleAlternativIds(GRUPPEN_SNAPSHOT))
                .thenReturn(Set.of("b", "c"));
        when(ausgangsGeschaeftsDokumentService.sammleAlternativGruppen(GRUPPEN_SNAPSHOT))
                .thenReturn(Map.of("Gelaender", Set.of("b", "c")));
        when(ausgangsGeschaeftsDokumentService.summeAusgewaehlterAlternativenNetto(eq(GRUPPEN_SNAPSHOT), any()))
                .thenReturn(new BigDecimal("1240.00"));

        DokumentFreigabe result = annehmen("uuid-gruppe-ok", List.of("b"));

        assertThat(result.getStatus()).isEqualTo(FreigabeStatus.ACCEPTED);
        assertThat(result.getAkzeptierteAlternativen()).isEqualTo("[\"b\"]");
    }

    @Test
    void akzeptiere_dokumentOhneGruppen_bleibtOhneWahlAnnehmbar() {
        DokumentFreigabe f = freigabeMitGruppe("uuid-ohne-gruppe");
        String ohneGruppen = """
            [{"id":"a","type":"SERVICE","title":"Stahl","quantity":1,"price":100}]
            """;
        f.setPositionenSnapshot(ohneGruppen);
        when(repository.findByUuid("uuid-ohne-gruppe")).thenReturn(Optional.of(f));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(ausgangsGeschaeftsDokumentService.sammleOptionaleAlternativIds(ohneGruppen))
                .thenReturn(Set.of());
        when(ausgangsGeschaeftsDokumentService.sammleAlternativGruppen(ohneGruppen))
                .thenReturn(Map.of());

        DokumentFreigabe result = annehmen("uuid-ohne-gruppe", List.of());

        assertThat(result.getStatus()).isEqualTo(FreigabeStatus.ACCEPTED);
        assertThat(result.getAkzeptierteAlternativen()).isNull();
    }

    @Test
    void akzeptiere_altFreigabeOhneSnapshotUndOhneDokument_brichtNicht() {
        DokumentFreigabe f = freigabeMitGruppe("uuid-alt-ohne-snapshot");
        f.setPositionenSnapshot(null);
        when(repository.findByUuid("uuid-alt-ohne-snapshot")).thenReturn(Optional.of(f));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(ausgangsGeschaeftsDokumentRepository.findById(123L)).thenReturn(Optional.empty());

        DokumentFreigabe result = annehmen("uuid-alt-ohne-snapshot", List.of());

        assertThat(result.getStatus()).isEqualTo(FreigabeStatus.ACCEPTED);
    }

    /**
     * Helper: PENDING-Freigabe mit Hash und Salt-Init, sodass {@code akzeptiere}
     * den Acceptance-Hash berechnen kann ohne NPE.
     */
    private DokumentFreigabe pendingFreigabe(String uuid) {
        DokumentFreigabe f = new DokumentFreigabe();
        f.setUuid(uuid);
        f.setQuellTyp(FreigabeQuellTyp.AUSGANGS_DOKUMENT);
        f.setQuellDokumentId(123L);
        f.setDokumentNummer("ANG-2026-0001");
        f.setDokumentArt("Angebot");
        f.setKundeName("Mustermann GmbH");
        f.setStatus(FreigabeStatus.PENDING);
        f.setErstelltAm(LocalDateTime.now().minusHours(1));
        f.setAblaufDatum(LocalDateTime.now().plusDays(14));
        f.setHashOriginal("a".repeat(64));
        // hashSalt ist @Value-injiziert → für Tests via Reflection setzen.
        ReflectionTestUtils.setField(service, "hashSalt", "TEST_SALT");
        return f;
    }

    // ============== Annahme nur mit Bestätigungscode ==============

    @Test
    void akzeptiereMitCode_unbekannteUuid_wirft404Marker() {
        when(repository.findByUuidZumSperren("uuid-unbekannt")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.akzeptiereMitCode("uuid-unbekannt", "1.2.3.4", "UA", null,
                "Max", "Mustermann", "Max Mustermann", null, "123456"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(DokumentFreigabeService.UNBEKANNTE_UUID_MESSAGE);
    }

    @Test
    void akzeptiereMitCode_offeneFreigabe_prueftCodeVorDerAnnahme() {
        DokumentFreigabe pending = pendingFreigabe("uuid-code-ok");
        when(repository.findByUuidZumSperren("uuid-code-ok")).thenReturn(Optional.of(pending));
        when(repository.findByUuid("uuid-code-ok")).thenReturn(Optional.of(pending));
        when(repository.save(any(DokumentFreigabe.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ausgangsGeschaeftsDokumentRepository.findById(any())).thenReturn(Optional.empty());

        DokumentFreigabe result = service.akzeptiereMitCode("uuid-code-ok", "1.2.3.4", "UA", null,
                "Max", "Mustermann", "Max Mustermann", null, "123456");

        verify(freigabeCodeService).pruefeUndVerbrauche(pending, "123456");
        assertThat(result.getStatus()).isEqualTo(FreigabeStatus.ACCEPTED);
    }

    @Test
    void akzeptiereMitCode_falscherCode_nimmtNichtAn() {
        DokumentFreigabe pending = pendingFreigabe("uuid-code-falsch");
        when(repository.findByUuidZumSperren("uuid-code-falsch")).thenReturn(Optional.of(pending));
        doThrow(new FreigabeCodeException(FreigabeCodeException.Grund.FALSCH, "Der Code stimmt nicht.", 4))
                .when(freigabeCodeService).pruefeUndVerbrauche(pending, "000000");

        assertThatThrownBy(() -> service.akzeptiereMitCode("uuid-code-falsch", "1.2.3.4", "UA", null,
                "Max", "Mustermann", "Max Mustermann", null, "000000"))
                .isInstanceOf(FreigabeCodeException.class);

        assertThat(pending.getStatus()).isEqualTo(FreigabeStatus.PENDING);
        verify(repository, never()).findByUuid(any());
        verify(repository, never()).save(any());
    }

    @Test
    void akzeptiereMitCode_bereitsAngenommen_bleibtIdempotentOhneCodepruefung() {
        DokumentFreigabe angenommen = pendingFreigabe("uuid-code-doppelklick");
        angenommen.setStatus(FreigabeStatus.ACCEPTED);
        angenommen.setUnterzeichnerName("Erika Musterfrau");
        when(repository.findByUuidZumSperren("uuid-code-doppelklick")).thenReturn(Optional.of(angenommen));
        when(repository.findByUuid("uuid-code-doppelklick")).thenReturn(Optional.of(angenommen));

        DokumentFreigabe result = service.akzeptiereMitCode("uuid-code-doppelklick", "1.2.3.4", "UA", null,
                "Max", "Mustermann", "Max Mustermann", null, "999999");

        assertThat(result.getUnterzeichnerName()).isEqualTo("Erika Musterfrau");
        verify(freigabeCodeService, never()).pruefeUndVerbrauche(any(), any());
    }

    @Test
    void akzeptiereMitCode_abgelaufen_scheitertOhneCodepruefung() {
        DokumentFreigabe abgelaufen = pendingFreigabe("uuid-code-abgelaufen");
        abgelaufen.setAblaufDatum(LocalDateTime.now().minusDays(1));
        when(repository.findByUuidZumSperren("uuid-code-abgelaufen")).thenReturn(Optional.of(abgelaufen));
        when(repository.findByUuid("uuid-code-abgelaufen")).thenReturn(Optional.of(abgelaufen));

        assertThatThrownBy(() -> service.akzeptiereMitCode("uuid-code-abgelaufen", "1.2.3.4", "UA", null,
                "Max", "Mustermann", "Max Mustermann", null, "123456"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("abgelaufen");
        verify(freigabeCodeService, never()).pruefeUndVerbrauche(any(), any());
    }

    @Test
    void akzeptiereMitCode_zurueckgezogen_scheitertOhneCodepruefung() {
        DokumentFreigabe zurueck = pendingFreigabe("uuid-code-revoked");
        zurueck.setStatus(FreigabeStatus.REVOKED);
        when(repository.findByUuidZumSperren("uuid-code-revoked")).thenReturn(Optional.of(zurueck));
        when(repository.findByUuid("uuid-code-revoked")).thenReturn(Optional.of(zurueck));

        assertThatThrownBy(() -> service.akzeptiereMitCode("uuid-code-revoked", "1.2.3.4", "UA", null,
                "Max", "Mustermann", "Max Mustermann", null, "123456"))
                .isInstanceOf(IllegalStateException.class);
        verify(freigabeCodeService, never()).pruefeUndVerbrauche(any(), any());
    }

    @Test
    void akzeptiere_codeBestaetigungFliesstInDenHashEin_ohneCodeBleibtErGleich() {
        when(repository.save(any(DokumentFreigabe.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ausgangsGeschaeftsDokumentRepository.findById(any())).thenReturn(Optional.empty());
        LocalDateTime zeit = LocalDateTime.of(2026, 10, 11, 14, 5);

        DokumentFreigabe ohneCode = pendingFreigabe("uuid-hash");
        when(repository.findByUuid("uuid-hash")).thenReturn(Optional.of(ohneCode));
        String hashOhne = service.akzeptiere("uuid-hash", "1.2.3.4", "UA", null, "Max", "Mustermann", "Max Mustermann")
                .getHashAcceptance();

        DokumentFreigabe mitCode = pendingFreigabe("uuid-hash");
        mitCode.setCodeBestaetigtAm(zeit);
        mitCode.setCodeBestaetigtEmail("max@example.de");
        when(repository.findByUuid("uuid-hash")).thenReturn(Optional.of(mitCode));
        String hashMit = service.akzeptiere("uuid-hash", "1.2.3.4", "UA", null, "Max", "Mustermann", "Max Mustermann")
                .getHashAcceptance();

        DokumentFreigabe mitCodeOhneAdresse = pendingFreigabe("uuid-hash");
        mitCodeOhneAdresse.setCodeBestaetigtAm(zeit);
        when(repository.findByUuid("uuid-hash")).thenReturn(Optional.of(mitCodeOhneAdresse));
        String hashOhneAdresse = service.akzeptiere("uuid-hash", "1.2.3.4", "UA", null, "Max", "Mustermann", "Max Mustermann")
                .getHashAcceptance();

        assertThat(hashMit).hasSize(64).isNotEqualTo(hashOhne).isNotEqualTo(hashOhneAdresse);
    }

    // ── Rechtsnachweis (V423): Zustimmung zum vorzeitigen Beginn, Textstände, Knopf ──

    @Test
    void akzeptiereMitCode_speichertBereinigtenRechtsnachweis() {
        DokumentFreigabe pending = pendingFreigabe("uuid-recht");
        when(repository.findByUuidZumSperren("uuid-recht")).thenReturn(Optional.of(pending));
        when(repository.findByUuid("uuid-recht")).thenReturn(Optional.of(pending));
        when(repository.save(any(DokumentFreigabe.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ausgangsGeschaeftsDokumentRepository.findById(any())).thenReturn(Optional.empty());

        DokumentFreigabe result = service.akzeptiereMitCode("uuid-recht", "1.2.3.4", "UA", null,
                "Max", "Mustermann", "Max Mustermann", null, "123456",
                new FreigabeErklaerung(true, " 2026-10-13 ", "2026-10-13",
                        "Ich beauftrage\nAngebot  ANG-2026-0001 verbindlich.", "x".repeat(150)));

        assertThat(result.getVorzeitigerBeginn()).isTrue();
        assertThat(result.getWiderrufStand()).isEqualTo("2026-10-13");
        assertThat(result.getDatenschutzStand()).isEqualTo("2026-10-13");
        assertThat(result.getBestaetigungText()).isEqualTo("Ich beauftrage Angebot ANG-2026-0001 verbindlich.");
        assertThat(result.getKnopfText()).hasSize(100);
    }

    @Test
    void akzeptiere_bestaetigungTextMitFremdemDokument_wirdNichtGespeichert() {
        DokumentFreigabe pending = pendingFreigabe("uuid-fremd");
        when(repository.findByUuid("uuid-fremd")).thenReturn(Optional.of(pending));
        when(repository.save(any(DokumentFreigabe.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ausgangsGeschaeftsDokumentRepository.findById(any())).thenReturn(Optional.empty());

        DokumentFreigabe result = service.akzeptiere("uuid-fremd", "1.2.3.4", "UA", null,
                "Max", "Mustermann", "Max Mustermann", null,
                new FreigabeErklaerung(true, "2026-10-13", null, "Ich beauftrage nichts verbindlich.", "Knopf"));

        assertThat(result.getBestaetigungText()).isNull();
        assertThat(result.getVorzeitigerBeginn()).isTrue();
        assertThat(result.getKnopfText()).isEqualTo("Knopf");
    }

    @Test
    void akzeptiere_bestaetigungTextOhneDokumentbezeichnung_wirdNichtGespeichert() {
        DokumentFreigabe pending = pendingFreigabe("uuid-leer");
        pending.setDokumentArt(null);
        pending.setDokumentNummer(null);
        when(repository.findByUuid("uuid-leer")).thenReturn(Optional.of(pending));
        when(repository.save(any(DokumentFreigabe.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ausgangsGeschaeftsDokumentRepository.findById(any())).thenReturn(Optional.empty());

        DokumentFreigabe result = service.akzeptiere("uuid-leer", "1.2.3.4", "UA", null,
                "Max", "Mustermann", "Max Mustermann", null,
                new FreigabeErklaerung(null, null, null, "Ich beauftrage Angebot.", null));

        assertThat(result.getBestaetigungText()).isNull();
    }

    @Test
    void akzeptiere_ohneWahlpositionen_abBekommtBetragUndVerlaufNenntEntscheidung() {
        DokumentFreigabe pending = pendingFreigabe("uuid-verlauf");
        when(repository.findByUuid("uuid-verlauf")).thenReturn(Optional.of(pending));
        when(repository.save(any(DokumentFreigabe.class))).thenAnswer(inv -> inv.getArgument(0));

        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(123L);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angebot.setPositionenJson("{\"blocks\":[]}");
        angebot.setBetragNetto(new BigDecimal("1000.00"));
        angebot.setMwstSatz(new BigDecimal("0.19"));
        when(ausgangsGeschaeftsDokumentRepository.findById(123L)).thenReturn(Optional.of(angebot));
        when(ausgangsGeschaeftsDokumentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
        ab.setId(124L);
        ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        when(ausgangsGeschaeftsDokumentService.erstelleZuAngenommenemPreis(any(), any())).thenReturn(ab);

        service.akzeptiere("uuid-verlauf", "192.0.2.10", "UA", "max@example.com",
                "Max", "Mustermann", "Max Mustermann", null,
                new FreigabeErklaerung(false, "2026-10-13", "2026-10-13",
                        "Ich beauftrage Angebot ANG-2026-0001 verbindlich und zahlungspflichtig.",
                        "Zahlungspflichtig beauftragen", "Ich verlange ausdrücklich einen früheren Beginn."));

        // Ohne Wahlpositionen erbt die AB den Betrag des Angebots – sonst stünde im Verlauf „–“.
        ArgumentCaptor<AusgangsGeschaeftsDokumentErstellenDto> dto =
                ArgumentCaptor.forClass(AusgangsGeschaeftsDokumentErstellenDto.class);
        ArgumentCaptor<DokumentSteuer> steuer = ArgumentCaptor.forClass(DokumentSteuer.class);
        verify(ausgangsGeschaeftsDokumentService).erstelleZuAngenommenemPreis(dto.capture(), steuer.capture());
        assertThat(dto.getValue().getBetragNetto()).isEqualByComparingTo("1000.00");
        assertThat(steuer.getValue().satz()).isEqualByComparingTo("0.19");

        // Beide Verlaufseinträge nennen, ob der Kunde einen früheren Beginn verlangt hat.
        ArgumentCaptor<String> angebotText = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> abText = ArgumentCaptor.forClass(String.class);
        verify(ausgangsGeschaeftsDokumentAuditService)
                .protokolliereDigitaleAnnahme(eq(angebot), eq("192.0.2.10"), angebotText.capture());
        verify(ausgangsGeschaeftsDokumentAuditService)
                .protokolliereDigitaleAnnahme(eq(ab), eq("192.0.2.10"), abText.capture());
        assertThat(angebotText.getValue())
                .startsWith("Digitale Annahme von Angebot ANG-2026-0001 am ")
                // Lückenlos: eingetragener Name, beide Häkchen mit Wortlaut, Knopf, Fassungen, voller Hash
                .contains(" Eingetragener Name: Vorname „Max“, Nachname „Mustermann“.")
                .contains(" Pflicht-Häkchen gesetzt: „Ich beauftrage Angebot ANG-2026-0001 verbindlich und zahlungspflichtig.“ ")
                .contains(" Freiwilliges Häkchen nicht gesetzt: „Ich verlange ausdrücklich einen früheren Beginn.“ ")
                .contains("Erst nach Ablauf der Widerrufsfrist beginnen (bis ")
                .contains(" Ausgelöst mit dem Knopf „Zahlungspflichtig beauftragen“.")
                .contains(" Geltende Fassungen: Widerrufsbelehrung Stand 13.10.2026, Datenschutzerklärung Stand 13.10.2026.")
                .endsWith(" Annahme-Hash: " + pending.getHashAcceptance() + ".");
        assertThat(pending.getVorzeitigerBeginnText()).isEqualTo("Ich verlange ausdrücklich einen früheren Beginn.");
        assertThat(abText.getValue())
                .startsWith("Automatisch erstellt nach digitaler Annahme von Angebot ANG-2026-0001")
                .contains("Freiwilliges Häkchen nicht gesetzt");
    }

    @Test
    void annahmeNachweisFuerVerlauf_mitCodeUndVorzeitigemBeginn() {
        DokumentFreigabe f = pendingFreigabe("uuid-text");
        f.setUnterzeichnerVorname("Max");
        f.setUnterzeichnerNachname("Mustermann");
        f.setUnterzeichnerName("Max Mustermann");
        f.setAkzeptiertAm(LocalDateTime.of(2026, 10, 30, 12, 26));
        f.setCodeBestaetigtAm(LocalDateTime.of(2026, 10, 30, 12, 25));
        f.setCodeBestaetigtEmail("max@example.com");
        f.setVorzeitigerBeginn(true);
        f.setHashAcceptance("b".repeat(64));

        assertThat(DokumentFreigabeService.annahmeNachweisFuerVerlauf(f, false, List.of())).isEqualTo(
                "Digitale Annahme von Angebot ANG-2026-0001 am 30.10.2026 um 12:26 Uhr."
                        + " Eingetragener Name: Vorname „Max“, Nachname „Mustermann“."
                        + " Bestätigt per Einmal-Code an max@example.com am 30.10.2026 um 12:25 Uhr."
                        + " Freiwilliges Häkchen gesetzt (Beginn vor Ablauf der Widerrufsfrist; Wortlaut nicht übermittelt)."
                        + " Sofort beginnen erlaubt."
                        + " Annahme-Hash: " + "b".repeat(64) + ".");
    }

    @Test
    void annahmeNachweisFuerVerlauf_nenntAbweichendeEmailWahlpositionenUndBetrag() {
        DokumentFreigabe f = pendingFreigabe("uuid-voll");
        f.setAkzeptiertEmail("buero@example.com");
        f.setCodeBestaetigtAm(LocalDateTime.of(2026, 10, 30, 12, 25));
        f.setCodeBestaetigtEmail("max@example.com");
        f.setAkzeptierterBetrag(new BigDecimal("1428"));

        assertThat(DokumentFreigabeService.annahmeNachweisFuerVerlauf(f, false,
                List.of("3.2 Geländer Edelstahl", "4.1 Handlauf")))
                .contains(" Angegebene E-Mail: buero@example.com.")
                .contains(" Mitbeauftragte Wahlpositionen: 3.2 Geländer Edelstahl; 4.1 Handlauf.")
                .contains(" Verbindlicher Betrag (brutto): 1428,00 €.");

        // Gleiche Adresse wie beim Code: nicht doppelt nennen
        f.setAkzeptiertEmail("MAX@example.com");
        assertThat(DokumentFreigabeService.annahmeNachweisFuerVerlauf(f, false, List.of()))
                .doesNotContain("Angegebene E-Mail");
    }

    @Test
    void annahmeNachweisFuerVerlauf_altbestand() {
        DokumentFreigabe f = pendingFreigabe("uuid-alt");
        f.setDokumentArt(null);
        f.setUnterzeichnerName("Max Mustermann");
        f.setCodeBestaetigtAm(LocalDateTime.of(2026, 10, 30, 12, 25));
        f.setDatenschutzStand("2026-10-13");

        assertThat(DokumentFreigabeService.annahmeNachweisFuerVerlauf(f, true, List.of())).isEqualTo(
                "Automatisch erstellt nach digitaler Annahme von Angebot ANG-2026-0001."
                        + " Eingetragener Name: „Max Mustermann“."
                        + " Bestätigt per Einmal-Code an unbekannte Adresse am 30.10.2026 um 12:25 Uhr."
                        + " Keine Angabe zum Beginn vor Ablauf der Widerrufsfrist."
                        + " Geltende Fassungen: Datenschutzerklärung Stand 13.10.2026.");
    }

    @Test
    void mitbeauftragteAlternativen_werdenMitPositionUndBezeichnungAufgeloest() {
        DokumentFreigabe f = pendingFreigabe("uuid-alt-namen");
        f.setPositionenSnapshot("{\"snapshot\":true}");
        f.setAkzeptierteAlternativen("[\"alt-2\"]");
        FreigabePositionDto gewaehlt = FreigabePositionDto.builder()
                .blockId("alt-2").pos("3.2").bezeichnung("Geländer Edelstahl").optional(true).build();
        FreigabePositionDto andere = FreigabePositionDto.builder()
                .blockId("alt-1").pos("3.1").bezeichnung("Geländer verzinkt").optional(true).build();
        when(ausgangsGeschaeftsDokumentService.baueKundenPositionen("{\"snapshot\":true}"))
                .thenReturn(List.of(andere, gewaehlt));

        assertThat(service.mitbeauftragteAlternativen(f)).containsExactly("3.2 Geländer Edelstahl");

        f.setAkzeptierteAlternativen("kein json");
        assertThat(service.mitbeauftragteAlternativen(f)).isEmpty();
        f.setAkzeptierteAlternativen(null);
        assertThat(service.mitbeauftragteAlternativen(f)).isEmpty();
    }

    @Test
    void findAuditByQuelle_altbestandOhneSnapshot_loestWahlpositionenAusLiveDokumentAuf() {
        DokumentFreigabe f = pendingFreigabe("uuid-alt-live");
        f.setStatus(FreigabeStatus.ACCEPTED);
        f.setAkzeptierteAlternativen("[\"alt-1\"]");
        f.setAkzeptierterBetrag(new BigDecimal("1190.00"));
        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(123L);
        angebot.setPositionenJson("{\"live\":true}");
        when(repository.findByQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, List.of(123L))).thenReturn(List.of(f));
        when(ausgangsGeschaeftsDokumentRepository.findById(123L)).thenReturn(Optional.of(angebot));
        when(ausgangsGeschaeftsDokumentService.baueKundenPositionen("{\"live\":true}")).thenReturn(List.of(
                FreigabePositionDto.builder().blockId("alt-1").pos("2.1").bezeichnung("Tor verzinkt").optional(true).build()));

        org.example.kalkulationsprogramm.dto.Freigabe.FreigabeAuditDto audit =
                service.findAuditByQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, 123L).orElseThrow();

        assertThat(audit.getMitbeauftragteAlternativen()).containsExactly("2.1 Tor verzinkt");
        assertThat(audit.getAkzeptierterBetrag()).isEqualByComparingTo("1190.00");
    }

    @Test
    void mitbeauftragteAlternativen_unlesbarePositionen_liefernLeereListeStattFehler() {
        DokumentFreigabe f = pendingFreigabe("uuid-kaputt");
        f.setPositionenSnapshot("{}");
        f.setAkzeptierteAlternativen("[\"alt-1\"]");
        when(ausgangsGeschaeftsDokumentService.baueKundenPositionen("{}")).thenReturn(null);

        assertThat(service.mitbeauftragteAlternativen(f)).isEmpty();
    }

    @Test
    void akzeptiere_wortlautOhneEntscheidung_wirdNichtGespeichert() {
        DokumentFreigabe pending = pendingFreigabe("uuid-nur-text");
        when(repository.findByUuid("uuid-nur-text")).thenReturn(Optional.of(pending));
        when(repository.save(any(DokumentFreigabe.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ausgangsGeschaeftsDokumentRepository.findById(any())).thenReturn(Optional.empty());

        DokumentFreigabe result = service.akzeptiere("uuid-nur-text", "192.0.2.10", "UA", null,
                "Max", "Mustermann", "Max Mustermann", null,
                new FreigabeErklaerung(null, null, null, null, null, "Ich verlange ausdrücklich einen früheren Beginn."));

        assertThat(result.getVorzeitigerBeginnText()).isNull();
    }

    @Test
    void positionsAnsicht_kleinunternehmer_liefertHinweisUndKeineSteuer() {
        DokumentFreigabe freigabe = pendingFreigabe("uuid-klein");
        freigabe.setQuellTyp(org.example.kalkulationsprogramm.domain.FreigabeQuellTyp.AUSGANGS_DOKUMENT);
        freigabe.setQuellDokumentId(123L);
        freigabe.setPositionenSnapshot("{\"blocks\":[]}");
        freigabe.setBasisNetto(new BigDecimal("3200.00"));
        freigabe.setDokumentBetrag(new BigDecimal("3200.00"));
        freigabe.setMwstSatz(new BigDecimal("0.0000"));
        when(ausgangsGeschaeftsDokumentService.baueKundenPositionen(any())).thenReturn(List.of());
        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.wendeSteuerartAn(Steuerart.KLEINUNTERNEHMER);
        when(ausgangsGeschaeftsDokumentRepository.findById(123L)).thenReturn(Optional.of(angebot));

        var ansicht = service.ladePositionsAnsicht(freigabe);

        assertThat(ansicht.mwstProzent()).isEqualByComparingTo("0");
        assertThat(ansicht.steuerHinweis()).isEqualTo("Steuerfrei als Kleinunternehmer nach § 19 UStG.");

        // Altbestand mit 0 % ohne Kleinunternehmer: kein Hinweis auf § 19
        angebot.wendeSteuerAn(Steuerart.REGEL, new BigDecimal("0.0000"));
        assertThat(service.ladePositionsAnsicht(freigabe).steuerHinweis()).isNull();

        freigabe.setMwstSatz(new BigDecimal("0.1900"));
        assertThat(service.ladePositionsAnsicht(freigabe).steuerHinweis()).isNull();
    }

    @Test
    void akzeptiere_angebotOhneBetrag_abRechnetNettoAusPositionenUndUebernimmtMwst() {
        DokumentFreigabe pending = pendingFreigabe("uuid-ohne-betrag");
        when(repository.findByUuid("uuid-ohne-betrag")).thenReturn(Optional.of(pending));
        when(repository.save(any(DokumentFreigabe.class))).thenAnswer(inv -> inv.getArgument(0));

        String positionenJson = "{\"blocks\":[{\"type\":\"SERVICE\",\"quantity\":1,\"price\":500}]}";
        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(123L);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angebot.setPositionenJson(positionenJson);
        angebot.setMwstSatz(new BigDecimal("0.07"));
        when(ausgangsGeschaeftsDokumentRepository.findById(123L)).thenReturn(Optional.of(angebot));
        when(ausgangsGeschaeftsDokumentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(ausgangsGeschaeftsDokumentService.erstelleZuAngenommenemPreis(any(), any())).thenReturn(null);

        service.akzeptiere("uuid-ohne-betrag", "192.0.2.10", "UA", "max@example.com",
                "Max", "Mustermann", "Max Mustermann");

        ArgumentCaptor<AusgangsGeschaeftsDokumentErstellenDto> dto =
                ArgumentCaptor.forClass(AusgangsGeschaeftsDokumentErstellenDto.class);
        ArgumentCaptor<DokumentSteuer> steuer = ArgumentCaptor.forClass(DokumentSteuer.class);
        verify(ausgangsGeschaeftsDokumentService).erstelleZuAngenommenemPreis(dto.capture(), steuer.capture());
        assertThat(dto.getValue().getBetragNetto()).isEqualByComparingTo("500.00");
        // Ermäßigter Satz des Angebots statt Standard 19 %
        assertThat(steuer.getValue().satz()).isEqualByComparingTo("0.07");
    }

    @Test
    void akzeptiere_ohneRechtsnachweis_bleibtLeer() {
        DokumentFreigabe pending = pendingFreigabe("uuid-ohne-recht");
        when(repository.findByUuid("uuid-ohne-recht")).thenReturn(Optional.of(pending));
        when(repository.save(any(DokumentFreigabe.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ausgangsGeschaeftsDokumentRepository.findById(any())).thenReturn(Optional.empty());

        DokumentFreigabe result = service.akzeptiere("uuid-ohne-recht", "1.2.3.4", "UA", null,
                "Max", "Mustermann", "Max Mustermann", null, null);

        assertThat(result.getVorzeitigerBeginn()).isNull();
        assertThat(result.getWiderrufStand()).isNull();
        assertThat(result.getKnopfText()).isNull();
    }

    @Test
    void hashAcceptance_jedeAngabeDesRechtsnachweisesVeraendertDenHash_ohneBleibtErWieBisher() {
        LocalDateTime zeit = LocalDateTime.of(2026, 10, 13, 9, 0);
        DokumentFreigabe basis = pendingFreigabe("uuid-h");
        String ohne = service.berechneHashAcceptance(basis, "1.2.3.4", null, zeit);

        java.util.List<java.util.function.Consumer<DokumentFreigabe>> aenderungen = List.of(
                f -> f.setVorzeitigerBeginn(true),
                f -> f.setVorzeitigerBeginn(false),
                f -> f.setWiderrufStand("2026-10-13"),
                f -> f.setDatenschutzStand("2026-10-13"),
                f -> f.setBestaetigungText("Ich beauftrage verbindlich."),
                f -> f.setKnopfText("Zahlungspflichtig beauftragen"),
                f -> f.setVorzeitigerBeginnText("Ich verlange ausdrücklich einen früheren Beginn."));
        java.util.Set<String> hashes = new java.util.HashSet<>();
        hashes.add(ohne);
        for (java.util.function.Consumer<DokumentFreigabe> aenderung : aenderungen) {
            DokumentFreigabe f = pendingFreigabe("uuid-h");
            aenderung.accept(f);
            hashes.add(service.berechneHashAcceptance(f, "1.2.3.4", null, zeit));
        }

        assertThat(hashes).hasSize(aenderungen.size() + 1);
        assertThat(service.berechneHashAcceptance(pendingFreigabe("uuid-h"), "1.2.3.4", null, zeit)).isEqualTo(ohne);
    }

    @Test
    void findAuditByQuelle_liefertCodeBestaetigungUndRechtsnachweis() {
        DokumentFreigabe f = pendingFreigabe("uuid-audit");
        f.setQuellTyp(FreigabeQuellTyp.AUSGANGS_DOKUMENT);
        f.setQuellDokumentId(77L);
        f.setStatus(FreigabeStatus.ACCEPTED);
        f.setCodeBestaetigtAm(LocalDateTime.of(2026, 10, 13, 9, 0));
        f.setCodeBestaetigtEmail("max@example.de");
        f.setVorzeitigerBeginn(false);
        f.setWiderrufStand("2026-10-13");
        f.setDatenschutzStand("2026-10-13");
        f.setBestaetigungText("Ich beauftrage verbindlich.");
        f.setKnopfText("Zahlungspflichtig beauftragen");
        f.setVorzeitigerBeginnText("Ich verlange ausdrücklich einen früheren Beginn.");
        f.setAkzeptierterBetrag(new BigDecimal("1428.00"));
        when(repository.findByQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, List.of(77L))).thenReturn(List.of(f));

        org.example.kalkulationsprogramm.dto.Freigabe.FreigabeAuditDto audit =
                service.findAuditByQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, 77L).orElseThrow();

        assertThat(audit.getCodeBestaetigtEmail()).isEqualTo("max@example.de");
        assertThat(audit.getCodeBestaetigtAm()).isEqualTo(LocalDateTime.of(2026, 10, 13, 9, 0));
        assertThat(audit.getVorzeitigerBeginn()).isFalse();
        assertThat(audit.getWiderrufStand()).isEqualTo("2026-10-13");
        assertThat(audit.getDatenschutzStand()).isEqualTo("2026-10-13");
        assertThat(audit.getBestaetigungText()).isEqualTo("Ich beauftrage verbindlich.");
        assertThat(audit.getKnopfText()).isEqualTo("Zahlungspflichtig beauftragen");
        assertThat(audit.getVorzeitigerBeginnText()).isEqualTo("Ich verlange ausdrücklich einen früheren Beginn.");
        assertThat(audit.getAkzeptierterBetrag()).isEqualByComparingTo("1428.00");
        assertThat(audit.getMitbeauftragteAlternativen()).isEmpty();
    }

    @Test
    void findAuditFuerAusgangsDokument_abOhneEigeneFreigabe_liefertNachweisDesAngebots() {
        DokumentFreigabe f = pendingFreigabe("uuid-ab");
        f.setStatus(FreigabeStatus.ACCEPTED);
        f.setVorzeitigerBeginn(false);
        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(123L);
        angebot.setDigitalAngenommen(true);
        AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
        ab.setId(124L);
        ab.setDigitalAngenommen(true);
        ab.setVorgaenger(angebot);
        when(repository.findByQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, List.of(124L))).thenReturn(List.of());
        when(repository.findByQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, List.of(123L))).thenReturn(List.of(f));
        when(ausgangsGeschaeftsDokumentRepository.findById(124L)).thenReturn(Optional.of(ab));

        org.example.kalkulationsprogramm.dto.Freigabe.FreigabeAuditDto audit =
                service.findAuditFuerAusgangsDokument(124L).orElseThrow();

        assertThat(audit.getDokumentNummer()).isEqualTo("ANG-2026-0001");
        assertThat(audit.getVorzeitigerBeginn()).isFalse();
    }

    @Test
    void findAuditFuerAusgangsDokument_ohneDigitaleAnnahmeOderOffeneFreigabe_liefertNichts() {
        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(123L);
        angebot.setDigitalAngenommen(true);
        AusgangsGeschaeftsDokument abVonHand = new AusgangsGeschaeftsDokument();
        abVonHand.setId(124L);
        abVonHand.setVorgaenger(angebot);
        AusgangsGeschaeftsDokument abDigital = new AusgangsGeschaeftsDokument();
        abDigital.setId(125L);
        abDigital.setDigitalAngenommen(true);
        abDigital.setVorgaenger(angebot);
        DokumentFreigabe offen = pendingFreigabe("uuid-offen");
        when(repository.findByQuelle(eq(FreigabeQuellTyp.AUSGANGS_DOKUMENT), any())).thenReturn(List.of());
        when(repository.findByQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, List.of(123L))).thenReturn(List.of(offen));
        when(ausgangsGeschaeftsDokumentRepository.findById(124L)).thenReturn(Optional.of(abVonHand));
        when(ausgangsGeschaeftsDokumentRepository.findById(125L)).thenReturn(Optional.of(abDigital));
        when(ausgangsGeschaeftsDokumentRepository.findById(999L)).thenReturn(Optional.empty());

        // AB von Hand angelegt: kein fremder Nachweis.
        assertThat(service.findAuditFuerAusgangsDokument(124L)).isEmpty();
        // Vorgänger-Freigabe noch offen: kein Nachweis.
        assertThat(service.findAuditFuerAusgangsDokument(125L)).isEmpty();
        assertThat(service.findAuditFuerAusgangsDokument(999L)).isEmpty();
        assertThat(service.findAuditFuerAusgangsDokument(null)).isEmpty();
    }

    // ── PDF vom abgelaufenen Link lösen (DELETE /api/internal/freigabe/{uuid}/pdf) ──

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = FreigabeStatus.class, names = {"EXPIRED", "REVOKED"})
    void entfernePdf_beiAbgelaufenOderZurueckgezogen_loestNurDieVerknuepfung(FreigabeStatus status) {
        DokumentFreigabe f = pendingFreigabe("uuid-ende");
        f.setStatus(status);
        f.setDokumentDatei("angebot.pdf");
        when(repository.findByUuid("uuid-ende")).thenReturn(Optional.of(f));

        DokumentFreigabeService.PdfEntfernenErgebnis ergebnis = service.entfernePdfAusFreigabe("uuid-ende");

        assertThat(ergebnis).isEqualTo(DokumentFreigabeService.PdfEntfernenErgebnis.ENTFERNT);
        assertThat(f.getDokumentDatei()).isNull();
        verify(repository).save(f);
    }

    @Test
    void entfernePdf_beiOffenemLinkNachAblaufdatum_setztAbgelaufenUndLoestPdf() {
        DokumentFreigabe f = pendingFreigabe("uuid-ueberfaellig");
        f.setAblaufDatum(LocalDateTime.now().minusMinutes(1));
        f.setDokumentDatei("angebot.pdf");
        when(repository.findByUuid("uuid-ueberfaellig")).thenReturn(Optional.of(f));

        assertThat(service.entfernePdfAusFreigabe("uuid-ueberfaellig"))
                .isEqualTo(DokumentFreigabeService.PdfEntfernenErgebnis.ENTFERNT);
        assertThat(f.getStatus()).isEqualTo(FreigabeStatus.EXPIRED);
        assertThat(f.getDokumentDatei()).isNull();
    }

    @Test
    void entfernePdf_beiOffenemGueltigemLink_bleibtAllesStehen() {
        DokumentFreigabe f = pendingFreigabe("uuid-offen");
        f.setDokumentDatei("angebot.pdf");
        when(repository.findByUuid("uuid-offen")).thenReturn(Optional.of(f));

        assertThat(service.entfernePdfAusFreigabe("uuid-offen"))
                .isEqualTo(DokumentFreigabeService.PdfEntfernenErgebnis.NOCH_GUELTIG);
        assertThat(f.getDokumentDatei()).isEqualTo("angebot.pdf");
        verify(repository, never()).save(any());
    }

    @Test
    void entfernePdf_beiAngenommenemDokument_bleibtDerBelegStehen() {
        DokumentFreigabe f = pendingFreigabe("uuid-angenommen");
        f.setStatus(FreigabeStatus.ACCEPTED);
        f.setAblaufDatum(LocalDateTime.now().minusDays(30));
        f.setDokumentDatei("angebot.pdf");
        when(repository.findByUuid("uuid-angenommen")).thenReturn(Optional.of(f));

        assertThat(service.entfernePdfAusFreigabe("uuid-angenommen"))
                .isEqualTo(DokumentFreigabeService.PdfEntfernenErgebnis.NOCH_GUELTIG);
        assertThat(f.getDokumentDatei()).isEqualTo("angebot.pdf");
        verify(repository, never()).save(any());
    }

    @Test
    void entfernePdf_beiUnbekannterUuid_meldetUnbekannt() {
        when(repository.findByUuid("'; DROP TABLE dokument_freigabe; --")).thenReturn(Optional.empty());

        assertThat(service.entfernePdfAusFreigabe("'; DROP TABLE dokument_freigabe; --"))
                .isEqualTo(DokumentFreigabeService.PdfEntfernenErgebnis.UNBEKANNT);
        verify(repository, never()).save(any());
    }

    @Test
    void entfernePdf_ohneHinterlegteDatei_istTrotzdemErledigt() {
        DokumentFreigabe f = pendingFreigabe("uuid-schon-leer");
        f.setStatus(FreigabeStatus.EXPIRED);
        when(repository.findByUuid("uuid-schon-leer")).thenReturn(Optional.of(f));

        assertThat(service.entfernePdfAusFreigabe("uuid-schon-leer"))
                .isEqualTo(DokumentFreigabeService.PdfEntfernenErgebnis.ENTFERNT);
        verify(repository, never()).save(any());
    }
}
