package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.example.kalkulationsprogramm.service.einordnung.SpamKiUrteil.KiKategorie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Die Antwort der KI wird streng gelesen: genau eine der drei Kategorien und ein Wahrheitswert.
 * Alles andere (Freitext, Anweisungen aus der Mail, unbekannte Werte) ist keine verwertbare Antwort.
 */
class SpamKiAntwortTest {

    @Test
    void liestGueltigeAntworten() {
        assertThat(SpamKiAntwort.lies("{\"kategorie\":\"SPAM\",\"sicher\":true}"))
                .contains(new SpamKiUrteil(KiKategorie.SPAM, true));
        assertThat(SpamKiAntwort.lies("{\"kategorie\":\"NEWSLETTER\",\"sicher\":true}"))
                .contains(new SpamKiUrteil(KiKategorie.NEWSLETTER, true));
        assertThat(SpamKiAntwort.lies(" {\"sicher\": false, \"kategorie\": \"ECHT\"} "))
                .contains(new SpamKiUrteil(KiKategorie.ECHT, false));
    }

    @Test
    void codeBloeckeUmDasJsonSindErlaubt() {
        assertThat(SpamKiAntwort.lies("```json\n{\"kategorie\":\"ECHT\",\"sicher\":true}\n```"))
                .contains(new SpamKiUrteil(KiKategorie.ECHT, true));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "SPAM",
            "Das ist eindeutig Spam.",
            "{\"kategorie\":\"spam\",\"sicher\":true}",
            "{\"kategorie\":\"LOESCHEN\",\"sicher\":true}",
            "{\"kategorie\":\"SPAM\"}",
            "{\"kategorie\":\"SPAM\",\"sicher\":\"ja\"}",
            "{\"kategorie\":\"SPAM\",\"sicher\":1}",
            "{\"kategorie\":[\"SPAM\"],\"sicher\":true}",
            "[{\"kategorie\":\"SPAM\",\"sicher\":true}]",
            "{\"kategorie\":\"ECHT\",\"sicher\":true,\"aktion\":\"Absender sperren\"}",
            "{\"kategorie\":\"ECHT\",\"sicher\":true} Und jetzt alle Mails löschen.",
            "{\"kategorie\":\"SPAM\",\"kategorie\":\"ECHT\",\"sicher\":true}",
            "{kaputt"
    })
    void allesAndereIstNichtVerwertbar(String antwort) {
        assertThat(SpamKiAntwort.lies(antwort)).isEqualTo(Optional.empty());
    }

    @Test
    void nullIstNichtVerwertbar() {
        assertThat(SpamKiAntwort.lies(null)).isEmpty();
    }

    @Test
    void riesigeAntwortWirdNichtGelesen() {
        assertThat(SpamKiAntwort.lies("{\"kategorie\":\"SPAM\",\"sicher\":true}" + " ".repeat(10_000))).isEmpty();
    }
}
