package org.example.kalkulationsprogramm.service.ki;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturKiDto;
import org.example.kalkulationsprogramm.service.signatur.SignaturKiService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** „Mit KI gestalten“ ist aus, bis ein Admin es einschaltet – mit dem echten {@link KiDienst}. */
class SignaturKiZustimmungTest {

    private static final KiFunktion FUNKTION = KiFunktion.SIGNATUR_GESTALTEN;
    private static final SignaturKiDto.Anfrage WUNSCH = new SignaturKiDto.Anfrage("Mach den Namen größer",
            SignaturDaten.builder().firma("Mustermann Metallbau GmbH").build(), null, null);

    private EinstellungenImSpeicher speicher;
    private TestAnbieter gemini;
    private TestAnbieter mistral;
    private KiDienst dienst;
    private SignaturKiService service;

    @BeforeEach
    void setUp() {
        speicher = new EinstellungenImSpeicher();
        gemini = TestAnbieter.gemini();
        mistral = TestAnbieter.mistral();
        speicher.einstellungen.speichereSchluessel(gemini, "test-schluessel");
        speicher.einstellungen.speichereSchluessel(mistral, "test-schluessel");
        speicher.einstellungen.speichereAuswahl(KiAnbieterTyp.GEMINI, true);
        dienst = new KiDienst(List.of(gemini, mistral), speicher.einstellungen);
        service = new SignaturKiService(dienst);
    }

    @Test
    @DisplayName("Standard: aus – 503 mit Hinweis, es geht nichts raus")
    void ausgeschaltet() {
        String hinweis = "Ausgeschaltet. Signaturen gestaltest du dann ohne KI. Schaltest du das ein, gehen dein Wunsch, "
                + "der Aufbau der Signatur und deine Musterbilder an die KI.";

        assertThat(service.stand()).isEqualTo(new SignaturKiDto.Stand(false, false, hinweis));
        assertThatThrownBy(() -> service.gestalte(WUNSCH)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(e.getReason()).isEqualTo(hinweis);
        });
        assertThat(gemini.aufrufe).isEmpty();
        assertThat(mistral.aufrufe).isEmpty();
    }

    @Test
    @DisplayName("Eingeschaltet: läuft über den gewählten Anbieter; nach einem Anbieter-Wechsel wieder aus")
    void eingeschaltet() {
        dienst.stimmeZu(FUNKTION, true);
        gemini.antwort = "{\"html\":\"<p>{{NAME}}</p>\",\"antwort\":\"Erledigt.\"}";

        assertThat(service.stand()).isEqualTo(new SignaturKiDto.Stand(true, true, null));
        assertThat(service.gestalte(WUNSCH).html()).isEqualTo("<p>{{NAME}}</p>");
        assertThat(gemini.aufrufe).hasSize(1);

        speicher.einstellungen.speichereAuswahl(KiAnbieterTyp.MISTRAL, true);
        assertThat(service.stand().verfuegbar()).isFalse();
        assertThat(mistral.aufrufe).isEmpty();
    }
}
