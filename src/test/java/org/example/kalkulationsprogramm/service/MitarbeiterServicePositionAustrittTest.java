package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterPosition;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDto;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterErstellenDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.AbteilungRepository;
import org.example.kalkulationsprogramm.repository.KrankenkasseRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterDokumentRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterNotizRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterPositionRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterStundenlohnRepository;
import org.example.kalkulationsprogramm.service.lohn.MitarbeiterMonatslohn;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import tools.jackson.databind.json.JsonMapper;

/** Position und Austrittsdatum im Mitarbeiter-Formular, mit dem JSON, das der Browser schickt. Heute ist der 30.12.2026. */
class MitarbeiterServicePositionAustrittTest {

    private static final String VORBEI = "2026-12-29";
    private static final Clock UHR = Clock.fixed(Instant.parse("2026-12-30T08:00:00Z"), TelefonKonfiguration.ZEITZONE);

    private final MitarbeiterRepository repository = mock(MitarbeiterRepository.class);
    private final MitarbeiterPositionRepository positionen = mock(MitarbeiterPositionRepository.class);
    private final Mitarbeiter max = new Mitarbeiter();
    private MitarbeiterService service;

    @BeforeEach
    void aufbauen() {
        MitarbeiterMonatslohn monatslohn = mock(MitarbeiterMonatslohn.class);
        given(monatslohn.aktuell(any())).willReturn(Optional.empty());
        service = new MitarbeiterService(repository, mock(MitarbeiterDokumentRepository.class),
                mock(MitarbeiterNotizRepository.class), mock(AbteilungRepository.class), mock(KrankenkasseRepository.class),
                mock(MitarbeiterStundenlohnRepository.class), monatslohn, mock(ApplicationEventPublisher.class),
                new PositionUndAustritt(positionen, UHR));
        given(repository.save(any())).willAnswer(i -> i.getArgument(0));
        MitarbeiterPosition bauleiter = new MitarbeiterPosition();
        bauleiter.setId(4L);
        bauleiter.setName("Bauleiter");
        given(positionen.findById(4L)).willReturn(Optional.of(bauleiter));
        max.setId(1L);
        max.setPosition(bauleiter);
        given(repository.findById(1L)).willReturn(Optional.of(max));
    }

    /** @param felder weitere JSON-Felder, z. B. {@code ,"positionId":4} */
    private MitarbeiterDto speichere(Long id, String felder) {
        String json = "{\"vorname\":\"Max\",\"nachname\":\"Mustermann\"" + felder + "}";
        return service.save(id, JsonMapper.builder().build().readValue(json, MitarbeiterErstellenDto.class));
    }

    @Test
    @DisplayName("Position: fehlt = bleibt, null = weg, unbekannt = 400")
    void position() {
        MitarbeiterDto dto = speichere(1L, "");
        assertThat(dto.getPositionId()).isEqualTo(4);
        assertThat(dto.getPositionName()).isEqualTo("Bauleiter");
        assertThat(speichere(1L, ",\"positionId\":null").getPositionId()).isNull();
        assertThat(speichere(null, ",\"positionId\":4").getPositionName()).isEqualTo("Bauleiter");
        assertThatThrownBy(() -> speichere(1L, ",\"positionId\":99")).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessageContaining("Position");
    }

    @Test
    @DisplayName("Austrittsdatum: fehlt = bleibt, null = weg, in der Zukunft bleibt aktiv")
    void austrittsdatum() {
        assertThat(speichere(1L, ",\"austrittsdatum\":\"2026-12-30\"").getAktiv()).as("letzter Tag").isTrue();
        assertThat(speichere(1L, "").getAustrittsdatum()).isEqualTo(LocalDate.of(2026, 12, 30));
        assertThat(speichere(1L, ",\"austrittsdatum\":null").getAustrittsdatum()).isNull();
    }

    @Test
    @DisplayName("Neues vergangenes Datum: sofort nicht aktiv, auch wenn aktiv mitkommt")
    void sofortNichtAktiv() {
        assertThat(speichere(1L, ",\"aktiv\":true,\"austrittsdatum\":\"" + VORBEI + "\"").getAktiv()).isFalse();
        assertThat(max.getNichtAktivSeit()).isNotNull();
        assertThat(speichere(null, ",\"austrittsdatum\":\"" + VORBEI + "\"").getAktiv()).isFalse();
    }

    @Test
    @DisplayName("Wieder aktiv nur ohne das vergangene Datum")
    void rueckkehr() {
        speichere(1L, ",\"austrittsdatum\":\"" + VORBEI + "\"");
        assertThat(speichere(1L, ",\"aktiv\":false").getAktiv()).as("Stammdaten ändern geht weiter").isFalse();
        for (String felder : new String[] { ",\"aktiv\":true", ",\"aktiv\":true,\"austrittsdatum\":\"" + VORBEI + "\"" }) {
            assertThatThrownBy(() -> speichere(1L, felder)).isInstanceOf(UngueltigeEingabeException.class).hasMessage(
                    "Das Austrittsdatum ist schon vorbei. Nimm es heraus, um den Mitarbeiter wieder auf aktiv zu stellen.");
        }
        assertThat(speichere(1L, ",\"aktiv\":true,\"austrittsdatum\":null").getAktiv()).isTrue();
        assertThat(max.getNichtAktivSeit()).isNull();
    }

    @Test
    @DisplayName("Vor dem Eintritt: 400. Von Hand auf nicht aktiv: kein Datum wird erfunden")
    void grenzen() {
        assertThatThrownBy(() -> speichere(1L, ",\"eintrittsdatum\":\"2026-05-01\",\"austrittsdatum\":\"2026-04-30\""))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Das Austrittsdatum liegt vor dem Eintrittsdatum.");
        max.setAustrittsdatum(null);
        assertThat(speichere(1L, ",\"aktiv\":false").getAustrittsdatum()).isNull();
    }
}
