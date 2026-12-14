package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;

import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EigeneMailDomainsTest {

    @Test
    @DisplayName("Domains aller eigenen Absender-Postfächer, klein geschrieben; Freemail und Kaputtes fallen weg")
    void domainsDerPostfaecher() {
        EmailAbsenderRepository postfaecher = mock(EmailAbsenderRepository.class);
        when(postfaecher.findeAlleAdressen()).thenReturn(Arrays.asList(
                "Info@Musterbetrieb.example", "buero@musterbetrieb.example", "rechnung@musterbetrieb-metall.example",
                "max.mustermann@gmx.de", "kaputt", null));

        assertThat(new EigeneMailDomains(postfaecher).alle())
                .containsExactlyInAnyOrder("musterbetrieb.example", "musterbetrieb-metall.example");
    }
}
