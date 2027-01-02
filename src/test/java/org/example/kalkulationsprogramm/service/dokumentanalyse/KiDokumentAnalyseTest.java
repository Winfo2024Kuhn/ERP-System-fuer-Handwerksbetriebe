package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentAnalyseTestAufbau.abgeschnitten;
import static org.example.kalkulationsprogramm.service.ki.KiModellStufe.GRUENDLICH;
import static org.example.kalkulationsprogramm.service.ki.KiModellStufe.STANDARD;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.nio.file.Path;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterFehler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Ablauf der KI-Analyse eines Belegs: wann die KI noch einmal gefragt wird und was am Ende gilt. */
class KiDokumentAnalyseTest {

    private static final String OHNE_POSITIONEN = "Analysiere dieses Dokument. WICHTIG: Gib artikelPositionen als "
            + "leeres Array [] zurück um die Antwort kurz zu halten.";
    private static final String MIT_POSITIONEN = "Analysiere dieses Dokument.";
    private static final String NUR_POSITIONEN = "Lies alle Positionen dieses Dokuments aus.";

    private static final String VOLLSTAENDIG = """
            {"dokumentTyp":"RECHNUNG","dokumentNummer":"RE-2026-0001","betragBrutto":119.00,
             "artikelPositionen":[{"bezeichnung":"Flachstahl"}]}""";
    private static final String KOPFDATEN = """
            {"dokumentTyp":"RECHNUNG","dokumentNummer":"RE-2026-0001","betragBrutto":119.00,"artikelPositionen":[]}""";
    private static final String OHNE_BETRAG = """
            {"dokumentTyp":"RECHNUNG","dokumentNummer":"RE-2026-0001","artikelPositionen":[]}""";
    private static final String HALBE_ANTWORT = "{\"dokumentTyp\":\"RECHNUNG\",\"artikelPos";
    /** Klammern gehen auf, trotzdem kein lesbares JSON. */
    private static final String UNLESBAR = "{\"dokumentTyp\": }";

    @TempDir
    Path ablage;

    private DokumentAnalyseTestAufbau analyse;

    @BeforeEach
    void setUp() {
        analyse = new DokumentAnalyseTestAufbau(ablage);
    }

    private LieferantGeschaeftsdokument lies(int seiten, Object... kiAntworten) throws Exception {
        analyse.kiAntwortet(kiAntworten);
        return analyse.liesOhneSpeichern(analyse.pdf("beleg.pdf", seiten), "beleg.pdf");
    }

    private static KiAnbieterFehler gescheitert() {
        return new KiAnbieterFehler("Anfrage abgelehnt.", 400, false);
    }

    @Test
    @DisplayName("Vollständige Antwort: ein Aufruf, keine Prüfung, keine Datenquelle")
    void vollstaendig() throws Exception {
        LieferantGeschaeftsdokument daten = lies(1, VOLLSTAENDIG);

        assertThat(daten.getManuellePruefungErforderlich()).isFalse();
        assertThat(daten.getDatenquelle()).isNull();
        assertThat(daten.getAiRawJson()).isEqualTo(VOLLSTAENDIG);
        assertThat(daten.getAnalysiertAm()).isNotNull();
        assertThat(daten.getAusgelesenePositionen()).hasSize(1);
        assertThat(analyse.kiStufen()).containsExactly(STANDARD);
    }

    @Test
    @DisplayName("Keine Antwort: leerer Beleg zur Prüfung")
    void keineAntwort() throws Exception {
        LieferantGeschaeftsdokument daten = lies(1, gescheitert());

        assertThat(daten.getDatenquelle()).isEqualTo("AI_FAILED");
        assertThat(daten.getManuellePruefungErforderlich()).isTrue();
        assertThat(daten.getAnalysiertAm()).isNotNull();
        assertThat(daten.getAiRawJson()).isNull();
        assertThat(daten.getDetectedTyp()).isNull();
    }

    @Test
    @DisplayName("Unerwarteter Fehler im Ablauf: leerer Beleg zur Prüfung")
    void unerwarteterFehler() throws Exception {
        when(analyse.kiDienst.modell(any(), any())).thenThrow(new IllegalStateException("kaputt"));

        LieferantGeschaeftsdokument daten = lies(1, OHNE_BETRAG);

        assertThat(daten.getDatenquelle()).isEqualTo("AI_ERROR");
        assertThat(daten.getManuellePruefungErforderlich()).isTrue();
        assertThat(daten.getDokumentNummer()).isNull();
    }

