package org.example.kalkulationsprogramm.service.terminkalender;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Text für {{ANTWORTFRIST}} in der Bestätigungsmail. */
class AnfrageFristEinstellungTest {

    @Test
    void spanne() {
        assertThat(new AnfrageFristEinstellung(true, 3, 4).text()).isEqualTo("3–4 Werktage");
    }

    @Test
    void gleicheWerte() {
        assertThat(new AnfrageFristEinstellung(true, 3, 3).text()).isEqualTo("3 Werktage");
    }

    @Test
    void einWerktag() {
        assertThat(new AnfrageFristEinstellung(true, 1, 1).text()).isEqualTo("1 Werktag");
        assertThat(new AnfrageFristEinstellung(true, 1, 2).text()).isEqualTo("1–2 Werktage");
    }
}
