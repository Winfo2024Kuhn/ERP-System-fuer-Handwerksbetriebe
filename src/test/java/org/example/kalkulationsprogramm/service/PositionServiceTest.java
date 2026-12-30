package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.MitarbeiterPosition;
import org.example.kalkulationsprogramm.dto.Position.PositionDto;
import org.example.kalkulationsprogramm.dto.Position.PositionSpeichernDto;
import org.example.kalkulationsprogramm.repository.MitarbeiterPositionRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class PositionServiceTest {

    private final MitarbeiterPositionRepository positionen = mock(MitarbeiterPositionRepository.class);
    private final MitarbeiterRepository mitarbeiter = mock(MitarbeiterRepository.class);
    private final PositionService service = new PositionService(positionen, mitarbeiter);
    private final MitarbeiterPosition bauleiter = new MitarbeiterPosition();

    @BeforeEach
    void bestand() {
        bauleiter.setId(4L);
        bauleiter.setName("Bauleiter");
        given(positionen.findById(4L)).willReturn(Optional.of(bauleiter));
        given(positionen.saveAndFlush(any())).willAnswer(i -> i.getArgument(0));
    }

    private static void status(Runnable aufruf, HttpStatus status, String text) {
        assertThatThrownBy(aufruf::run).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(status);
            assertThat(e.getReason()).contains(text);
        });
    }

    @Test
    @DisplayName("Liste nach Name, Umlaute an ihrer Stelle")
    void liste() {
        given(positionen.findMitAnzahl()).willReturn(List.of(new PositionDto(1L, "Werkstatt", null, 0),
                new PositionDto(2L, "Übersetzer", null, 0), new PositionDto(3L, "büro", null, 2)));
        assertThat(service.liste()).extracting(PositionDto::name).containsExactly("büro", "Übersetzer", "Werkstatt");
    }

    @Test
    @DisplayName("Anlegen: Text bereinigt, leere Beschreibung wird null")
    void anlegen() {
        PositionDto neu = service.erstelle(new PositionSpeichernDto("  Werkstattleiter\u0000 ", " "));
        assertThat(neu.name()).isEqualTo("Werkstattleiter");
        assertThat(neu.beschreibung()).isNull();
        assertThat(neu.anzahlMitarbeiter()).isZero();
    }

    @Test
    @DisplayName("Ohne Name, zu lang oder doppelt")
    void ablehnen() {
        status(() -> service.erstelle(null), HttpStatus.BAD_REQUEST, "Namen");
        status(() -> service.erstelle(new PositionSpeichernDto(" ", null)), HttpStatus.BAD_REQUEST, "Namen");
        status(() -> service.erstelle(new PositionSpeichernDto("x".repeat(101), null)), HttpStatus.BAD_REQUEST, "100");
        status(() -> service.erstelle(new PositionSpeichernDto("x", "y".repeat(2001))), HttpStatus.BAD_REQUEST, "2000");
        given(positionen.existsByNameIgnoreCase("bauleiter")).willReturn(true);
        status(() -> service.erstelle(new PositionSpeichernDto("bauleiter", null)), HttpStatus.CONFLICT,
                "Eine Position „bauleiter“ gibt es schon.");
        verify(positionen, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Ändern: Anzahl bleibt, unbekannte 404, fremder Name 409")
    void aendern() {
        given(mitarbeiter.countByPosition_Id(4L)).willReturn(2L);
        assertThat(service.aendere(4L, new PositionSpeichernDto("Bauleitung", "Plant")))
                .isEqualTo(new PositionDto(4L, "Bauleitung", "Plant", 2));
        status(() -> service.aendere(9L, new PositionSpeichernDto("x", null)), HttpStatus.NOT_FOUND, "nicht mehr");
        given(positionen.existsByNameIgnoreCaseAndIdNot("Büro", 4L)).willReturn(true);
        status(() -> service.aendere(4L, new PositionSpeichernDto("Büro", null)), HttpStatus.CONFLICT, "Büro");
    }

    @Test
    @DisplayName("Löschen nur, wenn niemand die Position hat; sonst 409 mit Anzahl")
    void loeschen() {
        given(mitarbeiter.countByPosition_Id(4L)).willReturn(1L, 3L, 0L);
        status(() -> service.loesche(4L), HttpStatus.CONFLICT, "1 Mitarbeiter hat");
        status(() -> service.loesche(4L), HttpStatus.CONFLICT, "3 Mitarbeiter haben");
        verify(positionen, never()).delete(any());
        service.loesche(4L);
        verify(positionen).delete(bauleiter);
        status(() -> service.loesche(9L), HttpStatus.NOT_FOUND, "nicht mehr");
    }

    @Test
    @DisplayName("Jemand anderes war einen Moment schneller: gleiche Meldung wie sonst, kein Datenbankfehler")
    void gleichzeitig() {
        given(positionen.saveAndFlush(any())).willThrow(new DataIntegrityViolationException("uk_mitarbeiter_position_name"));
        status(() -> service.erstelle(new PositionSpeichernDto("Büro", null)), HttpStatus.CONFLICT,
                "Eine Position „Büro“ gibt es schon.");
        status(() -> service.aendere(4L, new PositionSpeichernDto("Büro", null)), HttpStatus.CONFLICT,
                "Eine Position „Büro“ gibt es schon.");
    }

    @Test
    @DisplayName("Beim Löschen gerade zugewiesen: 409 mit Grund")
    void loeschenGegenZuweisen() {
        willThrow(new DataIntegrityViolationException("fk_mitarbeiter_position")).given(positionen).flush();
        status(() -> service.loesche(4L), HttpStatus.CONFLICT, "„Bauleiter“ kann nicht gelöscht werden");
    }
}
