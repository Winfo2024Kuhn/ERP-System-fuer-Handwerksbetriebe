package org.example.kalkulationsprogramm.service.ki;

import org.example.kalkulationsprogramm.dto.Email.EmailKiAntwortenRequest;
import org.example.kalkulationsprogramm.service.emailki.EmailAntwortService;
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

/** „Antwort schreiben“ ist aus, bis ein Admin es einschaltet – mit dem echten {@link KiDienst}. */
class EmailAntwortZustimmungTest {

    private static final EmailKiAntwortenRequest ANFRAGE = new EmailKiAntwortenRequest("Passt Dienstag?", null, null, null);

    private EinstellungenImSpeicher speicher;
    private TestAnbieter gemini;
    private TestAnbieter mistral;
    private KiDienst dienst;
    private EmailAntwortService service;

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
        service = new EmailAntwortService(new ObjectMapper(), dienst, new EmailKiVorbereitung(), lader);
        ReflectionTestUtils.setField(service, "enabled", true);
    }

    @Test
    @DisplayName("Standard: aus – 503 mit Hinweis, keine fremde Mail geht raus")
    void ausgeschaltet() {
        assertThat(KiFunktion.EMAIL_ANTWORT.brauchtZustimmung()).isTrue();
        assertThatThrownBy(() -> service.schlageVor(ANFRAGE)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(e.getReason()).startsWith("Ausgeschaltet. Antworten schreibst du dann selbst.");
        });
        assertThat(gemini.aufrufe).isEmpty();
        assertThat(mistral.aufrufe).isEmpty();
    }

    @Test
    @DisplayName("Eingeschaltet: nur der gewählte Anbieter wird gefragt; nach einem Wechsel wieder aus")
    void eingeschaltet() {
        dienst.stimmeZu(KiFunktion.EMAIL_ANTWORT, true);
        try {
            service.schlageVor(ANFRAGE);
        } catch (Exception e) {
            assertThat(e).as("Antwort des Testanbieters ist keine Mail").isNotInstanceOf(ResponseStatusException.class);
        }
        assertThat(gemini.aufrufe).isNotEmpty();
        assertThat(mistral.aufrufe).isEmpty();

        speicher.einstellungen.speichereAuswahl(KiAnbieterTyp.MISTRAL, true);
        assertThatThrownBy(() -> service.schlageVor(ANFRAGE)).isInstanceOf(ResponseStatusException.class);
        assertThat(mistral.aufrufe).isEmpty();
    }
}
