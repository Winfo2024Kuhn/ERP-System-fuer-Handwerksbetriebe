package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.ki.KiModellStufe.GRUENDLICH;
import static org.example.kalkulationsprogramm.service.ki.KiModellStufe.STANDARD;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterFehler;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiNichtVerfuegbar;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Der einzelne KI-Aufruf beim Auslesen: Anfrage, Mindestabstand, Wiederholung, Modellstufe. */
class DokumentKiAufrufTest {

    private static final byte[] DATEI = { 1, 2, 3 };
    private static final String RECHNUNG = """
            {"dokumentTyp":"RECHNUNG","dokumentNummer":"RE-2026-0001","betragBrutto":119.00}""";

    @TempDir
    Path ablage;

    private DokumentAnalyseTestAufbau analyse;

    @BeforeEach
    void setUp() {
        analyse = new DokumentAnalyseTestAufbau(ablage);
    }

    private static KiAnbieterFehler ueberlastet() {
        return new KiAnbieterFehler("Die KI ist gerade überlastet.", 503, true);
    }

    @Nested
    @DisplayName("Aufruf mit eigenem Prompt")
    class MitEigenemPrompt {

        private String antwortAuf(String kiText) {
            analyse.kiAntwortet(kiText);
            return analyse.rufKiMitPrompt(DATEI, "application/pdf", "Wie viele Dokumente?");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(quoteCharacter = '"', value = {
                "reines JSON,                 \"  {'a':1}~ \",                          {'a':1}",
                "json-Block,                  \"```json~{'a':1}~```\",                  {'a':1}",
                "json-Block mit Text drumrum, \"Gern:~```json~{'a':1}~```~Viel Erfolg\", {'a':1}",
                "Block ohne Sprache,          \"```~[1]~```\",                          [1]",
                "json-Block ohne Ende,        \"```json~{'a':1}\",                      ```json~{'a':1}",
                "Block ohne Ende,             \"Text ```~[1]\",                         Text ```~[1]" })
        @DisplayName("JSON wird aus dem Markdown-Block geholt")
        void jsonAusMarkdown(String fall, String kiText, String erwartet) {
            assertThat(antwortAuf(kiText.replace('~', '\n'))).isEqualTo(erwartet.replace('~', '\n'));
        }

        @Test
        @DisplayName("Stufe Standard, 120 Sekunden, keine Systemanweisung, kein JSON-Modus")
        void anfrage() {
            antwortAuf("{}");

            var aufruf = analyse.kiAufrufe.getFirst();
            assertThat(aufruf.stufe()).isEqualTo(STANDARD);
            assertThat(aufruf.text()).isEqualTo("Wie viele Dokumente?");
            assertThat(aufruf.datei()).isEqualTo(DATEI);
            assertThat(aufruf.mimeType()).isEqualTo("application/pdf");
            assertThat(aufruf.anfrage().zeitlimit()).isEqualTo(Duration.ofSeconds(120));
            assertThat(aufruf.anfrage().systemAnweisung()).isEmpty();
            assertThat(aufruf.anfrage().jsonAntwort()).isFalse();
            assertThat(aufruf.anfrage().temperatur()).isNull();
            assertThat(aufruf.anfrage().maxAusgabe()).isNull();
        }

        @Test
        @DisplayName("Auf Wunsch mit der Stufe Gründlich")
        void gruendlich() {
            analyse.kiAntwortet("{}");

            analyse.rufKiMitPromptGruendlich(DATEI, "image/png", "Was steht da?");

            assertThat(analyse.kiStufen()).containsExactly(GRUENDLICH);
        }

        @Test
        @DisplayName("Ohne eingerichtete KI kein Aufruf")
        void ohneKi() {
            analyse.ohneKi();

            assertThat(analyse.rufKiMitPrompt(DATEI, "application/pdf", "Wie viele?")).isNull();

            verify(analyse.kiDienst, never()).sende(any(), any(), any());
        }

        @Test
        @DisplayName("Kein zweiter Versuch, auch nicht bei einem vorübergehenden Fehler")
        void keineWiederholung() {
            analyse.kiAntwortet(ueberlastet());

            assertThat(analyse.rufKiMitPrompt(DATEI, "application/pdf", "Wie viele?")).isNull();

            assertThat(analyse.kiAufrufe).hasSize(1);
        }

        @Test
        @DisplayName("Zwischen zwei KI-Aufrufen liegt mindestens eine halbe Sekunde")
        void mindestabstand() {
            analyse.mitEchtemMindestabstand();
            analyse.kiAntwortet("{}", "{}");

            analyse.rufKiMitPrompt(DATEI, "application/pdf", "Erster");
            long start = System.nanoTime();
            analyse.rufKiMitPrompt(DATEI, "application/pdf", "Zweiter");

            // Etwas Luft: gemessen wird ab Ende des ersten Aufrufs, nicht ab seinem Zeitstempel.
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThan(Duration.ofMillis(400));
        }
    }

