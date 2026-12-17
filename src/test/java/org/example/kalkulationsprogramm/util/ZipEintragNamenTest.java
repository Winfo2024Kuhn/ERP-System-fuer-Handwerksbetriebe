package org.example.kalkulationsprogramm.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ZipEintragNamenTest {

    @Test
    @DisplayName("Erster Name bleibt, weitere gleiche Namen bekommen (2), (3) vor der Endung")
    void nummeriertDoppelte() {
        ZipEintragNamen namen = new ZipEintragNamen();

        assertThat(namen.eindeutig("image.jpg")).isEqualTo("image.jpg");
        assertThat(namen.eindeutig("image.jpg")).isEqualTo("image (2).jpg");
        assertThat(namen.eindeutig("IMAGE.JPG")).isEqualTo("IMAGE (3).JPG");
        assertThat(namen.eindeutig("plan.pdf")).isEqualTo("plan.pdf");
    }

    @Test
    @DisplayName("Ohne Endung und mit führendem Punkt wird hinten nummeriert")
    void ohneEndung() {
        ZipEintragNamen namen = new ZipEintragNamen();

        assertThat(namen.eindeutig("notiz")).isEqualTo("notiz");
        assertThat(namen.eindeutig("notiz")).isEqualTo("notiz (2)");
        assertThat(namen.eindeutig(".profil")).isEqualTo(".profil");
        assertThat(namen.eindeutig(".profil")).isEqualTo(".profil (2)");
    }

    @Test
    @DisplayName("Ein vergebener Ersatzname wird nicht ein zweites Mal vergeben")
    void ersatznameKollidiertNicht() {
        ZipEintragNamen namen = new ZipEintragNamen();

        assertThat(namen.eindeutig("a (2).txt")).isEqualTo("a (2).txt");
        assertThat(namen.eindeutig("a.txt")).isEqualTo("a.txt");
        assertThat(namen.eindeutig("a.txt")).isEqualTo("a (3).txt");
    }

    @Test
    @DisplayName("Pfadanteile werden abgeschnitten (Zip-Slip), leerer Name bekommt einen Ersatz")
    void pfadUndLeer() {
        ZipEintragNamen namen = new ZipEintragNamen();

        assertThat(namen.eindeutig("../../etc/passwd")).isEqualTo("passwd");
        assertThat(namen.eindeutig("..\\boese.exe")).isEqualTo("boese.exe");
        assertThat(namen.eindeutig(null)).isEqualTo("anhang");
        assertThat(namen.eindeutig("  ")).isEqualTo("anhang (2)");
    }
}
