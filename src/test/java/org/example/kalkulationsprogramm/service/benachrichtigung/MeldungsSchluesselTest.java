package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class MeldungsSchluesselTest {

    @Test
    void typStehtVorDemErstenDoppelpunkt() {
        assertThat(MeldungsSchluessel.typ("TERMIN:5")).isEqualTo("TERMIN");
        assertThat(MeldungsSchluessel.typ("LK_URLAUB:3:2026-10-01")).isEqualTo("LK_URLAUB");
        assertThat(MeldungsSchluessel.typ("REKLAMATION")).isEmpty();
        assertThat(MeldungsSchluessel.typ(":5")).isEmpty();
        assertThat(MeldungsSchluessel.typ(null)).isEmpty();
    }

    @Test
    void mailsUndUebrigeGetrenntOhneDoppelte() {
        var geteilt = MeldungsSchluessel.teile(List.of("EMAIL:7", "TERMIN:1", "EMAIL:7", "TERMIN:1", "EMAIL:abc",
                "EMAIL:0", "EMAIL:-4", "EMAIL:99999999999999999999", "EMAIL:" + Long.MAX_VALUE, "LIEFERSCHEIN:2"));
        assertThat(geteilt.mailIds()).containsExactlyInAnyOrder(7L, Long.MAX_VALUE);
        assertThat(geteilt.uebrige()).containsExactly("TERMIN:1", "LIEFERSCHEIN:2");
    }
}