    @Nested
    @DisplayName("Aufruf der Dokumentanalyse")
    class Dokumentanalyse {

        private LieferantGeschaeftsdokument lies(Object... kiAntworten) throws Exception {
            analyse.kiAntwortet(kiAntworten);
            return analyse.liesOhneSpeichern(analyse.pdf("beleg.pdf", 1), "beleg.pdf");
        }

        @Test
        @DisplayName("Anfrage: fester Prompt, JSON, Temperatur 0, 65536 Tokens, 180 Sekunden")
        void anfrage() throws Exception {
            lies(RECHNUNG);

            var aufruf = analyse.kiAufrufe.getFirst();
            assertThat(aufruf.stufe()).isEqualTo(STANDARD);
            assertThat(aufruf.text()).isEqualTo("Analysiere dieses Dokument.");
            assertThat(aufruf.anfrage().systemAnweisung())
                    .startsWith("Du bist ein Experte für die Analyse von deutschen Geschäftsdokumenten.")
                    .contains(LieferantDokumentPositionLeser.REGEL_BELEGNUMMER_UND_BEZUG)
                    .endsWith("Solche Dokumente sind nie buchhalterisch verwertbare Belege.\n");
            assertThat(aufruf.anfrage().jsonAntwort()).isTrue();
            assertThat(aufruf.anfrage().temperatur()).isZero();
            assertThat(aufruf.anfrage().maxAusgabe()).isEqualTo(65536);
            assertThat(aufruf.anfrage().zeitlimit()).isEqualTo(Duration.ofSeconds(180));
            verify(analyse.kiDienst).verfuegbar(KiFunktion.DOKUMENT_ANALYSE);
        }

        /** Wartet die echten Pausen ab (2 s + 4 s); der einzige langsame Test dieser Klasse. */
        @Test
        @DisplayName("Vorübergehender Fehler: bis zu drei Versuche, der letzte mit der Stufe Gründlich")
        void wiederholung() throws Exception {
            long start = System.nanoTime();

            LieferantGeschaeftsdokument daten = lies(ueberlastet(), ueberlastet(), RECHNUNG);

            assertThat(daten.getDokumentNummer()).isEqualTo("RE-2026-0001");
            assertThat(analyse.kiStufen()).containsExactly(STANDARD, STANDARD, GRUENDLICH);
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofMillis(5900));
        }

        @Test
        @DisplayName("Dauerhafter Fehler: kein zweiter Versuch")
        void dauerhafterFehler() throws Exception {
            LieferantGeschaeftsdokument daten = lies(new KiAnbieterFehler("Schlüssel ungültig.", 401, false));

            assertThat(daten.getDatenquelle()).isEqualTo("AI_FAILED");
            assertThat(analyse.kiAufrufe).hasSize(1);
        }

        @Test
        @DisplayName("KI-Funktion ausgeschaltet oder unbekannter Fehler: kein zweiter Versuch")
        void andereFehler() throws Exception {
            assertThat(lies(new KiNichtVerfuegbar(KiFunktion.DOKUMENT_ANALYSE, "Keine KI eingerichtet."))
                    .getDatenquelle()).isEqualTo("AI_FAILED");
            assertThat(lies(new IllegalStateException("kaputt")).getDatenquelle()).isEqualTo("AI_FAILED");

            assertThat(analyse.kiAufrufe).hasSize(2);
        }

        @Test
        @DisplayName("Wird das Warten unterbrochen, endet die Wiederholung und die Unterbrechung bleibt gemerkt")
        void unterbrochen() throws Exception {
            Path pdf = analyse.pdf("beleg.pdf", 1);
            Runnable unterbrechen = () -> Thread.currentThread().interrupt();
            analyse.kiAntwortet(unterbrechen, ueberlastet());
            LieferantGeschaeftsdokument daten;
            boolean unterbrochen;
            try {
                daten = analyse.liesOhneSpeichern(pdf, "beleg.pdf");
            } finally {
                unterbrochen = Thread.interrupted();
            }

            assertThat(daten.getDatenquelle()).isEqualTo("AI_FAILED");
            assertThat(unterbrochen).isTrue();
            assertThat(analyse.kiStufen()).isEqualTo(List.of(STANDARD));
        }

        @Test
        @DisplayName("Ohne eingerichtete KI kein Aufruf, der Beleg bleibt zur Prüfung")
        void ohneKi() throws Exception {
            analyse.ohneKi();

            LieferantGeschaeftsdokument daten = lies();

            assertThat(daten.getDatenquelle()).isEqualTo("AI_FAILED");
            assertThat(daten.getManuellePruefungErforderlich()).isTrue();
            verify(analyse.kiDienst, never()).sende(any(), any(), any());
        }
    }
}
