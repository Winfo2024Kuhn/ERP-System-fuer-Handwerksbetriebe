package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Spam-Kennzeichnung des Mail-Anbieters (SpamAssassin, rspamd, Microsoft 365): nur eindeutige Werte
 * zählen, alles Unklare und Kaputte ist „kein Spam“.
 */
class AnbieterSpamKopfzeilenTest {

    private static boolean meldetSpam(Map<String, String> kopf) {
        return AnbieterSpamKopfzeilen.meldetSpam(name -> kopf.entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase(name))
                .map(Map.Entry::getValue)
                .findFirst().orElse(null));
    }

    @ParameterizedTest(name = "{0}: {1} → {2}")
    @CsvSource(delimiter = '|', value = {
            "X-Spam-Flag|YES|true",
            "X-Spam-Flag| yes |true",
            "X-Spam-Flag|NO|false",
            "X-Spam-Status|Yes, score=7.1 required=5.0 tests=BAYES_99|true",
            "X-Spam-Status|No, score=0.2 required=5.0|false",
            "X-Spam-Status|Yesterday|false",
            "X-Spam|yes|true",
            "X-Spam|Yes|true",
            "X-Spam|no|false",
            "X-MS-Exchange-Organization-SCL|5|true",
            "X-MS-Exchange-Organization-SCL|9|true",
            "X-MS-Exchange-Organization-SCL|1|false",
            "X-MS-Exchange-Organization-SCL|-1|false",
            "X-MS-Exchange-Organization-SCL|viel|false",
            "X-Forefront-Antispam-Report|CIP:192.0.2.1;CTRY:DE;LANG:de;SCL:6;SRV:;IPV:NLI;SFV:SPM|true",
            "X-Forefront-Antispam-Report|CIP:192.0.2.1;SCL:1;SFV:NSPM|false",
            "X-Forefront-Antispam-Report|CIP:192.0.2.1; SCL:5 ;SFV:SPM|true",
            "X-Forefront-Antispam-Report|SCL:-1|false",
            "X-Forefront-Antispam-Report|SCL:|false",
            "X-Forefront-Antispam-Report|XSCL:9|false"
    })
    void wertetGaengigeKopfzeilenAus(String name, String wert, boolean spam) {
        assertThat(meldetSpam(Map.of(name, wert))).isEqualTo(spam);
    }

    @Test
    void ohneKopfzeilenKeinSpam() {
        assertThat(meldetSpam(Map.of())).isFalse();
        assertThat(AnbieterSpamKopfzeilen.meldetSpam(null)).isFalse();
    }

    @Test
    void ueberlangeUndBoeswilligeWerteBleibenSchnellUndUnauffaellig() {
        String riesig = "SCL:1;".repeat(200_000) + "SCL:9";
        String wirr = ";".repeat(500_000);
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            assertThat(meldetSpam(Map.of("X-Forefront-Antispam-Report", wirr))).isFalse();
            // Nur der Anfang wird gelesen: Ein Spam-Wert ganz am Ende einer Riesen-Zeile zählt nicht.
            assertThat(meldetSpam(Map.of("X-Forefront-Antispam-Report", riesig))).isFalse();
        });
    }
}
