package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.ki.KiModellStufe.GRUENDLICH;
import static org.example.kalkulationsprogramm.service.ki.KiModellStufe.STANDARD;

import java.nio.file.Path;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.AnalyzeResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Dieselbe KI-Antwort, zwei Leser: die Vorschau beim Hochladen und das Speichern. Sie unterscheiden sich
 * an mehreren Stellen; die Tests halten beide Seiten nebeneinander fest, damit beim Zusammenlegen kein
 * Unterschied still verschwindet.
 */
class KiAntwortVorschauUndSpeichernTest {

    @TempDir
    Path ablage;

    private DokumentAnalyseTestAufbau analyse;

    @BeforeEach
    void setUp() {
        analyse = new DokumentAnalyseTestAufbau(ablage);
    }

    private AnalyzeResponse vorschau(String json) throws Exception {
        analyse.kiAntwortet(json.replace('\'', '"'));
        return analyse.vorschau(analyse.pdf("beleg.pdf", 1), "beleg.pdf");
    }

    private LieferantGeschaeftsdokument speichern(String json) throws Exception {
        analyse.kiAntwortet(json.replace('\'', '"'));
        return analyse.liesOhneSpeichern(analyse.pdf("beleg.pdf", 1), "beleg.pdf");
    }

    @ParameterizedTest(name = "{0} → Vorschau {1}, Speichern {2}")
    @CsvSource(nullValues = "-", value = {
            "'RECHNUNG',            RECHNUNG,     RECHNUNG",
            "'RECHNUNG (Kopie)',    RECHNUNG,     -",
            "'GUTSCHRIFT (Kopie)',  GUTSCHRIFT,   -",
            "'LIEFERSCHEIN (Kopie)', LIEFERSCHEIN, LIEFERSCHEIN",
            "'RECHNUNG (KOPIE)',    SONSTIG,      -",
            "'rechnung',            SONSTIG,      RECHNUNG",
            "'QUITTUNG',            SONSTIG,      -" })
    @DisplayName("Belegart")
    void belegart(String roh, LieferantDokumentTyp inVorschau, LieferantDokumentTyp beimSpeichern) throws Exception {
        String json = "{'dokumentTyp':'%s','dokumentNummer':'4711','betragBrutto':119}".formatted(roh);

        assertThat(vorschau(json).getDokumentTyp()).isEqualTo(inVorschau);
        assertThat(speichern(json).getDetectedTyp()).isEqualTo(beimSpeichern);
    }

