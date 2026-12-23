package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentAudit;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentAuditAktion;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernProtokoll;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentAuditRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.service.nummern.NummernRegelWerte;
import org.example.kalkulationsprogramm.service.nummern.TestNummern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SteuerpruefungZ3ExportServiceTest {

    private static final LocalDate VON = LocalDate.of(2026, 12, 1);
    private static final LocalDate BIS = LocalDate.of(2026, 12, 31);

    private final AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
    private final AusgangsGeschaeftsDokumentAuditRepository audit = mock(AusgangsGeschaeftsDokumentAuditRepository.class);
    private final TestNummern nummern = new TestNummern();
    private SteuerpruefungZ3ExportService service;

    @BeforeEach
    void setUp() {
        service = new SteuerpruefungZ3ExportService(dokumente, audit, new AuditChainVerifier(audit), nummern.beschreibung);
    }

    private static AusgangsGeschaeftsDokument rechnung(String nummer) {
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setDokumentNummer(nummer);
        d.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        d.setDatum(LocalDate.of(2026, 12, 5));
        d.setBetreff("Geländer Muster");
        d.setBetragNetto(new BigDecimal("100.00"));
        return d;
    }

    private Map<String, String> paket() throws IOException {
        Map<String, String> dateien = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(service.erzeugeZip(VON, BIS)))) {
            for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                assertThat(dateien.put(e.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8)))
                        .as("Datei doppelt im Paket: " + e.getName()).isNull();
            }
        }
        return dateien;
    }

    /** Nummern, aus denen bereinigt derselbe Dateiname würde, und eine sehr lange: Jede steht genau einmal da. */
    @Test
    void jedesFormatStehtVollstaendigUndUnveraendertImPaket() throws IOException {
        List<String> alle = List.of("RE-2026/1", "RE-2026-1", "RE-2026_1", "RE.2026.1", "R" + "9".repeat(79));
        when(dokumente.findByDatumBetweenOrderByDatumDesc(VON, BIS)).thenReturn(alle.stream()
                .map(SteuerpruefungZ3ExportServiceTest::rechnung).toList());

        List<String> zeilen = paket().get("dokumente.csv").lines().toList();

        int spalten = zeilen.getFirst().split(";", -1).length;
        List<String> gelesen = new ArrayList<>();
        for (String zeile : zeilen.subList(1, zeilen.size())) {
            String[] zellen = zeile.split(";", -1);
            assertThat(zellen).hasSize(spalten);
            gelesen.add(zellen[0].replace("\"", ""));
        }
        assertThat(gelesen).containsExactlyElementsOf(alle);
    }

    @Test
    void nummernProtokollLiegtVollstaendigBeiAuchAusAnderenZeitraeumen() throws Exception {
        nummern.protokolliert(new NummernProtokoll(LocalDateTime.of(2025, 2, 3, 4, 5, 6), "Max Mustermann",
                NummernBereich.DOKUMENT, "Muster: {JJJJ}/{MM}/{NR:5} → {JJJJ}-{NR}; Kürzel Rechnung: RE- → leer"));
        nummern.protokolliert(new NummernProtokoll(LocalDateTime.of(2026, 12, 6, 7, 8, 9), "=HYPERLINK(\"x\")",
                NummernBereich.AUFTRAG, "Erste Zahl: 0 → 1"));

        Map<String, String> paket = paket();

        assertThat(paket.get("nummern_protokoll.csv").lines()).containsExactly(
                "Zeitpunkt;Benutzer;Bereich;Aenderung",
                "\"2025-02-03 04:05:06\";\"Max Mustermann\";\"Dokumente\";"
                        + "\"Muster: {JJJJ}/{MM}/{NR:5} → {JJJJ}-{NR}; Kürzel Rechnung: RE- → leer\"",
                "\"2026-12-06 07:08:09\";\"'=HYPERLINK(\"\"x\"\")\";\"Aufträge\";\"Erste Zahl: 0 → 1\"");
        String manifest = paket.get("manifest.sha256");
        for (String datei : List.of("INFO.txt", "dokumente.csv", "audit.csv", "nummern_protokoll.csv")) {
            String pruefsumme = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(paket.get(datei).getBytes(StandardCharsets.UTF_8)));
            assertThat(manifest).contains(pruefsumme + "  " + datei + "\n");
        }
        assertThat(paket.keySet()).containsExactlyInAnyOrder("INFO.txt", "dokumente.csv", "audit.csv", "nummern_protokoll.csv",
                "manifest.sha256");
    }

    @Test
    void infoNenntDateiGeltendeRegelUndErklaertLuecken() throws IOException {
        nummern.regel(new NummernRegelWerte(NummernBereich.DOKUMENT, NummernFormat.MUSTER, "{JJJJ}-{NR}", "", "",
                NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, 1, true, Map.of(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-")));

        String info = paket().get("INFO.txt");

        assertThat(info).contains("nummern_protokoll.csv", "Muster: {JJJJ}-{NR}", "Zählt jedes Jahr neu bei 1", "GELOESCHT");
        // stimmte nie: Angebote und gelöschte Entwürfe verbrauchen ebenfalls Zahlen
        assertThat(info).doesNotContain("darf keine Nummer fehlen");
        assertThat(info.lines()).allMatch(z -> z.length() <= 80);
    }

    @Test
    void leererZeitraumErgibtTrotzdemEinVollstaendigesPaket() throws IOException {
        when(audit.findByGeaendertAmBetweenOrderByChainIndexAsc(any(), any())).thenReturn(List.of());
        Map<String, String> paket = paket();
        assertThat(paket.get("nummern_protokoll.csv")).isEqualTo("Zeitpunkt;Benutzer;Bereich;Aenderung\n");
        assertThat(paket.get("INFO.txt")).contains("Status: INTAKT", "Muster: {JJJJ}/{MM}/{NR:5}");
    }

    /** Der Prüfer liest in INFO.txt denselben Lückengrund wie in der Verfahrensdokumentation. */
    @Test
    void infoNenntDenLueckengrundDerEingestelltenRegel() throws IOException {
        assertThat(einzeilig(paket().get("INFO.txt"))).contains("Alle Dokumente zählen gemeinsam", "GELOESCHT",
                "nummern_protokoll.csv").doesNotContain("keine Rechnung mit der Zahl 8", "Jeder Kunde hat");

        nummern.regel(new NummernRegelWerte(NummernBereich.DOKUMENT, NummernFormat.MUSTER, "{JJJJ}-{NR}", "", "",
                NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, 1, true, Map.of()));
        String mitUebernahme = paket().get("INFO.txt");
        assertThat(einzeilig(mitUebernahme)).contains("gibt es keine Rechnung mit der Zahl 8",
                "steht in dokumente.csv, wenn sein Datum in den Prüfungszeitraum fällt", "GELOESCHT")
                .doesNotContain("zählen gemeinsam", "Jeder Kunde hat");
        assertThat(mitUebernahme.lines()).allMatch(z -> z.length() <= 80);

        nummern.regel(new NummernRegelWerte(NummernBereich.DOKUMENT, NummernFormat.MUSTER, "{JJJJ}-{KN}-{NR}", "", "",
                NummernZeitraum.JAHR, NummernZaehlbereich.KUNDE, 1, false, Map.of()));
        assertThat(einzeilig(paket().get("INFO.txt"))).contains("Jeder Kunde hat seine eigene Zählung", "verbrauchen eine Zahl")
                .doesNotContain("zählen gemeinsam", "keine Rechnung mit der Zahl 8");
    }

    private static String einzeilig(String text) {
        return text.replaceAll("\\s++", " ");
    }

    @Test
    void freitextWirdNieZurFormelAberNegativeBetraegeBleibenZahlen() throws IOException {
        AusgangsGeschaeftsDokument storno = rechnung("ST-2026/12/00001");
        storno.setTyp(AusgangsGeschaeftsDokumentTyp.STORNO);
        storno.setBetreff("=HYPERLINK(\"x\"); Tor");
        storno.setBetragNetto(new BigDecimal("-100.00"));
        when(dokumente.findByDatumBetweenOrderByDatumDesc(VON, BIS)).thenReturn(List.of(storno));
        List<AusgangsGeschaeftsDokumentAudit> eintraege = java.util.stream.Stream.of("+49 falsch", "-10 Grad", "@Max Mustermann", " =1+1",
                "Tippfehler").map(SteuerpruefungZ3ExportServiceTest::eintrag).toList();
        when(audit.findByGeaendertAmBetweenOrderByChainIndexAsc(any(), any())).thenReturn(eintraege);

        Map<String, String> paket = paket();

        assertThat(paket.get("dokumente.csv")).contains("\"'=HYPERLINK(\"\"x\"\"); Tor\";-100.00;");
        assertThat(paket.get("audit.csv")).contains("\"'+49 falsch\"", "\"'-10 Grad\"", "\"'@Max Mustermann\"", "\"' =1+1\"",
                "\"Tippfehler\"", ";-100.00;-119.00;");
    }

    private static AusgangsGeschaeftsDokumentAudit eintrag(String grund) {
        AusgangsGeschaeftsDokumentAudit a = new AusgangsGeschaeftsDokumentAudit();
        a.setGeaendertAm(LocalDateTime.of(2026, 12, 5, 10, 0));
        a.setAktion(AusgangsGeschaeftsDokumentAuditAktion.GELOESCHT);
        a.setDokumentNummer("ST-2026/12/00001");
        a.setTyp(AusgangsGeschaeftsDokumentTyp.STORNO);
        a.setBetragNetto(new BigDecimal("-100.00"));
        a.setBetragBrutto(new BigDecimal("-119.00"));
        a.setAenderungsgrund(grund);
        return a;
    }

    @Test
    void steuerartStehtInDerLetztenSpalteUndWirdErklaert() throws IOException {
        AusgangsGeschaeftsDokument ohneSteuer = rechnung("RE-2026-2");
        ohneSteuer.wendeSteuerartAn(Steuerart.KLEINUNTERNEHMER);
        when(dokumente.findByDatumBetweenOrderByDatumDesc(VON, BIS))
                .thenReturn(List.of(rechnung("RE-2026-1"), ohneSteuer));

        Map<String, String> paket = paket();

        List<String> zeilen = paket.get("dokumente.csv").lines().toList();
        assertThat(zeilen.getFirst()).endsWith(";Steuerart");
        assertThat(zeilen.get(1)).endsWith(";REGEL");
        assertThat(zeilen.get(2)).endsWith(";KLEINUNTERNEHMER");
        assertThat(paket.get("audit.csv").lines().findFirst().orElseThrow()).endsWith(";Steuerart");
        assertThat(paket.get("INFO.txt")).contains("Spalte Steuerart (dokumente.csv und audit.csv)",
                "REGEL             : Umsatzsteuer zum Satz des Dokuments (MwStSatz)",
                "KLEINUNTERNEHMER  : ohne Umsatzsteuer:\n"
                        + "                    Steuerfrei als Kleinunternehmer nach § 19 UStG.",
                "BAULEISTUNG_13B   : ohne Umsatzsteuer:\n"
                        + "                    Steuerschuldnerschaft des Leistungsempfängers (§ 13b UStG).");
    }
}
