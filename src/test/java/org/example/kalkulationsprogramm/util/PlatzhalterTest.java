package org.example.kalkulationsprogramm.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PlatzhalterTest {

    private static final Map<String, String> WERTE = Map.of("SKONTO", "2 % $1", "KUNDENNAME", "{{SKONTO}}");

    @ParameterizedTest
    @ValueSource(strings = { "{{SKONTO}}", "{{skonto}}", "{{ Skonto }}", "{{\n SKONTO\t}}" })
    void jedeSchreibweiseWirdErkanntUndErsetzt(String platzhalter) {
        assertThat(Platzhalter.enthaelt("Gilt: " + platzhalter, Set.of("SKONTO"))).isTrue();
        assertThat(Platzhalter.ersetze("Gilt: " + platzhalter + ".", WERTE)).isEqualTo("Gilt: 2 % $1.");
    }

    @ParameterizedTest
    @ValueSource(strings = { "SKONTO", "{SKONTO}", "{{SKONTO}", "{{SKONTO X}}", "{{}}", "{{SEITENZAHL}}" })
    void anderesBleibtStehen(String text) {
        assertThat(Platzhalter.enthaelt(text, WERTE.keySet())).isFalse();
        assertThat(Platzhalter.ersetze(text, WERTE)).isEqualTo(text);
    }

    @Test
    void eingesetzteWerteWerdenNichtNochEinmalErsetzt() {
        assertThat(Platzhalter.ersetze("{{KUNDENNAME}}", WERTE)).isEqualTo("{{SKONTO}}");
        assertThat(Platzhalter.enthaelt(null, WERTE.keySet())).isFalse();
    }

    @Test
    void langeEingabenBleibenSchnell() {
        String boese = "{{" + " ".repeat(20_000) + "{{" + "A".repeat(20_000) + "{{".repeat(20_000);

        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            assertThat(Platzhalter.ersetze(boese, WERTE)).isEqualTo(boese);
            assertThat(Platzhalter.enthaelt(boese, WERTE.keySet())).isFalse();
        });
    }
}
