package org.example.kalkulationsprogramm.service.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.lohn.TestPdfs;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/** Gemeinsame Prüfung hochgeladener PDFs (Lohnabrechnungen, BG-Bescheide). */
class HochgeladenePdfTest {

    private static MockMultipartFile datei(String name, byte[] inhalt) {
        return new MockMultipartFile("datei", name, "application/pdf", inhalt);
    }

    @Test
    void pruefeLiefertInhaltBereinigtenNamenUndSeiten() {
        byte[] pdf = TestPdfs.mitSeiten(3);

        HochgeladenePdf.Geprueft geprueft = HochgeladenePdf.pruefe(datei("../../BGHM: 2025?.pdf", pdf));

        assertThat(geprueft.inhalt()).isEqualTo(pdf);
        assertThat(geprueft.anzeigeName()).isEqualTo("BGHM_ 2025_.pdf");
        assertThat(geprueft.seitenGesamt()).isEqualTo(3);
    }

    @Test
    void ohneDateiKeinePdf() {
        assertThatThrownBy(() -> HochgeladenePdf.pruefe(null)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage(HochgeladenePdf.KEINE_PDF);
        assertThatThrownBy(() -> HochgeladenePdf.pruefe(datei("a.pdf", new byte[0])))
                .hasMessage(HochgeladenePdf.KEINE_PDF);
    }

    @Test
    void inhaltZaehltNichtDieEndung() {
        assertThatThrownBy(() -> HochgeladenePdf.pruefe(datei("bescheid.pdf",
                "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8))))
                .hasMessage(HochgeladenePdf.KEINE_PDF);
    }

    @Test
    void zuGrossPasswortUndKaputt() {
        MockMultipartFile gross = new MockMultipartFile("datei", "a.pdf", "application/pdf",
                new byte[(int) HochgeladenePdf.MAX_DATEIGROESSE + 1]);
        assertThatThrownBy(() -> HochgeladenePdf.pruefe(gross)).hasMessage(HochgeladenePdf.ZU_GROSS);
        assertThatThrownBy(() -> HochgeladenePdf.pruefe(datei("a.pdf", TestPdfs.mitPasswort())))
                .hasMessage(HochgeladenePdf.PASSWORT);
        byte[] kaputt = "%PDF-1.7 kaputt".getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> HochgeladenePdf.pruefe(datei("a.pdf", kaputt))).hasMessage(HochgeladenePdf.KEINE_PDF);
    }

    @Test
    void meldungenWieBeiLohnabrechnungen() {
        assertThat(HochgeladenePdf.KEINE_PDF).isEqualTo("Bitte eine PDF-Datei auswählen.");
        assertThat(HochgeladenePdf.ZU_GROSS).isEqualTo("Die Datei ist zu groß (höchstens 20 MB).");
        assertThat(HochgeladenePdf.PASSWORT)
                .isEqualTo("Die PDF ist mit einem Passwort geschützt. Bitte eine PDF ohne Passwort ablegen.");
    }

    @Test
    void anzeigenameOhnePfadUndSonderzeichen() {
        assertThat(HochgeladenePdf.bereinigterName("../../etc/Lohn: März?.pdf")).isEqualTo("Lohn_ März_.pdf");
        assertThat(HochgeladenePdf.bereinigterName("C:\\Users\\Max\\lohn.pdf")).isEqualTo("lohn.pdf");
        assertThat(HochgeladenePdf.bereinigterName("  ")).isNull();
        assertThat(HochgeladenePdf.bereinigterName(null)).isNull();
        assertThat(HochgeladenePdf.bereinigterName("a\u0000b.pdf")).isEqualTo("a_b.pdf");
    }

    @Test
    void erkenntPdfAmInhalt() {
        assertThat(HochgeladenePdf.istPdf("%PDF-1.4\n...".getBytes(StandardCharsets.US_ASCII))).isTrue();
        assertThat(HochgeladenePdf.istPdf("<html>%PDF-".getBytes(StandardCharsets.US_ASCII))).isFalse();
        assertThat(HochgeladenePdf.istPdf(new byte[] {'%', 'P'})).isFalse();
        assertThat(HochgeladenePdf.istPdf(null)).isFalse();
    }

    @Test
    void langerNameWirdGekuerztEndungBleibt() {
        String lang = "a".repeat(300) + ".PDF";
        assertThat(HochgeladenePdf.gekuerzterName(lang)).hasSize(255).endsWith(".PDF");
        assertThat(HochgeladenePdf.gekuerzterName("b".repeat(300))).hasSize(255);
        assertThat(HochgeladenePdf.gekuerzterName("kurz.pdf")).isEqualTo("kurz.pdf");
        assertThat(HochgeladenePdf.gekuerzterName(null)).isNull();
    }
}