    @Test
    @DisplayName("Ohne Belegart: die Vorschau nimmt Rechnung an, das Speichern lässt sie offen")
    void ohneBelegart() throws Exception {
        for (String json : new String[] { "{'dokumentNummer':'4711'}", "{'dokumentTyp':null,'dokumentNummer':'4711'}" }) {
            assertThat(vorschau(json).getDokumentTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            assertThat(speichern(json).getDetectedTyp()).isNull();
        }
    }

    @Test
    @DisplayName("Sonstiges: die Vorschau zeigt die gelesenen Werte trotzdem")
    void sonstigesInDerVorschau() throws Exception {
        AnalyzeResponse vorschau = vorschau(
                "{'dokumentTyp':'SONSTIG','istGeschaeftsdokument':false,'dokumentNummer':'K-1','betragBrutto':5}");

        assertThat(vorschau.getDokumentTyp()).isEqualTo(LieferantDokumentTyp.SONSTIG);
        assertThat(vorschau.getDokumentNummer()).isEqualTo("K-1");
        assertThat(vorschau.getBetragBrutto()).isEqualByComparingTo("5");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(nullValues = "-", value = {
            "2026-03-05, 2026-03-05, 2026-03-05",
            "05.03.2026, 2026-03-05, -",
            "05/03/2026, 2026-03-05, -",
            "20260305,   2026-03-05, -",
            "' 2026-03-05 ', 2026-03-05, -",
            "5. März 2026, -, -" })
    @DisplayName("Datum: andere Schreibweisen versteht nur die Vorschau")
    void datum(String roh, LocalDate inVorschau, LocalDate beimSpeichern) throws Exception {
        String json = ("{'dokumentTyp':'RECHNUNG','dokumentNummer':'4711','betragBrutto':119,"
                + "'dokumentDatum':'%1$s','zahlungsziel':'%1$s'}").formatted(roh);

        AnalyzeResponse vorschau = vorschau(json);
        assertThat(vorschau.getDokumentDatum()).isEqualTo(inVorschau);
        assertThat(vorschau.getZahlungsziel()).isEqualTo(inVorschau);
        LieferantGeschaeftsdokument daten = speichern(json);
        assertThat(daten.getDokumentDatum()).isEqualTo(beimSpeichern);
        assertThat(daten.getZahlungsziel()).isEqualTo(beimSpeichern);
    }

    @ParameterizedTest(name = "nettoTage = {0}")
    @CsvSource(nullValues = "-", value = {
            "30, 2026-04-04, 2026-04-04",
            "0,  -,          2026-03-05" })
    @DisplayName("Zahlungsziel aus Netto-Tagen: sofort fällig (0) rechnet nur das Speichern aus")
    void zahlungszielAusNettoTagen(int tage, LocalDate inVorschau, LocalDate beimSpeichern) throws Exception {
        String json = ("{'dokumentTyp':'RECHNUNG','dokumentNummer':'4711','betragBrutto':119,"
                + "'dokumentDatum':'2026-03-05','zahlungsziel':null,'nettoTage':%d}").formatted(tage);

        AnalyzeResponse vorschau = vorschau(json);
        assertThat(vorschau.getZahlungsziel()).isEqualTo(inVorschau);
        assertThat(vorschau.getNettoTage()).isEqualTo(tage);
        LieferantGeschaeftsdokument daten = speichern(json);
        assertThat(daten.getZahlungsziel()).isEqualTo(beimSpeichern);
        assertThat(daten.getNettoTage()).isEqualTo(tage);
    }

    @Test
    @DisplayName("Ein gelesenes Zahlungsziel geht den Netto-Tagen vor")
    void gelesenesZahlungszielGehtVor() throws Exception {
        String json = "{'dokumentTyp':'RECHNUNG','dokumentNummer':'4711','betragBrutto':119,"
                + "'dokumentDatum':'2026-03-05','zahlungsziel':'2026-03-20','nettoTage':30}";

        assertThat(vorschau(json).getZahlungsziel()).isEqualTo(LocalDate.of(2026, 3, 20));
        assertThat(speichern(json).getZahlungsziel()).isEqualTo(LocalDate.of(2026, 3, 20));
    }

    @Test
    @DisplayName("Sicherheit der KI: fehlt sie, nimmt nur die Vorschau 0,8 an")
    void confidence() throws Exception {
        String ohne = "{'dokumentTyp':'LIEFERSCHEIN','dokumentNummer':'4711'}";
        assertThat(vorschau(ohne).getAiConfidence()).isEqualTo(0.8);
        assertThat(speichern(ohne).getAiConfidence()).isNull();

        String mit = "{'dokumentTyp':'LIEFERSCHEIN','dokumentNummer':'4711','confidence':0.55}";
        assertThat(vorschau(mit).getAiConfidence()).isEqualTo(0.55);
        assertThat(speichern(mit).getAiConfidence()).isEqualTo(0.55);
    }

    @Test
    @DisplayName("Kopfdaten: beide lesen Nummern, Beträge, Skonto und Zahlungsart gleich")
    void gemeinsameKopfdaten() throws Exception {
        String json = """
                {'dokumentTyp':'RECHNUNG','dokumentNummer':'RL 12 -   90445327/02','betragNetto':100,
                 'betragBrutto':119,'mwstSatz':19,'bestellnummer':'17.09.2026','referenzNummer':'AB-77',
                 'skontoTage':8,'skontoProzent':2.5,'nettoTage':30,'bereitsGezahlt':false,'zahlungsart':'EC-Karte',
                 'iban':'DE02120300000000202051','bic':'BYLADEM1001','kontoinhaber':'Musterlieferant GmbH'}""";

        AnalyzeResponse vorschau = vorschau(json);
        assertThat(vorschau.getDokumentNummer()).isEqualTo("RL 12 - 90445327/02");
        assertThat(vorschau.getBetragNetto()).isEqualByComparingTo("100");
        assertThat(vorschau.getBetragBrutto()).isEqualByComparingTo("119");
        assertThat(vorschau.getMwstSatz()).isEqualByComparingTo("0.19");
        assertThat(vorschau.getBestellnummer()).as("ein Datum ist keine Nummer").isNull();
        assertThat(vorschau.getReferenzNummer()).isEqualTo("AB-77");
        assertThat(vorschau.getSkontoTage()).isEqualTo(8);
        assertThat(vorschau.getSkontoProzent()).isEqualByComparingTo("2.5");
        assertThat(vorschau.getBereitsGezahlt()).isFalse();
        assertThat(vorschau.getZahlungsart()).isEqualTo("KREDITKARTE");
        assertThat(vorschau.getAnalyseQuelle()).isEqualTo("KI");
        assertThat(vorschau.getAiRawJson()).isEqualTo(json.replace('\'', '"'));
        assertThat(vorschau.getBankkonto().iban()).isEqualTo("DE02120300000000202051");

        LieferantGeschaeftsdokument daten = speichern(json);
        assertThat(daten.getDokumentNummer()).isEqualTo("RL 12 - 90445327/02");
        assertThat(daten.getBetragNetto()).isEqualByComparingTo("100");
        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("119");
        assertThat(daten.getMwstSatz()).isEqualByComparingTo("0.19");
        assertThat(daten.getBestellnummer()).isNull();
        assertThat(daten.getReferenzNummer()).isEqualTo("AB-77");
        assertThat(daten.getSkontoTage()).isEqualTo(8);
        assertThat(daten.getSkontoProzent()).isEqualByComparingTo("2.5");
        assertThat(daten.getBereitsGezahlt()).isFalse();
        assertThat(daten.getBezahlt()).isFalse();
        assertThat(daten.getZahlungsart()).isEqualTo("KREDITKARTE");
        assertThat(daten.getDatenquelle()).isNull();
        assertThat(daten.getGelesenesBankkonto().iban()).isEqualTo("DE02120300000000202051");
        assertThat(daten.getPreisTyp()).as("den Preistyp nennt nur eine E-Rechnung").isNull();
    }

    @Test
    @DisplayName("Liefertermin liest nur das Speichern, Anschrift des Lieferanten nur die Vorschau")
    void nurAufEinerSeite() throws Exception {
        String json = """
                {'dokumentTyp':'AUFTRAGSBESTAETIGUNG','dokumentNummer':'AB-1','liefertermin':'2026-04-01',
                 'lieferantName':'Musterlieferant GmbH','lieferantStrasse':'Musterstraße 1',
                 'lieferantPlz':'12345','lieferantOrt':'Musterstadt'}""";

        AnalyzeResponse vorschau = vorschau(json);
        assertThat(vorschau.getLiefertermin()).isNull();
        assertThat(vorschau.getLieferantName()).isEqualTo("Musterlieferant GmbH");
        assertThat(vorschau.getLieferantStrasse()).isEqualTo("Musterstraße 1");
        assertThat(vorschau.getLieferantPlz()).isEqualTo("12345");
        assertThat(vorschau.getLieferantOrt()).isEqualTo("Musterstadt");
        assertThat(speichern(json).getLiefertermin()).isEqualTo(LocalDate.of(2026, 4, 1));
    }

    @Test
    @DisplayName("Betrag als deutscher Text: beide verwerfen die ganze Antwort")
    void betragAlsDeutscherText() throws Exception {
        String json = "{'dokumentTyp':'RECHNUNG','dokumentNummer':'4711','betragBrutto':'1.234,56'}";

        assertThat(vorschau(json)).isNull();
        analyse.kiAntwortet(json.replace('\'', '"'));
        assertThat(speichern(json).getDatenquelle()).isEqualTo("AI_PARSE_FAILED");
    }

    /** Aus {@code null} darf nirgends der Text „null“, 0 oder „nicht bezahlt“ werden. */
    @Test
    @DisplayName("Alle Angaben ausdrücklich null: alles bleibt leer, auf beiden Seiten")
    void allesNull() throws Exception {
        String json = """
                {'dokumentTyp':'LIEFERSCHEIN','dokumentNummer':null,'dokumentDatum':null,'betragNetto':null,
                 'betragBrutto':null,'mwstSatz':null,'liefertermin':null,'bestellnummer':null,'referenzNummer':null,
                 'zahlungsziel':null,'skontoTage':null,'skontoProzent':null,'nettoTage':null,'bereitsGezahlt':null,
                 'zahlungsart':null,'iban':null,'lieferantName':null,'lieferantStrasse':null,'lieferantPlz':null,
                 'lieferantOrt':null,'artikelPositionen':null,'confidence':null}""";

        AnalyzeResponse vorschau = vorschau(json);
        assertThat(vorschau).usingRecursiveComparison()
                .isEqualTo(AnalyzeResponse.builder().dokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN)
                        .aiConfidence(0.8).analyseQuelle("KI").aiRawJson(json.replace('\'', '"')).build());

        LieferantGeschaeftsdokument daten = speichern(json);
        assertThat(daten).extracting("dokumentNummer", "dokumentDatum", "betragNetto", "betragBrutto", "mwstSatz",
                "liefertermin", "bestellnummer", "referenzNummer", "zahlungsziel", "skontoTage", "skontoProzent",
                "nettoTage", "zahlungsart", "aiConfidence", "gelesenesBankkonto").containsOnlyNulls();
        assertThat(daten.getBezahlt()).isFalse();
        assertThat(daten.getManuellePruefungErforderlich()).as("die Nummer fehlt").isTrue();
    }

    @Test
    @DisplayName("Nicht lesbarer Liefertermin: nur er bleibt leer")
    void lieferterminNichtLesbar() throws Exception {
        LieferantGeschaeftsdokument daten =
                speichern("{'dokumentTyp':'LIEFERSCHEIN','dokumentNummer':'4711','liefertermin':'KW 14'}");

        assertThat(daten.getLiefertermin()).isNull();
        assertThat(daten.getDokumentNummer()).isEqualTo("4711");
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
            "Vorkasse, VORAUSKASSE", "prepaid, VORAUSKASSE", "SEPA-Lastschrift, SEPA_LASTSCHRIFT",
            "SEPA Direct Debit, SEPA_LASTSCHRIFT", "Bankeinzug, SEPA_LASTSCHRIFT", "VISA, KREDITKARTE",
            "Kartenzahlg., KREDITKARTE", "girocard, KREDITKARTE", "V Pay, KREDITKARTE", "PayPal, PAYPAL",
            "Amazon Pay, AMAZON_PAY", "Überweisung, UEBERWEISUNG", "Barzahlung, BAR", "Scheck, SONSTIGE" })
    @DisplayName("Zahlungsart wird vereinheitlicht")
    void zahlungsart(String roh, String erwartet) throws Exception {
        String json = "{'dokumentTyp':'LIEFERSCHEIN','dokumentNummer':'4711','zahlungsart':'%s'}".formatted(roh);

        assertThat(vorschau(json).getZahlungsart()).isEqualTo(erwartet);
        assertThat(speichern(json).getZahlungsart()).isEqualTo(erwartet);
    }

