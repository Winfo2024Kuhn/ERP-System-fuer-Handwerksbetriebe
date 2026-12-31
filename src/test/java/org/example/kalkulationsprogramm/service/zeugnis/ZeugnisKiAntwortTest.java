package org.example.kalkulationsprogramm.service.zeugnis;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Die Antwort der KI ist eine unsichere Eingabe. */
class ZeugnisKiAntwortTest {

    private final ObjectMapper mapper = JsonMapper.builderWithJackson2Defaults().build();

    private java.util.Optional<ZeugnisKiAntwort> lies(String json) {
        return ZeugnisKiAntwort.lies(mapper, json, 5, 3);
    }

    @Test
    void liestUndBegrenzt() {
        ZeugnisKiAntwort a = lies("{\"zeugnisse\":[{\"seiten\":\"1-2,4\",\"bezeichnung\":\"<b>" + "x".repeat(900)
                + "</b>\",\"art\":\"3.1 " + "y".repeat(50) + "\",\"zeilen\":[1,3,3,0,99,\"a\"],\"unsicher\":true}]}")
                .orElseThrow();
        ZeugnisKiAntwort.Gelesen t = a.teile().getFirst();
        assertThat(t.seiten()).containsExactly(1, 2, 4);
        assertThat(t.merkmale().getBezeichnung()).doesNotContain("<").hasSize(ZeugnisTeil.MAX_BEZEICHNUNG);
        assertThat(t.art()).hasSizeLessThanOrEqualTo(ZeugnisTeil.MAX_ART);
        assertThat(t.zeilen()).containsExactly(1, 3);
        assertThat(t.unsicher()).isTrue();
    }

    @Test
    void lehntUnbrauchbaresGanzAb() {
        assertThat(lies(null)).isEmpty();
        assertThat(lies("{")).isEmpty();
        assertThat(lies("{\"zeugnisse\":[]}")).isEmpty();
        assertThat(lies("{\"zeugnisse\":[5]}")).isEmpty();
        assertThat(lies("{\"zeugnisse\":[{\"seiten\":\"\",\"bezeichnung\":\"x\"}]}")).isEmpty();
        assertThat(lies("{\"zeugnisse\":[{\"seiten\":\"6\",\"bezeichnung\":\"x\"}]}")).isEmpty();
        String teil = "{\"seiten\":\"1\",\"bezeichnung\":\"x\"}";
        assertThat(lies("{\"zeugnisse\":[" + String.join(",", java.util.Collections.nCopies(61, teil)) + "]}")).isEmpty();
    }

    @Test
    void fehlenderNameUndTextAlsSeitenzahl() {
        ZeugnisKiAntwort.Gelesen t = lies("{\"zeugnisse\":[{\"seiten\":3}]}").orElseThrow().teile().getFirst();
        assertThat(t.seiten()).containsExactly(3);
        assertThat(t.merkmale().getBezeichnung()).isEqualTo("Werkstoffzeugnis");
        assertThat(t.zeilen()).isEmpty();
    }
}