    @Nested
    @DisplayName("Abgeschnittene Antwort")
    class Abgeschnitten {

        @Test
        @DisplayName("Am Klammerbild erkannt: Kopfdaten ohne Positionen, dann Positionen seitenweise")
        void kopfdatenDannSeitenweise() throws Exception {
            LieferantGeschaeftsdokument daten = lies(2, HALBE_ANTWORT, KOPFDATEN,
                    "{\"artikelPositionen\":[{\"bezeichnung\":\"Flachstahl\"},{\"bezeichnung\":\"Rundrohr\"}]}");

            assertThat(analyse.kiAufrufe).extracting(DokumentAnalyseTestAufbau.KiAufruf::text)
                    .containsExactly(MIT_POSITIONEN, OHNE_POSITIONEN, NUR_POSITIONEN);
            assertThat(analyse.kiStufen()).containsExactly(STANDARD, STANDARD, STANDARD);
            assertThat(daten.getAusgelesenePositionen()).extracting(AusgelesenePosition::bezeichnung)
                    .containsExactly("Flachstahl", "Rundrohr");
            assertThat(daten.getAiRawJson()).contains("RE-2026-0001", "Rundrohr");
            assertThat(daten.getManuellePruefungErforderlich()).isFalse();
        }

        @Test
        @DisplayName("Vom Anbieter gemeldet: gilt auch, wenn das JSON vollständig aussieht")
        void vomAnbieterGemeldet() throws Exception {
            // Eine Seite lässt sich nicht weiter aufteilen: kein Aufruf für Positionen
            LieferantGeschaeftsdokument daten = lies(1, abgeschnitten(VOLLSTAENDIG), KOPFDATEN);

            assertThat(analyse.kiAufrufe).hasSize(2);
            assertThat(daten.getAiRawJson()).isEqualTo(KOPFDATEN);
            assertThat(daten.getAusgelesenePositionen()).as("nicht ausgelesen, nicht „keine“").isNull();
            assertThat(daten.getManuellePruefungErforderlich()).isFalse();
        }

        @Test
        @DisplayName("Seiten nicht lesbar: Kopfdaten bleiben, Positionen gelten als nicht ausgelesen")
        void seitenNichtLesbar() throws Exception {
            LieferantGeschaeftsdokument daten = lies(2, HALBE_ANTWORT, KOPFDATEN,
                    gescheitert(), gescheitert());

            assertThat(daten.getDokumentNummer()).isEqualTo("RE-2026-0001");
            assertThat(daten.getAusgelesenePositionen()).isNull();
            assertThat(daten.getAiRawJson()).isEqualTo(KOPFDATEN);
        }

        @Test
        @DisplayName("Unerkannter Typ: keine Positionen nachlesen")
        void unerkannterTyp() throws Exception {
            LieferantGeschaeftsdokument daten = lies(2, HALBE_ANTWORT, "{\"dokumentNummer\":\"4711\"}");

            assertThat(analyse.kiAufrufe).hasSize(2);
            assertThat(daten.getDetectedTyp()).isNull();
            assertThat(daten.getAusgelesenePositionen()).isNull();
        }

        @Test
        @DisplayName("Auch die Kopfdaten abgeschnitten: dritter Aufruf mit der Stufe Gründlich")
        void kopfdatenAuchAbgeschnitten() throws Exception {
            LieferantGeschaeftsdokument daten = lies(1, HALBE_ANTWORT, HALBE_ANTWORT, KOPFDATEN);

            assertThat(analyse.kiStufen()).containsExactly(STANDARD, STANDARD, GRUENDLICH);
            assertThat(analyse.kiAufrufe.getLast().text()).isEqualTo(OHNE_POSITIONEN);
            assertThat(daten.getDokumentNummer()).isEqualTo("RE-2026-0001");
        }

        @Test
        @DisplayName("Alles abgeschnitten: nach vier Aufrufen zur Prüfung, mit der letzten Antwort")
        void allesAbgeschnitten() throws Exception {
            LieferantGeschaeftsdokument daten = lies(1, HALBE_ANTWORT, HALBE_ANTWORT, HALBE_ANTWORT,
                    "{\"letzter\":\"Versuch");

            assertThat(analyse.kiStufen()).containsExactly(STANDARD, STANDARD, GRUENDLICH, GRUENDLICH);
            assertThat(daten.getDatenquelle()).isEqualTo("AI_PARSE_FAILED");
            assertThat(daten.getManuellePruefungErforderlich()).isTrue();
            assertThat(daten.getAiRawJson()).isEqualTo("{\"letzter\":\"Versuch");
        }

