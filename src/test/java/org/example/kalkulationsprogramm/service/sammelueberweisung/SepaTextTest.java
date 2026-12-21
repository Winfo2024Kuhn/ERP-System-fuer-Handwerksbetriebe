package org.example.kalkulationsprogramm.service.sammelueberweisung;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SepaTextTest {

    @Test
    void umlauteWerdenUmgeschrieben() {
        assertThat(SepaText.bereinige("Müller & Söhne Straße Ärger Öl Übel", 70))
                .isEqualTo("Mueller + Soehne Strasse Aerger Oel Uebel");
    }

    @Test
    void akzenteVerlierenIhrZeichenUndUnerlaubtesWirdLeerzeichen() {
        assertThat(SepaText.bereinige("Café <script>alert(1)</script>; DROP TABLE", 140))
                .isEqualTo("Cafe script alert(1) /script DROP TABLE");
    }

    @Test
    void kuerztAufHoechstlaenge() {
        assertThat(SepaText.bereinige("Max Mustermann Metallbau", 10)).isEqualTo("Max Muster");
        assertThat(SepaText.bereinige("Ä".repeat(50), 70)).hasSize(70);
    }

    @Test
    void leerOderNullWirdNull() {
        assertThat(SepaText.bereinige(null, 70)).isNull();
        assertThat(SepaText.bereinige("  §§ ", 70)).isNull();
    }

    @Test
    void erlaubteZeichenBleiben() {
        assertThat(SepaText.bereinige("RE-123/2026 Kd-Nr 4711 (Teil 1): ok? 'ja', +2.5", 140))
                .isEqualTo("RE-123/2026 Kd-Nr 4711 (Teil 1): ok? 'ja', +2.5");
    }
}
