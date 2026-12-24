package org.example.kalkulationsprogramm.service.rechnungpdf;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Eine Regel für Drucker und E-Rechnungs-Sperre: Kennung oder Typ „watermark“. */
class WasserzeichenTest {

    @Test
    void kennungOderTypGenuegt() {
        assertThat(Wasserzeichen.ist("watermark", "watermark")).isTrue();
        assertThat(Wasserzeichen.ist("watermark", "text")).isTrue();
        assertThat(Wasserzeichen.ist("watermark", null)).isTrue();
        assertThat(Wasserzeichen.ist("w1", "watermark")).isTrue();
        assertThat(Wasserzeichen.ist(null, "watermark")).isTrue();
    }

    @Test
    void andereBloeckeSindKeinWasserzeichen() {
        assertThat(Wasserzeichen.ist("t1", "text")).isFalse();
        assertThat(Wasserzeichen.ist(null, null)).isFalse();
    }
}
