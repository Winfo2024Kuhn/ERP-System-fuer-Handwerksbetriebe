package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Ablage der Lohnabrechnungs-PDFs: UUID-Namen im Lohnabrechnungs-Ordner, nie außerhalb. */
class LohnabrechnungDateiablageTest {

    @TempDir Path ordner;

    @Test
    void speichertUnterUuidNamenImOrdner() throws Exception {
        LohnabrechnungDateiablage ablage = new LohnabrechnungDateiablage(ordner.resolve("lohn").toString());

        String name = ablage.speichere("%PDF-1.7 Max".getBytes(StandardCharsets.UTF_8));

        assertThat(name).matches("[0-9a-f-]{36}\\.pdf");
        assertThat(Files.readString(ordner.resolve("lohn").resolve(name))).isEqualTo("%PDF-1.7 Max");
    }

    @Test
    void loeschenBleibtImOrdner() throws Exception {
        Path fremd = Files.writeString(ordner.resolve("fremd.pdf"), "x");
        LohnabrechnungDateiablage ablage = new LohnabrechnungDateiablage(ordner.resolve("lohn").toString());
        String name = ablage.speichere(new byte[] {1});

        ablage.loesche("../fremd.pdf");
        ablage.loesche(null);
        ablage.loesche(name);

        assertThat(fremd).exists();
        assertThat(ordner.resolve("lohn").resolve(name)).doesNotExist();
    }

    @Test
    void anzeigenameOhnePfadUndSonderzeichen() {
        assertThat(LohnabrechnungDateiablage.bereinigterName("../../etc/Lohn: März?.pdf")).isEqualTo("Lohn_ März_.pdf");
        assertThat(LohnabrechnungDateiablage.bereinigterName("C:\\Users\\Max\\lohn.pdf")).isEqualTo("lohn.pdf");
        assertThat(LohnabrechnungDateiablage.bereinigterName("  ")).isNull();
        assertThat(LohnabrechnungDateiablage.bereinigterName(null)).isNull();
        assertThat(LohnabrechnungDateiablage.bereinigterName("a\u0000b.pdf")).isEqualTo("a_b.pdf");
    }

    @Test
    void erkenntPdfAmInhalt() {
        assertThat(LohnabrechnungDateiablage.istPdf("%PDF-1.4\n...".getBytes(StandardCharsets.US_ASCII))).isTrue();
        assertThat(LohnabrechnungDateiablage.istPdf("<html>%PDF-".getBytes(StandardCharsets.US_ASCII))).isFalse();
        assertThat(LohnabrechnungDateiablage.istPdf(new byte[] {'%', 'P'})).isFalse();
        assertThat(LohnabrechnungDateiablage.istPdf(null)).isFalse();
    }
}
