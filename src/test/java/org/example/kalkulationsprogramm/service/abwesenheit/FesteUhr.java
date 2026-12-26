package org.example.kalkulationsprogramm.service.abwesenheit;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Der Server läuft in UTC und steht auf 30.11.2026 23:30 – in Berlin ist schon der 01.12.2026. */
@TestConfiguration
public class FesteUhr {

    @Bean
    Clock clock() {
        return Clock.fixed(Instant.parse("2026-11-30T23:30:00Z"), ZoneOffset.UTC);
    }
}
