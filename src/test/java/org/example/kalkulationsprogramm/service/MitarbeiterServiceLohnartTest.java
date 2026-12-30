package org.example.kalkulationsprogramm.service;

import org.springframework.context.ApplicationEventPublisher;
import org.example.kalkulationsprogramm.domain.Lohnart;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDto;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterErstellenDto;
import org.example.kalkulationsprogramm.repository.AbteilungRepository;
import org.example.kalkulationsprogramm.repository.KrankenkasseRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterDokumentRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterNotizRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterStundenlohnRepository;
import org.example.kalkulationsprogramm.service.lohn.MitarbeiterMonatslohn;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Lohnart im Mitarbeiterstamm (V452). Dummy-Person: Erika Musterfrau. */
class MitarbeiterServiceLohnartTest {

    private MitarbeiterRepository repository;
    private MitarbeiterMonatslohn monatslohn;
    private MitarbeiterService service;

    @BeforeEach
    void setUp() {
        repository = mock(MitarbeiterRepository.class);
        monatslohn = mock(MitarbeiterMonatslohn.class);
        when(monatslohn.aktuell(any())).thenReturn(Optional.empty());
        service = new MitarbeiterService(repository, mock(MitarbeiterDokumentRepository.class),
                mock(MitarbeiterNotizRepository.class), mock(AbteilungRepository.class),
                mock(KrankenkasseRepository.class), mock(MitarbeiterStundenlohnRepository.class), monatslohn, mock(ApplicationEventPublisher.class),
                new PositionUndAustritt(mock(org.example.kalkulationsprogramm.repository.MitarbeiterPositionRepository.class),
                java.time.Clock.systemDefaultZone()));
        when(repository.save(any(Mitarbeiter.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static MitarbeiterErstellenDto erika() {
        MitarbeiterErstellenDto dto = new MitarbeiterErstellenDto();
        dto.setMitLohnfeldern(true);
        dto.setVorname("Erika");
        dto.setNachname("Musterfrau");
        dto.setBeschaeftigungsart("MINIJOB");
        return dto;
    }

    @Test
    void minijobGrenzeWirdGespeichertUndMonatslohnAktuellGeliefert() {
        when(monatslohn.aktuell(any())).thenReturn(Optional.of(new BigDecimal("603.00")));
        MitarbeiterErstellenDto dto = erika();
        dto.setLohnart("MINIJOB_GRENZE");
        dto.setKeineVerkaufbarenStunden(true);

        MitarbeiterDto antwort = service.save(null, dto);

        assertThat(antwort.getLohnart()).isEqualTo("MINIJOB_GRENZE");
        assertThat(antwort.getFesterMonatslohn()).isNull();
        assertThat(antwort.getKeineVerkaufbarenStunden()).isTrue();
        assertThat(antwort.getMonatslohnAktuell()).isEqualByComparingTo("603.00");
    }

    @Test
    void ohneLohnartIstEsStundenlohn() {
        MitarbeiterDto antwort = service.save(null, erika());

        assertThat(antwort.getLohnart()).isEqualTo("STUNDENLOHN");
        assertThat(antwort.getKeineVerkaufbarenStunden()).isFalse();
        assertThat(antwort.getMonatslohnAktuell()).isNull();
    }

    @Test
    void ungueltigeLohnartSpeichertNichts() {
        MitarbeiterErstellenDto dto = erika();
        dto.setLohnart("<script>alert(1)</script>");

        assertThatThrownBy(() -> service.save(null, dto)).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Bitte eine gültige Lohnart wählen.");
        verify(repository, never()).save(any());
    }

    @Test
    void minijobGrenzeBeiRegulaerWirdAbgelehnt() {
        MitarbeiterErstellenDto dto = erika();
        dto.setBeschaeftigungsart("REGULAER");
        dto.setLohnart("MINIJOB_GRENZE");

        assertThatThrownBy(() -> service.save(null, dto)).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Die Minijob-Grenze geht nur bei Beschäftigungsart Minijob.");
    }

    @Test
    void wechselVonMonatslohnZuStundenlohnLeertDenBetrag() {
        Mitarbeiter vorhanden = new Mitarbeiter();
        vorhanden.setId(5L);
        vorhanden.setLohnart(Lohnart.MONATSLOHN);
        vorhanden.setFesterMonatslohn(new BigDecimal("450.00"));
        when(repository.findById(5L)).thenReturn(Optional.of(vorhanden));
        MitarbeiterErstellenDto dto = erika();
        dto.setLohnart("STUNDENLOHN");
        dto.setFesterMonatslohn(new BigDecimal("450.00"));

        service.save(5L, dto);

        assertThat(vorhanden.getLohnart()).isEqualTo(Lohnart.STUNDENLOHN);
        assertThat(vorhanden.getFesterMonatslohn()).isNull();
    }
}