    @ParameterizedTest
    @ValueSource(strings = { "{'dokumentTyp':'RECHNUNG','artikelPos", "{'dokumentTyp': }" })
    @DisplayName("Vorschau: abgeschnittene oder unlesbare Antwort ergibt nichts, ohne zweiten Aufruf")
    void vorschauOhneNachversuch(String json) throws Exception {
        assertThat(vorschau(json)).isNull();

        assertThat(analyse.kiStufen()).containsExactly(STANDARD);
    }

    @Test
    @DisplayName("Vorschau prüft keine Pflichtangaben und fragt deshalb nie nach")
    void vorschauOhnePflichtpruefung() throws Exception {
        analyse.mitEigenemGruendlichModell();

        assertThat(vorschau("{'dokumentTyp':'RECHNUNG'}").getDokumentNummer()).isNull();

        assertThat(analyse.kiAufrufe).hasSize(1);
    }

    @Test
    @DisplayName("Vorschau auf Wunsch mit der Stufe Gründlich")
    void vorschauGruendlich() throws Exception {
        analyse.kiAntwortet("{\"dokumentTyp\":\"RECHNUNG\"}");

        analyse.vorschauGruendlich(analyse.pdf("beleg.pdf", 1), "beleg.pdf");

        assertThat(analyse.kiStufen()).containsExactly(GRUENDLICH);
        assertThat(analyse.kiAufrufe.getFirst().text()).isEqualTo("Analysiere dieses Dokument.");
    }

    @Test
    @DisplayName("Vorschau ohne KI ergibt nichts")
    void vorschauOhneKi() throws Exception {
        analyse.ohneKi();

        assertThat(analyse.vorschau(analyse.pdf("beleg.pdf", 1), "beleg.pdf")).isNull();
    }
}
