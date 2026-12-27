package org.example.kalkulationsprogramm.service.emailki;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

class KiMailAntwortTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    @DisplayName("Mail und Fundstellen werden gelesen, auch als Text-Nummer und im Codeblock")
    void liest() {
        KiMailAntwort antwort = KiMailAntwort.lies("```json\n{\"email\":\"<p>Hi</p>\",\"punkte\":[{\"nr\":1,\"zitat\":\"Hi\"},"
                + "{\"nr\":\"2\",\"zitat\":\"Da\"},{\"nr\":\"x\"},{\"zitat\":null},7]}\n```", JSON);
        assertThat(antwort.email()).isEqualTo("<p>Hi</p>");
        assertThat(antwort.zitate()).containsEntry(1, "Hi").containsEntry(2, "Da").hasSize(2);
    }

    @Test
    @DisplayName("Feld text oder reiner Text geht ebenfalls, dann ohne Fundstellen")
    void rueckfall() {
        assertThat(KiMailAntwort.lies("{\"text\":\"<p>Hi</p>\"}", JSON).email()).isEqualTo("<p>Hi</p>");
        assertThat(KiMailAntwort.lies("Passt morgen", JSON)).isEqualTo(new KiMailAntwort("Passt morgen", java.util.Map.of()));
    }
}
