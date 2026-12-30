package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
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

/**
 * Speichern der Mitarbeiter-Stammdaten: Geschäftsführer-Haken und Abteilungen aus dem Formular, Lohnbeträge nur, wenn
 * das Formular sie trägt. Dass nur Admins speichern, prüft {@code MitarbeiterAendernSecurityTest}.
 * Dummy-Daten: Max Mustermann.
 */
class MitarbeiterServiceSpeichernTest {

    private MitarbeiterRepository repository;
    private AbteilungRepository abteilungen;
    private MitarbeiterService service;
    private Abteilung buchhaltung;
    private Abteilung werkstatt;

    @BeforeEach
    void setUp() {
        repository = mock(MitarbeiterRepository.class);
        abteilungen = mock(AbteilungRepository.class);
        MitarbeiterMonatslohn monatslohn = mock(MitarbeiterMonatslohn.class);
        when(monatslohn.aktuell(any())).thenReturn(Optional.empty());
        service = new MitarbeiterService(repository, mock(MitarbeiterDokumentRepository.class),
                mock(MitarbeiterNotizRepository.class), abteilungen, mock(KrankenkasseRepository.class),
                mock(MitarbeiterStundenlohnRepository.class), monatslohn, mock(ApplicationEventPublisher.class),
                new PositionUndAustritt(mock(org.example.kalkulationsprogramm.repository.MitarbeiterPositionRepository.class),
                java.time.Clock.systemDefaultZone()));
        when(repository.save(any(Mitarbeiter.class))).thenAnswer(inv -> inv.getArgument(0));
        buchhaltung = new Abteilung();
        buchhaltung.setId(5L);
        buchhaltung.setDarfLohnSehen(true);
        werkstatt = new Abteilung();
        werkstatt.setId(2L);
        when(abteilungen.findById(5L)).thenReturn(Optional.of(buchhaltung));
        when(abteilungen.findById(2L)).thenReturn(Optional.of(werkstatt));
    }

    private Mitarbeiter bestand() {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(1L);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setStundenlohn(new BigDecimal("18.50"));
        m.setIstGeschaeftsfuehrer(false);
        m.setAbteilungen(new HashSet<>(Set.of(werkstatt)));
        when(repository.findById(1L)).thenReturn(Optional.of(m));
        return m;
    }

    private static MitarbeiterErstellenDto formular() {
        MitarbeiterErstellenDto dto = new MitarbeiterErstellenDto();
        dto.setVorname("Max");
        dto.setNachname("Mustermann");
        dto.setAbteilungIds(List.of(2L));
        dto.setMitLohnfeldern(true);
        return dto;
    }

    @Test
    void setztDenGeschaeftsfuehrerHaken() {
        Mitarbeiter max = bestand();
        MitarbeiterErstellenDto dto = formular();
        dto.setIstGeschaeftsfuehrer(true);
        dto.setKalkulatorischerLohnMonat(new BigDecimal("5000.00"));

        service.save(1L, dto);

        assertThat(max.getIstGeschaeftsfuehrer()).isTrue();
    }

    @Test
    void aendertAbteilungen() {
        Mitarbeiter max = bestand();
        MitarbeiterErstellenDto dto = formular();
        dto.setAbteilungIds(List.of(5L));

        service.save(1L, dto);

        assertThat(max.getAbteilungen()).containsExactly(buchhaltung);
    }

    @Test
    void ohneLohnfelderImFormularBleibtDerLohnStehen() {
        Mitarbeiter max = bestand();
        MitarbeiterErstellenDto dto = formular();
        dto.setMitLohnfeldern(null);

        service.save(1L, dto);
        assertThat(max.getStundenlohn()).isEqualByComparingTo("18.50");

        dto.setMitLohnfeldern(false);
        service.save(1L, dto);
        assertThat(max.getStundenlohn()).isEqualByComparingTo("18.50");
    }
}
