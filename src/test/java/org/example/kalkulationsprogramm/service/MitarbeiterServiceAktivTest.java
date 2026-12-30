package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.springframework.context.ApplicationEventPublisher;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.AbteilungRepository;
import org.example.kalkulationsprogramm.repository.KrankenkasseRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterDokumentRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterNotizRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterStundenlohnRepository;
import org.example.kalkulationsprogramm.service.lohn.MitarbeiterMonatslohn;
import org.junit.jupiter.api.Test;

/** Das Kennzeichen „aktiv“ ist im DTO immer gefüllt: ein leerer Wert zählt als aktiv. Dummy: Max Mustermann. */
class MitarbeiterServiceAktivTest {

    private final MitarbeiterService service = new MitarbeiterService(mock(MitarbeiterRepository.class),
            mock(MitarbeiterDokumentRepository.class), mock(MitarbeiterNotizRepository.class),
            mock(AbteilungRepository.class), mock(KrankenkasseRepository.class),
            mock(MitarbeiterStundenlohnRepository.class), mock(MitarbeiterMonatslohn.class), mock(ApplicationEventPublisher.class),
                new PositionUndAustritt(mock(org.example.kalkulationsprogramm.repository.MitarbeiterPositionRepository.class),
                java.time.Clock.systemDefaultZone()));

    @Test
    void leeresAktivZaehltAlsAktivAusgeschiedenBleibtNichtAktiv() {
        assertThat(service.mapToDto(max(null)).getAktiv()).isTrue();
        assertThat(service.mapToDto(max(true)).getAktiv()).isTrue();
        assertThat(service.mapToDto(max(false)).getAktiv()).isFalse();
    }

    private static Mitarbeiter max(Boolean aktiv) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(1L);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setAktiv(aktiv);
        return m;
    }
}
