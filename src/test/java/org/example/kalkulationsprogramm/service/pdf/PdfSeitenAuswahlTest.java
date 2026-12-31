package org.example.kalkulationsprogramm.service.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/** Seitenangaben wie „1,3-4“ lesen, prüfen und Seiten aus einer PDF schneiden. */
class PdfSeitenAuswahlTest {

    private static final String FORMAT = "Bitte die Seiten so angeben: 1 oder 1-2 oder 1,3.";

    // ==================== Nutzereingabe (streng) ====================

    @Test
    void leerOderFehlendHeisstGanzePdf() {
        assertThat(PdfSeitenAuswahl.lies(null, 5)).isEmpty();
        assertThat(PdfSeitenAuswahl.lies("", 5)).isEmpty();
        assertThat(PdfSeitenAuswahl.lies("   ", 5)).isEmpty();
    }

    @Test
    void einzelneSeiteBereichUndListe() {
        assertThat(PdfSeitenAuswahl.lies("3", 5)).containsExactly(3);
        assertThat(PdfSeitenAuswahl.lies("1-2", 5)).containsExactly(1, 2);
        assertThat(PdfSeitenAuswahl.lies("1,3", 5)).containsExactly(1, 3);
        assertThat(PdfSeitenAuswahl.lies("1,3-4", 5)).containsExactly(1, 3, 4);
    }

    @Test
    void leerzeichenErlaubtSortiertOhneDubletten() {
        assertThat(PdfSeitenAuswahl.lies(" 4 , 1 - 2 ,2, 1 ", 5)).containsExactly(1, 2, 4);
        assertThat(PdfSeitenAuswahl.lies("3-3", 5)).containsExactly(3);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a", "1-", "-2", "1,,3", "1,", ",1", "1-2-3", "3-1", "1;2", "1.5",
            "'; DROP TABLE lohnabrechnung; --", "<script>alert(1)</script>", "１", "12345"})
    void ungueltigesFormat400(String eingabe) {
        assertThatThrownBy(() -> PdfSeitenAuswahl.lies(eingabe, 5))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage(FORMAT);
    }

    @Test
    void mehrAls50ZeichenIstUngueltig() {
        String lang = "1,".repeat(25) + "1"; // 51 Zeichen
        assertThatThrownBy(() -> PdfSeitenAuswahl.lies(lang, 5)).hasMessage(FORMAT);
        String genau50 = "1,".repeat(24) + "1 ";
        assertThat(PdfSeitenAuswahl.lies(genau50, 5)).containsExactly(1);
    }

    @Test
    void seiteAusserhalbNenntSeiteUndGesamtzahl() {
        assertThatThrownBy(() -> PdfSeitenAuswahl.lies("2,7", 5))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Seite 7 gibt es in der PDF nicht. Sie hat 5 Seiten.");
        assertThatThrownBy(() -> PdfSeitenAuswahl.lies("3-9", 5))
                .hasMessage("Seite 9 gibt es in der PDF nicht. Sie hat 5 Seiten.");
        assertThatThrownBy(() -> PdfSeitenAuswahl.lies("0", 5))
                .hasMessage("Seite 0 gibt es in der PDF nicht. Sie hat 5 Seiten.");
    }

    @Test
    void einzahlBeiEinerSeite() {
        assertThatThrownBy(() -> PdfSeitenAuswahl.lies("2", 1))
                .hasMessage("Seite 2 gibt es in der PDF nicht. Sie hat 1 Seite.");
    }

    @Test
    void grosserBereichWirdNichtAusgerolltBevorErGeprueftIst() {
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            assertThatThrownBy(() -> PdfSeitenAuswahl.lies("1-9999,1-9999,1-9999", 5))
                    .hasMessage("Seite 9999 gibt es in der PDF nicht. Sie hat 5 Seiten.");
        });
    }

    @Test
    void keinReDosBeiLangenEingaben() {
        String boese = "1".repeat(10_000) + "-";
        assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> assertThatThrownBy(() -> PdfSeitenAuswahl.lies(boese, 5)).hasMessage(FORMAT));
        assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> assertThatCode(() -> PdfSeitenAuswahl.liesTolerant(boese, 5)).doesNotThrowAnyException());
    }

    // ==================== KI-Antwort (tolerant, wie bisher die Steuerberater-Ablage) ====================

    @Test
    void tolerantEinzelneSeiteUndBereich() {
        assertThat(PdfSeitenAuswahl.liesTolerant("3", 5)).containsExactly(3);
        assertThat(PdfSeitenAuswahl.liesTolerant(" 1 - 2 ", 5)).containsExactly(1, 2);
    }

    @Test
    void tolerantUnsinnOderLeerHeisstGanzePdf() {
        assertThat(PdfSeitenAuswahl.liesTolerant(null, 3)).containsExactly(1, 2, 3);
        assertThat(PdfSeitenAuswahl.liesTolerant("", 3)).containsExactly(1, 2, 3);
        assertThat(PdfSeitenAuswahl.liesTolerant("Seite drei", 3)).containsExactly(1, 2, 3);
        assertThat(PdfSeitenAuswahl.liesTolerant("1,3", 3)).containsExactly(1, 2, 3);
        assertThat(PdfSeitenAuswahl.liesTolerant("99999999999999999999", 3)).containsExactly(1, 2, 3);
    }

    @Test
    void tolerantWirdAufDiePdfBegrenzt() {
        assertThat(PdfSeitenAuswahl.liesTolerant("4-9", 5)).containsExactly(4, 5);
        assertThat(PdfSeitenAuswahl.liesTolerant("9", 5)).containsExactly(5);
        assertThat(PdfSeitenAuswahl.liesTolerant("0-2", 5)).containsExactly(1, 2);
        assertThat(PdfSeitenAuswahl.liesTolerant("4-2", 5)).containsExactly(4);
    }

    @Test
    void langeAufzaehlungNurMitEigenerGrenze() {
        String jedeZweite = java.util.stream.IntStream.iterate(1, i -> i < 60, i -> i + 2)
                .mapToObj(String::valueOf).collect(java.util.stream.Collectors.joining(","));

        assertThatThrownBy(() -> PdfSeitenAuswahl.lies(jedeZweite, 60)).hasMessage(FORMAT);
        assertThat(PdfSeitenAuswahl.lies(jedeZweite, 60, 300)).hasSize(30);
    }

    // ==================== Text und Ausschneiden ====================

    @Test
    void alsTextFasstBereicheZusammen() {
        assertThat(PdfSeitenAuswahl.alsText(List.of(1))).isEqualTo("1");
        assertThat(PdfSeitenAuswahl.alsText(List.of(3, 4))).isEqualTo("3-4");
        assertThat(PdfSeitenAuswahl.alsText(List.of(1, 3, 4, 5, 8))).isEqualTo("1,3-5,8");
        assertThat(PdfSeitenAuswahl.alsText(List.of())).isEmpty();
    }

    @Test
    void schneidetGenauDieGewaehltenSeitenAus() throws Exception {
        try (PDDocument original = Loader.loadPDF(TestPdfs.mitSeiten(5))) {
            byte[] teil = PdfSeitenAuswahl.schneide(original, List.of(1, 3, 4));

            assertThat(TestPdfs.seitenNummern(teil)).containsExactly(1, 3, 4);
        }
    }

    @Test
    void ohneAuswahlAlleSeiten() throws Exception {
        try (PDDocument original = Loader.loadPDF(TestPdfs.mitSeiten(3))) {
            assertThat(TestPdfs.seitenNummern(PdfSeitenAuswahl.schneide(original, List.of())))
                    .containsExactly(1, 2, 3);
        }
    }
}
