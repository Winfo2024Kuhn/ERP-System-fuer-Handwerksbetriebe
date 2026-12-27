package org.example.kalkulationsprogramm.service.ki;

import org.example.kalkulationsprogramm.service.EmailAiService;
import org.example.kalkulationsprogramm.service.emailki.EmailKiVorbereitung;
import org.example.kalkulationsprogramm.service.emailki.pseudonym.Angabensammler;
import org.example.kalkulationsprogramm.service.emailki.pseudonym.BezugsdatenLader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** „Text verbessern“ ist aus, bis ein Admin es einschaltet – mit dem echten {@link KiDienst}. */
class EmailTextZustimmungTest {

    private static final String ENTWURF = "<p>Passt Dienstag</p>";

    private EinstellungenImSpeicher speicher;
    private TestAnbieter gemini;
    private TestAnbieter mistral;
    private KiDienst dienst;
    private EmailAiService service;

    @BeforeEach
    void setUp() {
        speicher = new EinstellungenImSpeicher();
        gemini = TestAnbieter.gemini();
        mistral = TestAnbieter.mistral();
        speicher.einstellungen.speichereSchluessel(gemini, "test-schluessel");
        speicher.einstellungen.speichereSchluessel(mistral, "test-schluessel");
        speicher.einstellungen.speichereAuswahl(KiAnbieterTyp.GEMINI, true);
        dienst = new KiDienst(List.of(gemini, mistral), speicher.einstellungen);
        BezugsdatenLader lader = mock(BezugsdatenLader.class);
        when(lader.lade(any())).thenReturn(new Angabensammler());
        service = new EmailAiService(new ObjectMapper(), dienst, new EmailKiVorbereitung(), lader);
        ReflectionTestUtils.setField(service, "enabled", true);
    }

    @Test
    @DisplayName("Standard: aus – 503 mit Hinweis, kein Text geht raus")
    void ausgeschaltet() {
        assertThat(KiFunktion.EMAIL_TEXT.brauchtZustimmung()).isTrue();
        assertThatThrownBy(() -> service.beautify(ENTWURF, null, null, null)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(e.getReason()).startsWith("Ausgeschaltet. Texte schreibst du dann ohne KI.");
        });
        assertThat(gemini.aufrufe).isEmpty();
        assertThat(mistral.aufrufe).isEmpty();
    }

    @Test
    @DisplayName("Eingeschaltet: nur der gewählte Anbieter wird gefragt; nach einem Wechsel wieder aus")
    void eingeschaltet() {
        dienst.stimmeZu(KiFunktion.EMAIL_TEXT, true);
        try {
            service.beautify(ENTWURF, null, null, null);
        } catch (Exception e) {
            assertThat(e).as("Antwort des Testanbieters ist keine Mail").isNotInstanceOf(ResponseStatusException.class);
        }
        assertThat(gemini.aufrufe).isNotEmpty();
        assertThat(mistral.aufrufe).isEmpty();

        speicher.einstellungen.speichereAuswahl(KiAnbieterTyp.MISTRAL, true);
        assertThatThrownBy(() -> service.beautify(ENTWURF, null, null, null)).isInstanceOf(ResponseStatusException.class);
        assertThat(mistral.aufrufe).isEmpty();
    }

    @Test
    @DisplayName("Ausgeschaltet: Eine Mail nur aus einer Tabelle kommt ohne KI unverändert zurück")
    void nurTabelle() throws Exception {
        assertThat(service.beautify("<table><tbody><tr><td>Zaun</td></tr></tbody></table>", null, null, null).body()).contains("Zaun");
        assertThat(gemini.aufrufe).isEmpty();
    }

    @Test
    @DisplayName("Der Hinweis nennt, was an die KI geht und was getauscht wird")
    void hinweis() {
        assertThat(KiFunktion.EMAIL_TEXT.ohneZustimmungHinweis()).contains("auf Knopfdruck", "zitierte E-Mail", "Namen, Adressen und Nummern", "unbekannter Name");
    }
}
