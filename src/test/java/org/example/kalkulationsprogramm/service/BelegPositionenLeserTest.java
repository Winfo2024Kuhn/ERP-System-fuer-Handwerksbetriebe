package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.example.kalkulationsprogramm.domain.BelegPosition;
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentKiAufruf;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class BelegPositionenLeserTest {

    @TempDir Path ordner;

    private final DokumentKiAufruf ki = mock(DokumentKiAufruf.class);
    private final BelegPositionenLeser leser =
            new BelegPositionenLeser(ki, JsonMapper.builderWithJackson2Defaults().build());
    private Path datei;

    @BeforeEach
    void vorbereiten() throws IOException {
        datei = Files.writeString(ordner.resolve("bon.jpg"), "bild");
    }

    @Test
    @DisplayName("Positionen eines Mischbons stehen in Prozent, auch wenn die KI einen Anteil liefert")
    void mwstSatzInProzent() throws Exception {
        antworte("""
                {"positionen":[{"beschreibung":"Schrauben","betragBrutto":11.90,"mwstSatz":0.19},
                 {"beschreibung":"Brot","betragBrutto":2.14,"mwstSatz":7.00}, {"betragBrutto":"0,25"}]}
                """);

        var positionen = leser.lies(datei, "image/jpeg").orElseThrow();

        assertThat(positionen).hasSize(3).noneMatch(BelegPosition::isIstFuerFirma);
        assertThat(positionen.get(0).getMwstSatz()).isEqualByComparingTo("19");
        assertThat(positionen.get(1).getMwstSatz()).isEqualByComparingTo("7");
        assertThat(positionen.get(2).getMwstSatz()).isNull();
        assertThat(positionen.get(2).getBeschreibung()).isEqualTo("Position 3");
        assertThat(positionen.get(2).getBetragBrutto()).isEqualByComparingTo("0.25");
    }

    @Test
    void ohneKiKommtNichts() throws Exception {
        antworte(null);
        assertThat(leser.lies(datei, "image/jpeg")).isEmpty();
    }

    @Test
    void bonOhneEinzelpostenIstLeer() throws Exception {
        antworte("{\"positionen\":[]}");
        assertThat(leser.lies(datei, "image/jpeg")).hasValueSatisfying(p -> assertThat(p).isEmpty());
    }

    @Test
    void unlesbareAntwortIstEinFehler() {
        antworte("kein JSON");
        assertThatThrownBy(() -> leser.lies(datei, "image/jpeg")).isInstanceOf(RuntimeException.class);
    }

    private void antworte(String json) {
        when(ki.rufKiMitPrompt(any(), eq("image/jpeg"), anyString())).thenReturn(json);
    }
}
