package org.example.kalkulationsprogramm.service.signatur;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** {@code scripts/demo/demo-signaturen.sql} enthält fertiges HTML; es muss genau das sein, was das Programm erzeugt. */
class DemoSignaturenTest {

    private static String abschnitt(String marke) throws IOException {
        String marker = Pattern.quote("$" + marke + "$");
        Matcher m = Pattern.compile(marker + "(.*?)" + marker, Pattern.DOTALL)
                .matcher(Files.readString(Path.of("scripts/demo/demo-signaturen.sql")));
        assertThat(m.find()).as(marke).isTrue();
        return m.group(1);
    }

    @Test
    @DisplayName("Demo: gespeicherte Angaben sind gültig und passen zum gespeicherten HTML")
    void htmlPasstZuDenAngaben() throws IOException {
        SignaturDaten firma = SignaturDatenJson.lese(abschnitt("firma")).orElseThrow();
        SignaturDaten auto = SignaturDatenJson.lese(abschnitt("auto")).orElseThrow();

        assertThat(SignaturVorbelegung.ohnePerson(SignaturDatenPruefung.zumSpeichern(firma))).isEqualTo(firma);
        assertThat(SignaturDatenPruefung.zumSpeichern(auto)).isEqualTo(auto);
        assertThat(abschnitt("html")).isEqualTo(SignaturHtmlErzeuger.fertig(auto));
    }
}
