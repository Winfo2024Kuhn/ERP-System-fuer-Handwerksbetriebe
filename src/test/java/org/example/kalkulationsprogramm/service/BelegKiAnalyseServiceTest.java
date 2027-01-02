package org.example.kalkulationsprogramm.service;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegKette;
import org.example.kalkulationsprogramm.service.beleg.BelegTestBau;
import org.example.kalkulationsprogramm.service.beleg.DoppelSuche;
import org.example.kalkulationsprogramm.service.beleg.BelegKostenUmzug;
import org.example.kalkulationsprogramm.service.beleg.ScanDokumentAnlage;
import org.example.kalkulationsprogramm.service.beleg.ScanDokumentEntfernung;
import org.example.kalkulationsprogramm.service.beleg.ScanDokumentSperren;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentVorschau;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Tests fuer die Auto-Erzeugung der Eingangsrechnung aus dem Beleg-Scanner.
 *
 * Kernlogik:
 *  - Beleg hat Lieferant ->
 *    LieferantDokument + LieferantGeschaeftsdokument anlegen, verknuepft mit dem Beleg
 *  - Sonst: kein Auto-LGD
 *  - Doppel-Anlegen verhindern (Re-Analyse, Duplikat-Rechnungsnummer)
 *
 * Statt das Gemini-API zu mocken, testen wir den uebergeordneten Flow:
 * dokumentVorschau.analyzeFile(...) wird gestubbt und liefert ein AnalyzeResponse.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BelegKiAnalyseServiceTest {

    @Mock private BelegRepository belegRepository;
    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private LieferantDokumentRepository lieferantDokumentRepository;
    @Mock private LieferantGeschaeftsdokumentRepository lieferantGeschaeftsdokumentRepository;
    @Mock private DokumentVorschau dokumentVorschau;
    @Mock private BelegKiKostenkontoService kostenkontoService;
    // Auch das automatische Auslesen aendert Werte am Beleg und wird deshalb
    // protokolliert. Hier gemockt; der Protokoll-Pfad selbst haengt in
    // BelegAuditKettenRoundtripTest.
    @Mock private BelegAuditService auditService;

    // ObjectMapper kein @Mock — echte Serialisierung
    private final ObjectMapper objectMapper = JsonMapper.builderWithJackson2Defaults().build();

    @InjectMocks
    private BelegKiAnalyseService service;

    @BeforeEach
    void setup() throws Exception {
        // @Value-injected Felder werden im Mockito-Kontext nicht gesetzt.
        // uploadPath + objectMapper per Reflection auf Test-Werte setzen,
        // sonst NPE in Paths.get(null, ...) bzw. NPE bei JSON-Serialisierung.
        setField("uploadPath", "uploads");
        setField("objectMapper", objectMapper);
        setField("transaktion", new org.springframework.transaction.support.TransactionTemplate(
                org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class)));
        // Rechteprüfung echt; die Belege hier haben keinen Hochlader, dann gilt die Art laut KI (BelegKiAnalyseScanTest).
        setField("scanAnnahme", new org.example.kalkulationsprogramm.service.scan.ScanAnnahme(
                org.mockito.Mockito.mock(org.example.kalkulationsprogramm.service.scan.ScanZugriff.class),
                org.mockito.Mockito.mock(org.example.kalkulationsprogramm.service.scan.LieferantVorschlaege.class)));
        // Echte zentrale Zuordnung mit den Mocks: So prüfen die Tests weiter, was
        // beim Scannen tatsächlich gespeichert wird.
        setField("belegKette", new BelegKette(lieferantDokumentRepository, new DoppelSuche(lieferantGeschaeftsdokumentRepository,
                org.mockito.Mockito.mock(org.example.kalkulationsprogramm.repository.BelegRepository.class)),
                new ScanDokumentAnlage(lieferantDokumentRepository, lieferantGeschaeftsdokumentRepository,
                        org.mockito.Mockito.mock(LieferantVorauskasseAutoAssigner.class),
                        org.mockito.Mockito.mock(org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern.class),
                        org.mockito.Mockito.mock(org.example.kalkulationsprogramm.service.wareneingang.LieferscheinPositionen.class), BelegTestBau.zahlstand()),
                BelegTestBau.zahlstand(),
                org.mockito.Mockito.mock(ScanDokumentEntfernung.class), org.mockito.Mockito.mock(ScanDokumentSperren.class),
                org.mockito.Mockito.mock(BelegKostenUmzug.class),
                org.mockito.Mockito.mock(org.example.kalkulationsprogramm.service.beleg.DoppelZahlung.class),
                org.mockito.Mockito.mock(BelegZuordnungService.class), auditService));
    }

    private void setField(String name, Object value) throws Exception {
        var f = BelegKiAnalyseService.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(service, value);
    }

    @Test
    @DisplayName("RECHNUNG + Lieferant gesetzt -> LD + LGD werden angelegt")
    void rechnungMitLieferant_erzeugtEingangsrechnung() {
        Lieferanten lief = lieferant(42L, "Aral Tankstelle");
        Beleg beleg = beleg(7L, lief);

        given(belegRepository.findById(7L)).willReturn(Optional.of(beleg));
        given(dokumentVorschau.analyzeFile(any(), anyString()))
                .willReturn(analyzeResponseRechnung("RE-2026-001"));
        given(lieferantDokumentRepository.findByBelegId(7L)).willReturn(Optional.empty());
        // save() echo
        given(lieferantDokumentRepository.save(any(LieferantDokument.class)))
                .willAnswer(inv -> {
                    LieferantDokument d = inv.getArgument(0);
                    d.setId(123L);
                    return d;
                });

        // ObjectMapper per Reflection einbauen — Mockito InjectMocks injiziert nur @Mock-Felder
        service.analysiereBelegAsync(7L);

        // Erst den Beleg sperren, dann nachsehen, ob es schon ein Dokument gibt (Nachlauf, Prüf-Fenster).
        var reihenfolge = org.mockito.Mockito.inOrder(dokumentVorschau, belegRepository,
                lieferantDokumentRepository);
        reihenfolge.verify(dokumentVorschau).analyzeFile(any(), anyString());
        reihenfolge.verify(belegRepository).findByIdZumAendern(7L);
        reihenfolge.verify(lieferantDokumentRepository).findByBelegId(7L);

        nachDemPruefen(beleg, analyzeResponseRechnung("RE-2026-001"));

        // Beleg-Update: dokumentTyp gesetzt, Status DONE
        verify(belegRepository, org.mockito.Mockito.atLeastOnce()).save(any(Beleg.class));
        assertThat(beleg.getDokumentTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
        assertThat(beleg.getKiAnalyseStatus()).isEqualTo(BelegKiAnalyseStatus.DONE);

        // LD wurde gespeichert mit Lieferant + Beleg-FK
        ArgumentCaptor<LieferantDokument> ldCap = ArgumentCaptor.forClass(LieferantDokument.class);
        verify(lieferantDokumentRepository).save(ldCap.capture());
        LieferantDokument ld = ldCap.getValue();
        assertThat(ld.getLieferant()).isEqualTo(lief);
        assertThat(ld.getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
        assertThat(ld.getBeleg()).isEqualTo(beleg);
        assertThat(ld.getGespeicherterDateiname()).startsWith("belege/");

        // LGD wurde gespeichert
        ArgumentCaptor<LieferantGeschaeftsdokument> lgdCap =
                ArgumentCaptor.forClass(LieferantGeschaeftsdokument.class);
        verify(lieferantGeschaeftsdokumentRepository).save(lgdCap.capture());
        LieferantGeschaeftsdokument lgd = lgdCap.getValue();
        assertThat(lgd.getDokument()).isEqualTo(ld);
        assertThat(lgd.getDokumentNummer()).isEqualTo("RE-2026-001");
    }

    @Test
    @DisplayName("KASSENBON (SONSTIG) mit Lieferant -> steht als Rechnung in der Kette")
    void sonstig_wirdRechnung() {
        Lieferanten lief = lieferant(42L, "Aral Tankstelle");
        Beleg beleg = beleg(7L, lief);

        given(belegRepository.findById(7L)).willReturn(Optional.of(beleg));
        given(dokumentVorschau.analyzeFile(any(), anyString()))
                .willReturn(analyzeResponseTyp(LieferantDokumentTyp.SONSTIG, null));
        given(lieferantDokumentRepository.save(any(LieferantDokument.class))).willAnswer(inv -> inv.getArgument(0));

        service.analysiereBelegAsync(7L);
        nachDemPruefen(beleg, analyzeResponseTyp(LieferantDokumentTyp.SONSTIG, null));

        ArgumentCaptor<LieferantDokument> neu = ArgumentCaptor.forClass(LieferantDokument.class);
        verify(lieferantDokumentRepository).save(neu.capture());
        assertThat(neu.getValue().getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
        // Am Beleg bleibt stehen, was die KI erkannt hat.
        assertThat(beleg.getDokumentTyp()).isEqualTo(LieferantDokumentTyp.SONSTIG);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = LieferantDokumentTyp.class,
            names = {"RECHNUNG", "GUTSCHRIFT", "BELEG", "SONSTIG"})
    @DisplayName("Ungeprüfte Rechnung oder Kassenbon mit Lieferant -> noch kein Lieferanten-Dokument")
    void ungeprueft_nochKeinDokument(LieferantDokumentTyp art) {
        Beleg beleg = beleg(7L, lieferant(42L, "Musterbetrieb GmbH"));
        given(belegRepository.findById(7L)).willReturn(Optional.of(beleg));
        given(dokumentVorschau.analyzeFile(any(), anyString())).willReturn(analyzeResponseTyp(art, "RE-1"));

        service.analysiereBelegAsync(7L);

        assertThat(beleg.getDokumentTyp()).isEqualTo(art);
        verify(lieferantDokumentRepository, never()).save(any());
    }

    @Test
    @DisplayName("RECHNUNG ohne Lieferant -> KEIN Auto-LGD (Tankquittung ohne Lieferanten-Treffer)")
    void rechnungOhneLieferant_keinAutoLGD() {
        Beleg beleg = beleg(7L, null);

        given(belegRepository.findById(7L)).willReturn(Optional.of(beleg));
        given(dokumentVorschau.analyzeFile(any(), anyString()))
                .willReturn(analyzeResponseRechnung("RE-X"));
        given(lieferantenRepository.findByLieferantennameIgnoreCase(anyString()))
                .willReturn(Optional.empty());

        service.analysiereBelegAsync(7L);

        verify(lieferantDokumentRepository, never()).save(any());
        verify(lieferantGeschaeftsdokumentRepository, never()).save(any());
        assertThat(beleg.getDokumentTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
    }

    @Test
    @DisplayName("RECHNUNG mit Lieferant aber LD existiert bereits (Re-Analyse) -> kein neues LD")
    void reAnalyse_idempotent() {
        Lieferanten lief = lieferant(42L, "Aral");
        Beleg beleg = beleg(7L, lief);

        given(belegRepository.findById(7L)).willReturn(Optional.of(beleg));
        given(dokumentVorschau.analyzeFile(any(), anyString()))
                .willReturn(analyzeResponseRechnung("RE-1"));
        given(lieferantDokumentRepository.findByBelegId(7L))
                .willReturn(Optional.of(new LieferantDokument()));

        service.analysiereBelegAsync(7L);

        verify(lieferantDokumentRepository, never()).save(any());
        verify(lieferantGeschaeftsdokumentRepository, never()).save(any());
    }

    @Test
    @DisplayName("RECHNUNG mit Lieferant + Duplikat-Rechnungsnummer -> kein neues LD")
    void duplikatRechnungsnummer_idempotent() {
        Lieferanten lief = lieferant(42L, "Aral");
        Beleg beleg = beleg(7L, lief);

        given(belegRepository.findById(7L)).willReturn(Optional.of(beleg));
        given(dokumentVorschau.analyzeFile(any(), anyString()))
                .willReturn(analyzeResponseRechnung("RE-DUPL"));
        given(lieferantDokumentRepository.findByBelegId(7L)).willReturn(Optional.empty());
        LieferantGeschaeftsdokument ausDerMail = new LieferantGeschaeftsdokument();
        ausDerMail.setId(9L);
        ausDerMail.setBetragBrutto(new BigDecimal("123.45"));
        LieferantDokument mailDokument = new LieferantDokument();
        mailDokument.setId(9L);
        mailDokument.setLieferant(lief);
        mailDokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        mailDokument.setGeschaeftsdaten(ausDerMail);
        ausDerMail.setDokument(mailDokument);
        given(lieferantGeschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(42L, "RE-DUPL"))
                .willReturn(java.util.List.of(ausDerMail));

        service.analysiereBelegAsync(7L);

        verify(lieferantDokumentRepository, never()).save(any());
        verify(lieferantGeschaeftsdokumentRepository, never()).save(any());
    }

    @Test
    @DisplayName("KI-Lieferantenlesung bleibt auch ohne Stammdaten-Treffer erhalten")
    void kiVorgeschlagenerLieferant_rohlesungOhneDbMatch() {
        Beleg beleg = beleg(7L, null);

        given(belegRepository.findById(7L)).willReturn(Optional.of(beleg));
        given(dokumentVorschau.analyzeFile(any(), anyString()))
                .willReturn(LieferantDokumentDto.AnalyzeResponse.builder()
                        .dokumentTyp(LieferantDokumentTyp.SONSTIG)
                        .lieferantName("Q1 Energie AG")
                        .build());
        given(lieferantenRepository.findByLieferantennameIgnoreCase("Q1 Energie AG"))
                .willReturn(Optional.empty());

        service.analysiereBelegAsync(7L);

        assertThat(beleg.getLieferant()).isNull();
        assertThat(beleg.getKiVorgeschlagenerLieferant()).isEqualTo("Q1 Energie AG");
    }

    @Test
    @DisplayName("KI-Vorschlag-Lieferant MIT DB-Match -> Lieferant + Vorschlag gesetzt")
    void kiVorgeschlagenerLieferant_gesetztBeiDbMatch() {
        Lieferanten lief = lieferant(42L, "Aral Tankstelle");
        Beleg beleg = beleg(7L, null);

        given(belegRepository.findById(7L)).willReturn(Optional.of(beleg));
        given(dokumentVorschau.analyzeFile(any(), anyString()))
                .willReturn(LieferantDokumentDto.AnalyzeResponse.builder()
                        .dokumentTyp(LieferantDokumentTyp.SONSTIG)
                        .lieferantName("aral tankstelle")
                        .build());
        given(lieferantenRepository.findByLieferantennameIgnoreCase("aral tankstelle"))
                .willReturn(Optional.of(lief));

        service.analysiereBelegAsync(7L);

        assertThat(beleg.getLieferant()).isEqualTo(lief);
        assertThat(beleg.getKiVorgeschlagenerLieferant()).isEqualTo("aral tankstelle");
    }

    @Test
    @DisplayName("ZahlungsartMapper: KREDITKARTE -> KREDITKARTE, BAR -> KASSE_AUSGABE, Lastschrift/Ueberweisung/PayPal/Vorkasse -> BANK")
    void zahlungsartMapper_mapping() {
        assertThat(ZahlungsartMapper.zuKategorie(ZahlungsartMapper.zuStammdaten("KREDITKARTE"), true))
                .isEqualTo(BelegKategorie.KREDITKARTE);
        assertThat(ZahlungsartMapper.zuKategorie(ZahlungsartMapper.zuStammdaten("BAR"), true))
                .isEqualTo(BelegKategorie.KASSE_AUSGABE);
        assertThat(ZahlungsartMapper.zuKategorie(ZahlungsartMapper.zuStammdaten("SEPA_LASTSCHRIFT"), true))
                .isEqualTo(BelegKategorie.BANK);
        assertThat(ZahlungsartMapper.zuKategorie(ZahlungsartMapper.zuStammdaten("UEBERWEISUNG"), true))
                .isEqualTo(BelegKategorie.BANK);
        assertThat(ZahlungsartMapper.zuKategorie(ZahlungsartMapper.zuStammdaten("PAYPAL"), true))
                .isEqualTo(BelegKategorie.BANK);
        assertThat(ZahlungsartMapper.zuKategorie(ZahlungsartMapper.zuStammdaten("VORAUSKASSE"), true))
                .isEqualTo(BelegKategorie.BANK);
        // SONSTIGE/null -> keine Ableitung, Buchhalter waehlt manuell
        assertThat(ZahlungsartMapper.zuKategorie(ZahlungsartMapper.zuStammdaten("SONSTIGE"), true)).isNull();
        assertThat(ZahlungsartMapper.zuKategorie(ZahlungsartMapper.zuStammdaten(null), true)).isNull();
        assertThat(ZahlungsartMapper.zuKategorie(ZahlungsartMapper.zuStammdaten(""), true)).isNull();
    }

    @Test
    @DisplayName("Manuell gesetzte BelegKategorie wird NICHT von der KI-Ableitung ueberschrieben")
    void belegKategorie_manuellGesetzt_wirdNichtUeberschrieben() {
        // Buchhalter hat den Beleg bereits auf BANK gestellt (z.B. weil Mobile-User
        // den Upload-Knopf "Bank-Beleg" gedrueckt hat). KI erkennt KREDITKARTE als
        // Zahlungsart — die Kategorie darf trotzdem nicht auf KREDITKARTE
        // zurueckgesetzt werden.
        Beleg beleg = beleg(7L, null);
        beleg.setBelegKategorie(BelegKategorie.BANK);

        given(belegRepository.findById(7L)).willReturn(Optional.of(beleg));
        given(dokumentVorschau.analyzeFile(any(), anyString()))
                .willReturn(LieferantDokumentDto.AnalyzeResponse.builder()
                        .dokumentTyp(LieferantDokumentTyp.SONSTIG)
                        .zahlungsart("KREDITKARTE")
                        .build());

        service.analysiereBelegAsync(7L);

        assertThat(beleg.getBelegKategorie()).isEqualTo(BelegKategorie.BANK);
    }

    @Test
    @DisplayName("Kartenzahlung -> WO GEZAHLT wird auf KREDITKARTE gesetzt (nicht mehr UNZUGEORDNET)")
    void zahlungsart_treibtBelegKategorie() {
        Beleg beleg = beleg(7L, null);
        assertThat(beleg.getBelegKategorie()).isEqualTo(BelegKategorie.UNZUGEORDNET);

        given(belegRepository.findById(7L)).willReturn(Optional.of(beleg));
        given(dokumentVorschau.analyzeFile(any(), anyString()))
                .willReturn(LieferantDokumentDto.AnalyzeResponse.builder()
                        .dokumentTyp(LieferantDokumentTyp.SONSTIG)
                        .zahlungsart("KREDITKARTE")
                        .build());

        service.analysiereBelegAsync(7L);

        assertThat(beleg.getBelegKategorie()).isEqualTo(BelegKategorie.KREDITKARTE);
    }

    @Test
    @DisplayName("Am Handy gewaehlter Lieferant bleibt erhalten, abweichende KI-Lesung bleibt sichtbar")
    void manuellerLieferant_bleibtNebenAbweichenderKiLesungErhalten() {
        Lieferanten manuell = lieferant(42L, "OBI");
        Beleg beleg = beleg(7L, manuell);
        var ergebnis = LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(LieferantDokumentTyp.SONSTIG)
                .lieferantName("  Hornbach  ")
                .build();
        analysiere(beleg, ergebnis);

        assertThat(beleg.getLieferant()).isSameAs(manuell);
        assertThat(beleg.getKiVorgeschlagenerLieferant()).isEqualTo("Hornbach");
        verify(lieferantenRepository, never()).findByLieferantennameIgnoreCase(anyString());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    @DisplayName("Fehlende KI-Lieferantenlesung wird nicht durch den manuell gewaehlten Lieferanten ersetzt")
    void fehlenderKiLieferant_uebernimmtNichtDenNutzerwert(String kiName) {
        Lieferanten manuell = lieferant(42L, "Musterbetrieb GmbH");
        Beleg beleg = beleg(7L, manuell);
        analysiere(beleg, LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(LieferantDokumentTyp.SONSTIG)
                .lieferantName(kiName)
                .build());

        assertThat(beleg.getLieferant()).isSameAs(manuell);
        assertThat(beleg.getKiVorgeschlagenerLieferant()).isNull();
    }

    @ParameterizedTest
    @CsvSource({
            "UEBERWEISUNG, Überweisung, BANK",
            "BAR, Bar, KASSE_AUSGABE",
            "EC_KARTE, EC-Karte, BANK",
            "RECHNUNG, Rechnung, SONSTIGER_BELEG"
    })
    @DisplayName("KI-Code wird fuer Zahlungsart und Kategorie auf Stammdaten abgebildet")
    void zahlungsart_uebernimmtStammdatenUndKategorie(String kiCode, String bezeichnung,
                                                    BelegKategorie kategorie) {
        Beleg beleg = beleg(7L, null);
        analysiere(beleg, LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(LieferantDokumentTyp.SONSTIG)
                .zahlungsart(kiCode)
                .build());

        assertThat(beleg.getZahlungsart()).isEqualTo(bezeichnung);
        assertThat(beleg.getBelegKategorie()).isEqualTo(kategorie);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"SONSTIGE", "   "})
    @DisplayName("Unbekannte oder leere Zahlungsart bleibt fuer die manuelle Pruefung leer")
    void zahlungsart_ohneZuordnungBleibtLeer(String kiCode) {
        Beleg beleg = beleg(7L, null);
        analysiere(beleg, LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(LieferantDokumentTyp.SONSTIG)
                .zahlungsart(kiCode)
                .build());

        assertThat(beleg.getZahlungsart()).isNull();
        assertThat(beleg.getBelegKategorie()).isEqualTo(BelegKategorie.UNZUGEORDNET);
        assertThat(beleg.getKiZahlungsart()).isEqualTo(kiCode);
    }

    @Test
    @DisplayName("KI-Provenienz enthaelt die unveraenderte Lesung unabhaengig von korrigierten Geschaeftsdaten")
    void kiProvenienz_sichertUnveraenderteRohlesung() {
        Beleg beleg = beleg(7L, null);
        analysiere(beleg, LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(LieferantDokumentTyp.SONSTIG)
                .zahlungsart(" UEBERWEISUNG ")
                .dokumentDatum(LocalDate.of(2026, 9, 10))
                .betragBrutto(new BigDecimal("123.45"))
                .build());
        beleg.setZahlungsart("Bar");
        beleg.setBelegDatum(LocalDate.of(2026, 9, 11));
        beleg.setBetragBrutto(new BigDecimal("150.00"));

        assertThat(beleg.getKiZahlungsart()).isEqualTo(" UEBERWEISUNG ");
        assertThat(beleg.getKiBelegdatum()).isEqualTo(LocalDate.of(2026, 9, 10));
        assertThat(beleg.getKiBetragBrutto()).isEqualByComparingTo("123.45");
    }

    @ParameterizedTest
    @CsvSource({
            "BAR, false, true",
            "BAR, , true",
            "UEBERWEISUNG, false, false",
            "UEBERWEISUNG, , false",
            "UEBERWEISUNG, true, true",
            "VORAUSKASSE, false, true"
    })
    @DisplayName("Eingangsrechnung nutzt KI-Zahlungsart oder expliziten Bezahlt-Hinweis fuer den Zahlungsstatus")
    void eingangsrechnung_leitetBereitsGezahltAb(String kiCode, Boolean bezahltHinweis, boolean erwartet) {
        Beleg beleg = beleg(7L, lieferant(42L, "Musterbetrieb GmbH"));
        given(lieferantDokumentRepository.save(any(LieferantDokument.class)))
                .willAnswer(inv -> inv.getArgument(0));
        var gelesen = LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(LieferantDokumentTyp.RECHNUNG)
                .dokumentNummer("RE-MUSTER-001")
                .zahlungsart(kiCode)
                .bereitsGezahlt(bezahltHinweis)
                .build();
        analysiere(beleg, gelesen);
        nachDemPruefen(beleg, gelesen);

        ArgumentCaptor<LieferantGeschaeftsdokument> gespeichert =
                ArgumentCaptor.forClass(LieferantGeschaeftsdokument.class);
        verify(lieferantGeschaeftsdokumentRepository).save(gespeichert.capture());
        assertThat(gespeichert.getValue().getBereitsGezahlt()).isEqualTo(erwartet);
        // VORAUSKASSE wird ebenfalls als Ueberweisung angezeigt, gilt aber schon als bezahlt.
        assertThat(gespeichert.getValue().getZahlungsart())
                .isEqualTo("BAR".equals(kiCode) ? "Bar" : "Überweisung");
    }

    @ParameterizedTest
    @CsvSource({"0.19, 19", "0.07, 7", "0.107, 10.7", "19, 19", "0, 0"})
    @DisplayName("MwSt-Satz der KI (Anteil) steht am Beleg in Prozent, an der Eingangsrechnung als Anteil")
    void mwstSatz_amBelegInProzent(String kiSatz, String prozent) {
        Beleg beleg = beleg(7L, lieferant(42L, "Musterbetrieb GmbH"));
        given(lieferantDokumentRepository.save(any(LieferantDokument.class)))
                .willAnswer(inv -> inv.getArgument(0));

        var gelesen = LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(LieferantDokumentTyp.RECHNUNG)
                .mwstSatz(new BigDecimal(kiSatz))
                .build();
        analysiere(beleg, gelesen);
        nachDemPruefen(beleg, gelesen);

        assertThat(beleg.getMwstSatz()).isEqualByComparingTo(prozent);
        ArgumentCaptor<LieferantGeschaeftsdokument> rechnung =
                ArgumentCaptor.forClass(LieferantGeschaeftsdokument.class);
        verify(lieferantGeschaeftsdokumentRepository).save(rechnung.capture());
        assertThat(rechnung.getValue().getMwstSatz())
                .isEqualByComparingTo(new BigDecimal(prozent).movePointLeft(2));
    }

    @Test
    @DisplayName("Tankbon mit 19 %: KI liefert 0.19, die DATEV-Zeile bekommt Schluessel 9")
    void tankbon_bekommtImDatevExportDenSteuerschluessel() {
        Beleg beleg = beleg(7L, null);
        analysiere(beleg, LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(LieferantDokumentTyp.RECHNUNG)
                .dokumentDatum(LocalDate.of(2026, 8, 2))
                .betragBrutto(new BigDecimal("119.00"))
                .mwstSatz(new BigDecimal("0.19"))
                .zahlungsart("BAR")
                .build());

        String csv = new KasseDatevExportService().erzeugeCsv(new KasseDatevExportService.Parameter(
                java.time.YearMonth.of(2026, 8), java.util.List.of(beleg), java.util.Map.of(), null,
                "Max Mustermann", "Musterbetrieb GmbH", java.time.LocalDateTime.of(2026, 9, 1, 8, 0), false));

        assertThat(beleg.getMwstSatz()).isEqualByComparingTo("19");
        assertThat(csv.split("\r\n")[2].split(";", -1)[8]).isEqualTo("9");
    }

    private void analysiere(Beleg beleg, LieferantDokumentDto.AnalyzeResponse ergebnis) {
        given(belegRepository.findById(beleg.getId())).willReturn(Optional.of(beleg));
        given(dokumentVorschau.analyzeFile(any(), anyString())).willReturn(ergebnis);
        service.analysiereBelegAsync(beleg.getId());
        assertThat(beleg.getKiAnalyseStatus()).isEqualTo(BelegKiAnalyseStatus.DONE);
    }

    // ===================== Helfer =====================

    private static Lieferanten lieferant(Long id, String name) {
        Lieferanten l = new Lieferanten();
        l.setId(id);
        l.setLieferantenname(name);
        l.setIstAktiv(true);
        return l;
    }

    private static Beleg beleg(Long id, Lieferanten lief) {
        Beleg b = new Beleg();
        b.setId(id);
        b.setStatus(BelegStatus.NEU);
        b.setKiAnalyseStatus(BelegKiAnalyseStatus.PENDING);
        b.setBelegKategorie(BelegKategorie.UNZUGEORDNET);
        b.setLieferant(lief);
        b.setGespeicherterDateiname("UUID_abc.pdf");
        b.setOriginalDateiname("rechnung.pdf");
        return b;
    }

    private static LieferantDokumentDto.AnalyzeResponse analyzeResponseRechnung(String nummer) {
        return analyzeResponseTyp(LieferantDokumentTyp.RECHNUNG, nummer);
    }

    private static LieferantDokumentDto.AnalyzeResponse analyzeResponseTyp(
            LieferantDokumentTyp typ, String nummer) {
        return LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(typ)
                .dokumentNummer(nummer)
                .betragBrutto(new BigDecimal("123.45"))
                .aiConfidence(0.95)
                .build();
    }

    /** Eine Rechnung kommt erst nach dem Prüfen in die Kette. */
    private void nachDemPruefen(Beleg beleg, LieferantDokumentDto.AnalyzeResponse gelesen) {
        beleg.setStatus(BelegStatus.VALIDIERT);
        ((BelegKette) org.springframework.test.util.ReflectionTestUtils.getField(service, "belegKette"))
                .nachAuslesung(beleg, gelesen);
    }
}