        @Test
        @DisplayName("Kopfdaten unvollständig: der Nachversuch liest alles, seine Positionen zählen")
        void nachversuchLiestPositionenMit() throws Exception {
            analyse.mitEigenemGruendlichModell();

            LieferantGeschaeftsdokument daten = lies(2, HALBE_ANTWORT, OHNE_BETRAG, VOLLSTAENDIG);

            assertThat(analyse.kiAufrufe).extracting(DokumentAnalyseTestAufbau.KiAufruf::text)
                    .containsExactly(MIT_POSITIONEN, OHNE_POSITIONEN, MIT_POSITIONEN);
            assertThat(daten.getAusgelesenePositionen()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("Nicht lesbare Antwort")
    class NichtLesbar {

        @Test
        @DisplayName("Zweiter Aufruf mit der Stufe Gründlich, auch ohne eigenes Modell dafür")
        void nachversuch() throws Exception {
            LieferantGeschaeftsdokument daten = lies(1, UNLESBAR, VOLLSTAENDIG);

            assertThat(analyse.kiStufen()).containsExactly(STANDARD, GRUENDLICH);
            assertThat(analyse.kiAufrufe.getLast().text()).isEqualTo(MIT_POSITIONEN);
            assertThat(daten.getAusgelesenePositionen()).hasSize(1);
            assertThat(daten.getManuellePruefungErforderlich()).isFalse();
        }

        @Test
        @DisplayName("Auch danach nicht lesbar: zur Prüfung, mit der ersten Antwort")
        void bleibtUnlesbar() throws Exception {
            LieferantGeschaeftsdokument daten = lies(1, UNLESBAR, "{\"zweite\": }");

            assertThat(daten.getDatenquelle()).isEqualTo("AI_PARSE_FAILED");
            assertThat(daten.getManuellePruefungErforderlich()).isTrue();
            assertThat(daten.getAnalysiertAm()).isNotNull();
            assertThat(daten.getAiRawJson()).isEqualTo(UNLESBAR);
        }

        @Test
        @DisplayName("Abgeschnittene gründliche Antwort wird verworfen, auch wenn sie lesbar ist")
        void abgeschnittenerNachversuch() throws Exception {
            LieferantGeschaeftsdokument daten = lies(1, UNLESBAR, abgeschnitten(VOLLSTAENDIG));

            assertThat(daten.getDatenquelle()).isEqualTo("AI_PARSE_FAILED");
            assertThat(daten.getDokumentNummer()).isNull();
        }
    }

    @Nested
    @DisplayName("Pflichtangaben fehlen")
    class PflichtangabenFehlen {

        @Test
        @DisplayName("Kein eigenes Modell für Gründlich: kein zweiter Aufruf, zur Prüfung")
        void ohneEigenesModell() throws Exception {
            LieferantGeschaeftsdokument daten = lies(1, OHNE_BETRAG);

            assertThat(analyse.kiAufrufe).hasSize(1);
            assertThat(daten.getManuellePruefungErforderlich()).isTrue();
            assertThat(daten.getDatenquelle()).isNull();
            assertThat(daten.getDokumentNummer()).isEqualTo("RE-2026-0001");
        }

        @Test
        @DisplayName("Nachversuch vollständig: sein Ergebnis gilt, keine Prüfung")
        void nachversuchVollstaendig() throws Exception {
            analyse.mitEigenemGruendlichModell();

            LieferantGeschaeftsdokument daten = lies(1, OHNE_BETRAG, VOLLSTAENDIG);

            assertThat(analyse.kiStufen()).containsExactly(STANDARD, GRUENDLICH);
            assertThat(daten.getBetragBrutto()).isEqualByComparingTo("119.00");
            assertThat(daten.getManuellePruefungErforderlich()).isFalse();
        }

        @Test
        @DisplayName("Nachversuch auch unvollständig: trotzdem gilt das zweite Ergebnis, zur Prüfung")
        void nachversuchUnvollstaendig() throws Exception {
            analyse.mitEigenemGruendlichModell();

            LieferantGeschaeftsdokument daten = lies(1, OHNE_BETRAG,
                    "{\"dokumentTyp\":\"RECHNUNG\",\"betragBrutto\":50}");

            assertThat(daten.getBetragBrutto()).isEqualByComparingTo("50");
            assertThat(daten.getDokumentNummer()).as("aus dem ersten Ergebnis wird nichts übernommen").isNull();
            assertThat(daten.getManuellePruefungErforderlich()).isTrue();
        }

        @Test
        @DisplayName("Nachversuch abgeschnitten, gescheitert oder unlesbar: das erste Ergebnis bleibt, zur Prüfung")
        void nachversuchUnbrauchbar() throws Exception {
            analyse.mitEigenemGruendlichModell();

            for (Object nachversuch : new Object[] { abgeschnitten(VOLLSTAENDIG), gescheitert(), UNLESBAR }) {
                LieferantGeschaeftsdokument daten = lies(1, OHNE_BETRAG, nachversuch);

                assertThat(daten.getAiRawJson()).isEqualTo(OHNE_BETRAG);
                assertThat(daten.getManuellePruefungErforderlich()).isTrue();
            }
        }
    }

    @Nested
    @DisplayName("Sonstiges")
    class Sonstiges {

        private static final String SONSTIGES = "{\"dokumentTyp\":\"SONSTIG\",\"istGeschaeftsdokument\":false}";

        @ParameterizedTest
        @ValueSource(strings = {
                "{\"dokumentTyp\":\"SONSTIG\",\"betragNetto\":100}",
                "{\"dokumentTyp\":\"SONSTIG\",\"betragBrutto\":119}",
                "{\"istGeschaeftsdokument\":false,\"dokumentNummer\":\"4711\"}" })
        @DisplayName("Nennt die KI eine Nummer oder einen Betrag, ist es kein klares Sonstiges")
        void nichtKlar(String json) throws Exception {
            LieferantGeschaeftsdokument daten = lies(1, json, json);

            assertThat(analyse.kiStufen()).containsExactly(STANDARD, GRUENDLICH);
            assertThat(daten.getDatenquelle()).isEqualTo("AI_PARSE_FAILED");
            assertThat(daten.getDetectedTyp()).isNull();
        }

        @Test
        @DisplayName("Nachversuch erkennt doch eine Rechnung: sie gilt")
        void nachversuchErkenntRechnung() throws Exception {
            LieferantGeschaeftsdokument daten = lies(1,
                    "{\"dokumentTyp\":\"SONSTIG\",\"betragBrutto\":119}", VOLLSTAENDIG);

            assertThat(daten.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            assertThat(daten.getManuellePruefungErforderlich()).isFalse();
        }

        @Test
        @DisplayName("Neuer gespeicherter Beleg ohne Typ oder mit Sonstiges: ein Aufruf, keine Prüfung")
        void offenerTyp() throws Exception {
            for (LieferantDokumentTyp typ : new LieferantDokumentTyp[] { null, LieferantDokumentTyp.SONSTIG }) {
                analyse.kiAufrufe.clear();
                analyse.kiAntwortet(SONSTIGES);
                var beleg = analyse.belegMitPdf(10L, typ);

                LieferantGeschaeftsdokument daten = analyse.analysiere(beleg);

                assertThat(analyse.kiAufrufe).hasSize(1);
                assertThat(daten.getManuellePruefungErforderlich()).isFalse();
                assertThat(beleg.getTyp()).isEqualTo(LieferantDokumentTyp.SONSTIG);
            }
        }

        @Test
        @DisplayName("Von Hand eingestufter Beleg ohne Daten: Nachversuch, dann zur Prüfung")
        void festerTyp() throws Exception {
            analyse.kiAntwortet(SONSTIGES, SONSTIGES);
            var beleg = analyse.belegMitPdf(11L, LieferantDokumentTyp.LIEFERSCHEIN);

            LieferantGeschaeftsdokument daten = analyse.analysiere(beleg);

            assertThat(analyse.kiStufen()).containsExactly(STANDARD, GRUENDLICH);
            assertThat(daten.getDatenquelle()).isEqualTo("AI_PARSE_FAILED");
            assertThat(beleg.getTyp()).isEqualTo(LieferantDokumentTyp.LIEFERSCHEIN);
        }
    }
}
