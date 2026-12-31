package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.domain.SachkontoTyp;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.service.ZahlungsartMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Beleglisten seitenweise auf H2: Ansichten (bar, rechnungen, bons, kassenbons, ohnedatum), Suche, Seitenschnitt, Obergrenze und
 * die Zähler für das, was noch zu prüfen ist. Das Umwandeln
 * ins DTO ist hier eine Attrappe (geprüft in {@code BelegMapperTest}); geprüft wird,
 * dass Eingangsrechnungen und Bezeichnungen der KI-Vorschläge der ganzen Seite in einem Rutsch übergeben werden.
 */
@DataJpaTest
@Import({BelegListe.class, BelegZusatzLader.class, BelegDokumente.class, BelegKostenAnzeige.class, DoppelSuche.class,
        ScanZahlstand.class, BelegListeTest.Json.class})
class BelegListeTest {

    static class Json {
        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builderWithJackson2Defaults().build();
        }
    }

    @Autowired BelegListe liste;
    @Autowired BelegRepository belege;
    @Autowired LieferantenRepository lieferanten;
    @Autowired LieferantDokumentRepository lieferantDokumente;
    @Autowired SachkontoRepository sachkonten;
    @MockitoBean BelegMapper mapper;

    private Lieferanten stahl;
    private int minute;

    @BeforeEach
    void setUp() {
        when(mapper.toListenDto(any(Beleg.class), any(BelegListenZusatz.class))).thenAnswer(i -> {
            Beleg b = i.getArgument(0);
            BelegListenZusatz zusatz = i.getArgument(1);
            LieferantGeschaeftsdokument r = zusatz.eingangsrechnungen().get(b.getId());
            return BelegDto.Response.builder().id(b.getId()).belegNummer(b.getBelegNummer())
                    .status(b.getStatus().name())
                    .lieferantName(b.getLieferant() != null ? b.getLieferant().getLieferantenname() : null)
                    .platz(zusatz.plaetze().get(b.getId()).name())
                    .eingangsrechnungId(r != null ? r.getId() : null)
                    .kiVorgeschlagenerSachkontoBezeichnung(b.getKiVorgeschlagenerSachkontoId() != null
                            ? zusatz.sachkonten().get(b.getKiVorgeschlagenerSachkontoId()) : null)
                    .build();
        });
        Lieferanten l = new Lieferanten();
        l.setLieferantenname("Stahl Mustermann KG");
        stahl = lieferanten.save(l);
    }

    private Beleg beleg(String nummer, BelegStatus status, BelegKategorie kategorie) {
        Beleg b = new Beleg();
        b.setBelegNummer(nummer);
        b.setStatus(status);
        b.setBelegKategorie(kategorie);
        b.setUploadDatum(LocalDateTime.of(2026, 11, 1, 8, 0).plusMinutes(minute++));
        return belege.save(b);
    }

    private List<String> nummern(Seite<BelegDto.Response> seite) {
        return seite.eintraege().stream().map(BelegDto.Response::getBelegNummer).toList();
    }

    /** Alles, was noch zu prüfen ist, egal unter welcher Ansicht. */
    private List<String> ungeprueft() {
        return Stream.of("bar", "rechnungen", "bons")
                .flatMap(ansicht -> nummern(liste.seite(ansicht, null, 0, 50)).stream()).toList();
    }

    private long anzahlUngeprueft() {
        BelegDto.AnzahlEingang anzahl = liste.anzahlEingang();
        return anzahl.bar() + anzahl.rechnungen() + anzahl.bons();
    }

    @Test
    @DisplayName("Jeder ungeprüfte Beleg steht in genau einer Ansicht, die Zähler stimmen mit den Listen überein")
    void ansichten() {
        Beleg bar = beleg("bar", BelegStatus.NEU, BelegKategorie.KASSE_AUSGABE);
        bar.setBetragBrutto(new BigDecimal("23.80"));
        Beleg barRechnung = beleg("bar-rechnung", BelegStatus.NEU, BelegKategorie.KASSE_AUSGABE);
        barRechnung.setBetragBrutto(new BigDecimal("60.40"));
        barRechnung.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        barRechnung.setLieferant(stahl);
        Beleg rechnung = beleg("rechnung", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        rechnung.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        Beleg ohneArtMitLieferant = beleg("ohne-art-lieferant", BelegStatus.NEU, BelegKategorie.BANK);
        ohneArtMitLieferant.setLieferant(stahl);
        Beleg tanken = beleg("tanken", BelegStatus.NEU, BelegKategorie.BANK);
        tanken.setDokumentTyp(LieferantDokumentTyp.BELEG);
        tanken.setLieferant(stahl);
        beleg("ohne-alles", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        beleg("verworfen", BelegStatus.VERWORFEN, BelegKategorie.UNZUGEORDNET);
        beleg("kasse-geprueft", BelegStatus.VALIDIERT, BelegKategorie.KASSE_EINNAHME);

        assertThat(nummern(liste.seite("bar", null, 0, 50))).containsExactly("bar-rechnung", "bar");
        assertThat(nummern(liste.seite("RECHNUNGEN", null, 0, 50))).containsExactly("ohne-art-lieferant", "rechnung");
        assertThat(nummern(liste.seite("bons", null, 0, 50))).containsExactly("ohne-alles", "tanken");
        assertThat(liste.anzahlEingang()).isEqualTo(new BelegDto.AnzahlEingang(2, new BigDecimal("84.20"), 2, 2));
    }

    @Test
    @DisplayName("Kassenbons: jeder geprüfte Beleg, der weder bar noch als Rechnung beim Lieferanten steht")
    void kassenbons() {
        Beleg bon = beleg("bon", BelegStatus.VALIDIERT, BelegKategorie.BANK);
        bon.setDokumentTyp(LieferantDokumentTyp.BELEG);
        bon.setBelegDatum(LocalDate.of(2026, 10, 5));
        // Alter Kassenbon, der noch ein Lieferanten-Dokument hat.
        Beleg alterBon = beleg("alter-bon", BelegStatus.VALIDIERT, BelegKategorie.BANK);
        alterBon.setDokumentTyp(LieferantDokumentTyp.BELEG);
        alterBon.setBelegDatum(LocalDate.of(2026, 10, 6));
        dokument(alterBon, LieferantDokumentTyp.BELEG, "alter-bon", null);
        beleg("ohne-lieferant", BelegStatus.VALIDIERT, BelegKategorie.BANK).setDokumentTyp(
                LieferantDokumentTyp.RECHNUNG);
        Beleg rechnung = beleg("rechnung", BelegStatus.VALIDIERT, BelegKategorie.BANK);
        rechnung.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        rechnung.setLieferant(stahl);
        dokument(rechnung, LieferantDokumentTyp.RECHNUNG, "rechnung", null);
        Beleg doppel = beleg("doppel", BelegStatus.VALIDIERT, BelegKategorie.BANK);
        doppel.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        doppel.setLieferant(stahl);
        doppel.setBelegDatum(LocalDate.of(2026, 10, 7));
        dokument(null, LieferantDokumentTyp.RECHNUNG, "DOPPEL", LocalDate.of(2026, 10, 7));
        beleg("kasse", BelegStatus.VALIDIERT, BelegKategorie.KASSE_AUSGABE).setDokumentTyp(LieferantDokumentTyp.BELEG);
        beleg("neu", BelegStatus.NEU, BelegKategorie.BANK).setDokumentTyp(LieferantDokumentTyp.BELEG);

        Seite<BelegDto.Response> seite = liste.seite("kassenbons", null, 0, 50);

        assertThat(nummern(seite)).containsExactly("alter-bon", "bon", "ohne-lieferant");
        assertThat(seite.eintraege()).extracting(BelegDto.Response::getPlatz).containsOnly("KASSENBONS");
        assertThat(seite.gesamt()).isEqualTo(3);
    }

    private Beleg lieferschein(String nummer, Lieferanten lieferant) {
        Beleg b = beleg(nummer, BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        b.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        b.setLieferant(lieferant);
        return belege.save(b);
    }

    private void dokument(Beleg beleg, LieferantDokumentTyp typ, String nummer, LocalDate datum) {
        LieferantDokument d = new LieferantDokument();
        d.setLieferant(stahl);
        d.setTyp(typ);
        d.setUploadDatum(LocalDateTime.of(2026, 11, 1, 9, 0));
        d.setBeleg(beleg);
        LieferantGeschaeftsdokument g = new LieferantGeschaeftsdokument();
        g.setDokument(d);
        g.setDokumentNummer(nummer);
        g.setDokumentDatum(datum);
        d.setGeschaeftsdaten(g);
        lieferantDokumente.save(d);
    }

    @Test
    @DisplayName("Abgelegter Lieferschein mit Nummer: nirgends zu prüfen und nicht im Weg beim Abschluss")
    void abgelegterLieferscheinNichtImEingang() {
        LocalDate datum = LocalDate.of(2026, 10, 5);
        Beleg abgelegt = lieferschein("LS-1", stahl);
        abgelegt.setBelegDatum(datum);
        dokument(abgelegt, LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", datum);
        Beleg doppel = lieferschein("LS-2", stahl);
        doppel.setBelegDatum(datum);
        dokument(null, LieferantDokumentTyp.LIEFERSCHEIN, "ls-2", datum);
        Beleg ohneDatum = lieferschein("LS-3", stahl);
        dokument(ohneDatum, LieferantDokumentTyp.LIEFERSCHEIN, "LS-3", null);

        assertThat(ungeprueft()).isEmpty();
        assertThat(anzahlUngeprueft()).isZero();
        assertThat(belege.countUngeprueftImZeitraum(datum, datum)).isZero();
        assertThat(belege.countOhneBelegdatum()).isZero();
    }

    @Test
    @DisplayName("Unklares bleibt im Eingang: ohne Nummer, ohne Ablage, bar bezahlt oder andere Art")
    void unklaresBleibtImEingang() {
        LocalDate datum = LocalDate.of(2026, 10, 5);
        for (String nummer : new String[] {null, "  "}) {
            dokument(lieferschein(nummer, stahl), LieferantDokumentTyp.LIEFERSCHEIN, null, datum);
        }
        lieferschein("LS-ohne-Lieferant", null);
        lieferschein("LS-nicht-abgelegt", stahl);
        Beleg bar = lieferschein("LS-bar", stahl);
        bar.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
        dokument(bar, LieferantDokumentTyp.LIEFERSCHEIN, "LS-bar", datum);
        Beleg rechnung = beleg("RE-1", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        rechnung.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        rechnung.setLieferant(stahl);
        dokument(rechnung, LieferantDokumentTyp.RECHNUNG, "RE-1", datum);
        beleg("ohne-Art", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);

        assertThat(ungeprueft()).hasSize(7).doesNotHaveDuplicates();
        assertThat(anzahlUngeprueft()).isEqualTo(7);
        assertThat(belege.countOhneBelegdatum()).isEqualTo(7);
        assertThat(belege.countOhneBelegdatumBar()).isEqualTo(1);
    }

    private Beleg geprueftesPapier(String nummer, LieferantDokumentTyp art, BelegKategorie kategorie) {
        Beleg b = beleg(nummer, BelegStatus.VALIDIERT, kategorie);
        b.setDokumentTyp(art);
        return b;
    }

    /** Die Abschluss-Vorschau zählt, was die Ansicht zeigt: Jeder gezählte Beleg ist dort auch zu finden. */
    private void assertOhneDatum(int gesamt, int davonBar) {
        assertThat(liste.seite("ohnedatum", null, 0, 50).gesamt()).isEqualTo(gesamt);
        assertThat(belege.countOhneBelegdatum()).isEqualTo(gesamt);
        assertThat(belege.countOhneBelegdatumBar()).isEqualTo(davonBar);
    }

    @ParameterizedTest
    @EnumSource(value = LieferantDokumentTyp.class,
            names = {"ANGEBOT", "AUFTRAGSBESTAETIGUNG", "LIEFERSCHEIN", "WERKSTOFFZEUGNIS"})
    @DisplayName("Geprüftes Papier ohne Geldwirkung hält den Abschluss ohne Datum nicht auf, bar bezahlt oder ungeprüft schon")
    void ohneDatumPapierOhneGeldwirkung(LieferantDokumentTyp art) {
        geprueftesPapier("geprueft", art, BelegKategorie.UNZUGEORDNET);
        geprueftesPapier("mit-lieferant", art, BelegKategorie.BANK).setLieferant(stahl);
        assertOhneDatum(0, 0);

        geprueftesPapier("bar", art, BelegKategorie.KASSE_AUSGABE);
        beleg("neu", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET).setDokumentTyp(art);
        assertOhneDatum(2, 1);
        assertThat(nummern(liste.seite("ohneDatum", null, 0, 50))).containsExactly("neu", "bar");
    }

    /** Mit Datum stünde es im Paket für den Steuerberater, ohne Datum fehlte es dort, und niemand merkte es. */
    @ParameterizedTest
    @EnumSource(value = LieferantDokumentTyp.class,
            names = {"ANGEBOT", "AUFTRAGSBESTAETIGUNG", "LIEFERSCHEIN", "WERKSTOFFZEUGNIS"})
    @DisplayName("Papier ohne Geldwirkung, aber schon bezahlt: fällt ohne Datum auf, für jede sofort zahlende Zahlungsart")
    void ohneDatumPapierSchonBezahlt(LieferantDokumentTyp art) {
        int bezahlt = 0;
        for (String zahlungsart : List.of("EC-Karte", "Kreditkarte", "PayPal", "Privat bezahlt", "Überweisung",
                "Lastschrift", "Online-Zahlung", "Rechnung", "Scheck")) {
            geprueftesPapier(zahlungsart, art, BelegKategorie.BANK).setZahlungsart(zahlungsart);
            bezahlt += ZahlungsartMapper.giltAlsBezahlt(zahlungsart) ? 1 : 0;
        }

        assertThat(bezahlt).isEqualTo(5);
        assertOhneDatum(bezahlt, 0);
        assertThat(nummern(liste.seite("ohnedatum", null, 0, 50)))
                .containsExactlyInAnyOrder("EC-Karte", "Kreditkarte", "PayPal", "Online-Zahlung", "Privat bezahlt");
    }

    @Test
    @DisplayName("Geprüftes mit Geldwirkung ohne Datum fällt weiter auf: Rechnung, Gutschrift, Kassenbon, ohne Art, Kasse, privat")
    void ohneDatumMitGeldwirkung() {
        Beleg rechnung = geprueftesPapier("rechnung", LieferantDokumentTyp.RECHNUNG, BelegKategorie.BANK);
        rechnung.setLieferant(stahl);
        dokument(rechnung, LieferantDokumentTyp.RECHNUNG, "rechnung", null);
        geprueftesPapier("gutschrift", LieferantDokumentTyp.GUTSCHRIFT, BelegKategorie.BANK);
        geprueftesPapier("bon", LieferantDokumentTyp.BELEG, BelegKategorie.BANK);
        geprueftesPapier("sonstig", LieferantDokumentTyp.SONSTIG, BelegKategorie.UNZUGEORDNET);
        geprueftesPapier("ohne-art", null, BelegKategorie.BANK);
        geprueftesPapier("kasse", null, BelegKategorie.KASSE_EINNAHME);
        geprueftesPapier("privat", null, BelegKategorie.PRIVATENTNAHME);
        geprueftesPapier("datiert", LieferantDokumentTyp.RECHNUNG, BelegKategorie.BANK)
                .setBelegDatum(LocalDate.of(2026, 10, 5));
        beleg("verworfen", BelegStatus.VERWORFEN, BelegKategorie.KASSE_AUSGABE);

        assertThat(nummern(liste.seite("ohnedatum", null, 0, 50))).containsExactly(
                "privat", "kasse", "ohne-art", "sonstig", "bon", "gutschrift", "rechnung");
        assertThat(nummern(liste.seite("ohnedatum", "KASS", 0, 50))).containsExactly("kasse");
        assertOhneDatum(7, 2);
    }

    @Test
    @DisplayName("Unbekannte Ansicht (auch die früheren „eingang“ und „alle“) oder keine → verständliche Meldung")
    void unbekannteAnsicht() {
        for (String ansicht : new String[] {null, "", "eingang", "alle", "'; DROP TABLE beleg; --", "<script>alert(1)</script>"}) {
            assertThatThrownBy(() -> liste.seite(ansicht, null, 0, 50))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage(BelegAnsicht.UNBEKANNT);
        }
    }

    @Test
    @DisplayName("Suche: Belegnummer, Beschreibung, Lieferant, KI-Lieferant, Dateiname – ohne Groß-/Kleinschreibung")
    void sucheFelder() {
        Beleg nummer = beleg("RE-4711", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        Beleg beschreibung = beleg("b", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        beschreibung.setBeschreibung("Schweißdraht für Max Mustermann");
        Beleg lieferant = beleg("c", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        lieferant.setLieferant(stahl);
        lieferant.setDokumentTyp(LieferantDokumentTyp.BELEG);
        Beleg ki = beleg("d", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        ki.setKiVorgeschlagenerLieferant("Würth Musterfiliale");
        Beleg datei = beleg("e", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        datei.setOriginalDateiname("Tankquittung_November.pdf");
        belege.saveAll(List.of(beschreibung, lieferant, ki, datei));
        beleg("anderes", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);

        assertThat(nummern(liste.seite("bons", "re-47", 0, 50))).containsExactly("RE-4711");
        assertThat(nummern(liste.seite("bons", "schweißdraht", 0, 50))).containsExactly("b");
        assertThat(nummern(liste.seite("bons", "  stahl mustermann  ", 0, 50))).containsExactly("c");
        assertThat(nummern(liste.seite("bons", "würth", 0, 50))).containsExactly("d");
        assertThat(nummern(liste.seite("bons", "tankquittung", 0, 50))).containsExactly("e");
        assertThat(liste.seite("bons", "", 0, 50).gesamt()).isEqualTo(6);
        assertThat(liste.seite("bons", "   ", 0, 50).gesamt()).isEqualTo(6);
        assertThat(nummer.getId()).isNotNull();
    }

    @Test
    @DisplayName("Suche: %, _ und SQL/HTML werden wörtlich gesucht")
    void sucheSonderzeichen() {
        beleg("50% Rabatt", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        beleg("A_B", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        beleg("AXB", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        beleg("<script>alert(1)</script>", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);

        assertThat(nummern(liste.seite("bons", "%", 0, 50))).containsExactly("50% Rabatt");
        assertThat(nummern(liste.seite("bons", "_", 0, 50))).containsExactly("A_B");
        assertThat(nummern(liste.seite("bons", "a_b", 0, 50))).containsExactly("A_B");
        assertThat(nummern(liste.seite("bons", "<script>", 0, 50))).containsExactly("<script>alert(1)</script>");
        assertThat(liste.seite("bons", "'; DROP TABLE beleg; --", 0, 50).gesamt()).isZero();
        assertThat(belege.count()).isEqualTo(4);
    }

    @Test
    @DisplayName("Suchbegriff über 100 Zeichen → verständliche Meldung, genau 100 geht")
    void sucheZuLang() {
        assertThatThrownBy(() -> liste.seite("bons", "x".repeat(101), 0, 50))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Der Suchbegriff ist zu lang (höchstens 100 Zeichen).");
        assertThat(liste.seite("bons", "x".repeat(100), 0, 50).gesamt()).isZero();
        assertThat(liste.seite("bons", " ".repeat(150), 0, 50).gesamt()).isZero();
    }

    @Test
    @DisplayName("Seitenweise: neueste zuerst, zweite Seite andere Einträge, gesamt stimmt, Obergrenze 100")
    void seitenweise() {
        for (int i = 0; i < 5; i++) {
            beleg("B" + i, BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        }
        Seite<BelegDto.Response> erste = liste.seite("bons", null, 0, 2);
        Seite<BelegDto.Response> zweite = liste.seite("bons", null, 1, 2);
        Seite<BelegDto.Response> dritte = liste.seite("bons", null, 2, 2);

        assertThat(nummern(erste)).containsExactly("B4", "B3");
        assertThat(nummern(zweite)).containsExactly("B2", "B1");
        assertThat(nummern(dritte)).containsExactly("B0");
        assertThat(erste.gesamt()).isEqualTo(5);
        assertThat(zweite.seite()).isEqualTo(1);
        assertThat(erste.seitenGroesse()).isEqualTo(2);

        Seite<BelegDto.Response> begrenzt = liste.seite("bons", null, -1, 100_000);
        assertThat(begrenzt.seite()).isZero();
        assertThat(begrenzt.seitenGroesse()).isEqualTo(100);
        assertThat(begrenzt.eintraege()).hasSize(5);
        assertThat(liste.seite("bons", null, Integer.MAX_VALUE, 100).eintraege()).isEmpty();
    }

    @Test
    @DisplayName("Gleiche Hochladezeit: stabile Reihenfolge nach ID")
    void gleicheZeitStabil() {
        Beleg a = beleg("A", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        Beleg b = beleg("B", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        b.setUploadDatum(a.getUploadDatum());
        belege.save(b);
        assertThat(nummern(liste.seite("bons", null, 0, 1))).containsExactly("B");
        assertThat(nummern(liste.seite("bons", null, 1, 1))).containsExactly("A");
    }

    @Test
    @DisplayName("Eingangsrechnungen der Seite kommen gesammelt an die Umwandlung")
    void eingangsrechnungenGesammelt() {
        Beleg rechnung = beleg("R1", BelegStatus.VALIDIERT, BelegKategorie.BANK);
        rechnung.setDokumentTyp(LieferantDokumentTyp.BELEG);
        dokument(rechnung, LieferantDokumentTyp.RECHNUNG, "RE-1", null);

        BelegDto.Response r = liste.seite("kassenbons", null, 0, 50).eintraege().getFirst();
        assertThat(r.getEingangsrechnungId()).isNotNull();
    }

    @Test
    @DisplayName("Bezeichnungen der KI-Vorschläge fürs Sachkonto kommen gesammelt an die Umwandlung")
    void kiVorschlaegeGesammelt() {
        Sachkonto s = new Sachkonto();
        s.setBezeichnung("Material Mustermann");
        s.setKontoTyp(SachkontoTyp.AUFWAND);
        s = sachkonten.save(s);
        Beleg mitVorschlag = beleg("K1", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        mitVorschlag.setKiVorgeschlagenerSachkontoId(s.getId());
        Beleg geloescht = beleg("K2", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        geloescht.setKiVorgeschlagenerSachkontoId(999_999L);
        belege.saveAll(List.of(mitVorschlag, geloescht));

        List<BelegDto.Response> zeilen = liste.seite("bons", null, 0, 50).eintraege();

        assertThat(zeilen).extracting(BelegDto.Response::getBelegNummer).containsExactly("K2", "K1");
        assertThat(zeilen.get(1).getKiVorgeschlagenerSachkontoBezeichnung()).isEqualTo("Material Mustermann");
        assertThat(zeilen.get(0).getKiVorgeschlagenerSachkontoBezeichnung()).isNull();
    }
}
