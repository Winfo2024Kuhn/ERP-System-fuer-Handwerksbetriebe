package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Uhr zum Verstellen: Der stündliche Lauf lässt sich so über mehrere Tage durchspielen. */
@TestConfiguration
public class StellbareUhr {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static volatile Instant jetzt = Instant.EPOCH;

    static void stelleAuf(LocalDate tag) {
        jetzt = tag.atTime(9, 0).atZone(BERLIN).toInstant();
    }

    @Bean
    Clock clock() {
        return new Clock() {
            @Override public ZoneId getZone() { return BERLIN; }
            @Override public Clock withZone(ZoneId zone) { return fixed(jetzt, zone); }
            @Override public Instant instant() { return jetzt; }
        };
    }
}
