package org.example.kalkulationsprogramm.service.signatur;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SignaturUebernahmeTest {

    private static final String PNG = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==";
    private static final SignaturPerson VORGABE = new SignaturPerson("Max Mustermann", "", "Werkstatt", "01234 567890", "",
            "max@mustermann-metallbau.example", "");

    private static SignaturPerson uebernimm(SignaturDaten alt) {
        return SignaturUebernahme.aus(alt, VORGABE, List.of("01234 567890", "+49 1234 567899"), List.of("info@mustermann-metallbau.example"));
    }

    @Test
    @DisplayName("Position, Foto und eigene Nummer kommen mit, Gleiches bleibt automatisch")
    void nurAbweichendes() {
        SignaturPerson p = uebernimm(SignaturDaten.builder().name("Max Mustermann").position(" Metallbaumeister ")
                .abteilung("Werkstatt").telefon("01234 567890-12").mobil("0170 1234567").fotoUrl(PNG).build());

        assertThat(p).isEqualTo(new SignaturPerson(null, "Metallbaumeister", null, "01234 567890-12", "0170 1234567", null, PNG));
    }

    @Test
    @DisplayName("Die Firmennummer und die Firmenadresse sind nichts Eigenes – auch anders geschrieben")
    void firmenwerteNicht() {
        SignaturPerson p = uebernimm(SignaturDaten.builder().telefon("(01234) 56 78 90").email("INFO@mustermann-metallbau.example").build());

        assertThat(p).isEqualTo(SignaturPerson.AUTOMATISCH);
    }

    @Test
    @DisplayName("Überlange Werte und unerlaubte Bilder bleiben draußen")
    void unbrauchbares() {
        SignaturPerson p = uebernimm(SignaturDaten.builder().position("x".repeat(301)).fotoUrl("data:image/svg+xml;base64,PHN2Zz4=").build());

        assertThat(p.angepasst()).isFalse();
    }

    @Test
    @DisplayName("Altes Foto über http bleibt draußen, der Rest kommt mit")
    void fotoUeberHttp() {
        assertThat(uebernimm(SignaturDaten.builder().position("Meister").fotoUrl("http://example.com/max.png").build()))
                .isEqualTo(new SignaturPerson(null, "Meister", null, null, null, null, null));
    }
}
