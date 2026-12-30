package org.example.kalkulationsprogramm.service.organigramm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Organigramm;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammSpeichernDto;
import org.example.kalkulationsprogramm.repository.OrganigrammRepository;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import tools.jackson.databind.json.JsonMapper;

/**
 * Beim allerersten Speichern gibt es keine Zeile zum Sperren. Legt sie ein anderer genau zwischen Prüfen und Schreiben
 * an, darf sein Organigramm nicht still überschrieben werden.
 */
class OrganigrammErstesSpeichernTest {

    @Test
    @DisplayName("Jemand legt das Organigramm zwischen Prüfen und Schreiben an: 409, seine Zeile bleibt")
    void inzwischenAngelegt() {
        Organigramm vomAnderen = new Organigramm();
        vomAnderen.setVersion(0L);
        vomAnderen.setInhalt("vom anderen");
        vomAnderen.setMerker("vom anderen");
        vomAnderen.setGeaendertAm(LocalDateTime.of(2026, 12, 30, 9, 0));

        OrganigrammRepository repository = mock(OrganigrammRepository.class);
        when(repository.findByIdZumAendern(Organigramm.EINZIGE_ID)).thenReturn(Optional.empty());
        lenient().when(repository.findById(Organigramm.EINZIGE_ID)).thenReturn(Optional.of(vomAnderen));
        when(repository.saveAndFlush(any())).thenAnswer(aufruf -> {
            Organigramm zeile = aufruf.getArgument(0);
            if (zeile.getVersion() == null) {
                throw new DataIntegrityViolationException("organigramm_pkey");
            }
            return zeile;
        });
        OrganigrammStammdatenLader stammdaten = mock(OrganigrammStammdatenLader.class);
        when(stammdaten.laden()).thenReturn(OrganigrammTestdaten.betrieb());
        OrganigrammService service = new OrganigrammService(
                new OrganigrammAblage(repository, new OrganigrammJson(JsonMapper.builder().build())), stammdaten,
                mock(PdfFirmenDesign.class), Clock.systemDefaultZone());

        var eingabe = new OrganigrammSpeichernDto(0L, OrganigrammTestdaten.blatt(OrganigrammTestdaten.frei("k-1", "Büro")),
                null);

        assertThatThrownBy(() -> service.speichere(eingabe, "Max Mustermann"))
                .isInstanceOf(OrganigrammVeraltetException.class);
        assertThat(vomAnderen.getInhalt()).isEqualTo("vom anderen");
    }
}
