package org.example.kalkulationsprogramm.dto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SeiteTest {

    @Test
    @DisplayName("aus(): wandelt Einträge um und übernimmt Gesamtzahl, Seite und Seitengröße")
    void ausPage() {
        PageImpl<Integer> page = new PageImpl<>(List.of(1, 2), PageRequest.of(3, 2), 57);

        Seite<String> seite = Seite.aus(page, i -> "Nr. " + i);

        assertThat(seite.eintraege()).containsExactly("Nr. 1", "Nr. 2");
        assertThat(seite.gesamt()).isEqualTo(57);
        assertThat(seite.seite()).isEqualTo(3);
        assertThat(seite.seitenGroesse()).isEqualTo(2);
    }

    @Test
    @DisplayName("aus(): leere Seite bleibt leer, Gesamtzahl 0")
    void leer() {
        Seite<String> seite = Seite.aus(new PageImpl<Integer>(List.of(), PageRequest.of(0, 25), 0), String::valueOf);
        assertThat(seite.eintraege()).isEmpty();
        assertThat(seite.gesamt()).isZero();
        assertThat(seite.seitenGroesse()).isEqualTo(25);
    }

    @Test
    @DisplayName("JSON-Feldnamen: eintraege, gesamt, seite, seitenGroesse")
    void json() {
        String json = JsonMapper.builder().build()
                .writeValueAsString(new Seite<>(List.of("a"), 1, 0, 25));
        assertThat(json).isEqualTo("{\"eintraege\":[\"a\"],\"gesamt\":1,\"seite\":0,\"seitenGroesse\":25}");
    }
}
